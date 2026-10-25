package ink.xiuming.xtweak.feature;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.SoulSandBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 「减速 / 推动」类功能的公共判定逻辑（该规则一组 rule）。
 *
 * <h2>目标版本的选择依据</h2>
 *
 * <p>本功能要做的事在 1.21.11 上有一套明确的注入面。较新的年份编号版本把这一块的
 * 注入点与 API 都换过了，在 1.21.11 上<b>不适用</b>；所以本实现固定按
 * <b>1.21.11 + Java 21 + Mojang 官方映射</b>这一套来写，
 * 关键判定参数全部用 javap 对官方映射 jar 实测核对。</p>
 *
 * <h2>为什么本实现的注入点选择与「重定向」类方案不同</h2>
 *
 * <p><b>前提更正（2026-10-20）</b>：本工程 common 子项目<b>有</b> MixinExtras
 * （{@code compileOnly mixinextras-fabric:0.5.5}，运行期由 Fabric Loader 内置），
 * {@code @WrapOperation} / {@code @ModifyExpressionValue} 都能用。
 * 但本实现<b>仍然只用回调类注入器</b>（{@code @Inject} / {@code @ModifyVariable} / {@code @ModifyArg}），
 * 理由从「没有 MixinExtras」改成下面两条，结论不变：</p>
 *
 * <ol>
 *   <li>这类功能绝大多数是<b>守卫</b>（开关关闭就原样返回）。守卫用
 *       {@code @Inject(HEAD)} 是<b>最轻</b>的实现 —— 一条 {@code if}，开关关闭时零副作用；
 *       换成 {@code @WrapOperation} / {@code @Redirect} 只是把同一件事写得更重。</li>
 *   <li>重定向类注入器是<b>无条件应用</b>的，且同一目标指令上不能与别家的
 *       {@code @Redirect} 共存（{@code Redirect conflict} 启动即崩）。
 *       我们把作用面收窄到「整个返回值就是一个语义单元」的<b>窄方法</b>
 *       （例如 {@code LocalPlayer#itemUseSpeedMultiplier}、{@code Player#isPushedByFluid}），
 *       用 {@code @Inject(RETURN)} 直接改返回值，既不撞别家注入点，也不必新增重定向。</li>
 * </ol>
 *
 * <p>换句话说：MixinExtras 可用只是「门开着」，走哪条路仍取决于收益 ——
 * 只有在<b>必须捕获方法内异常</b>（{@code @WrapMethod}）、<b>要包住别家 {@code @Redirect} 的调用点</b>
 * （{@code @WrapOperation}）或<b>要在多处读点统一改值</b>（{@code @ModifyExpressionValue}）时才值得用。</p>
 *
 * <p>所有判定都要求「就是本机玩家」—— 视功能而定用
 * {@link #isLocalPlayer(Entity)}（严格只认客户端 {@code LocalPlayer}，
 * 适合纯客户端视觉 / 输入类）或
 * {@link #isLocalPlayerOrIntegratedServerSelf(Entity)}（对象或 <b>UUID</b> 命中，
 * 适合会被服务端权威逻辑重复计算的位移减速类，例如蛛网），
 * 加上 mixin 全部登记在 {@code xtweak-common.mixins.json} 的 {@code client} 数组里，
 * 构成「专用服务端不会被加载 + 集成服务端里其它实体不会被误伤」的双重保险。</p>
 *
 * <p>本类不修改任何全局状态：实体属性 base value、{@code BlockTags}、
 * {@code BlockBehaviour.Properties}、方块字段一律不碰，只替换「本 tick 这一次调用的
 * 中间值 / 返回值」。</p>
 */
public final class MovementRuleOverrides
{
    /**
     * 冰家族 —— 本实现覆盖的 4 项：
     * {@code ICE} / {@code PACKED_ICE} / {@code BLUE_ICE} / {@code FROSTED_ICE}。
     *
     * <p>不能按「摩擦系数 == 0.98」来判：javap 核对 1.21.11 的 {@code Blocks.<clinit>}
     * 实测 {@code ICE} / {@code PACKED_ICE} / {@code FROSTED_ICE} 是 0.98f，
     * 而 {@code BLUE_ICE} 是 <b>0.989f</b>。</p>
     */
    private static final Set<Block> ICE_FAMILY = Set.of(
            Blocks.ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.FROSTED_ICE);

    /**
     * 原版普通地面的摩擦系数（0.6）：{@code BlockBehaviour.Properties} 的默认值。
     *
     * <p>用 {@code Blocks.TNT.getSlipperiness()} / {@code Blocks.GRAY_CONCRETE.getSlipperiness()}
     * 取这个值（TNT 与灰色混凝土都没有覆写 {@code friction}，javap 核对
     * {@code Blocks.<clinit>} 里 {@code tnt} 那一条确实没有 {@code Properties.friction} 调用）。
     * 这里直接写常量，避免为一个常量去触碰方块注册表。</p>
     */
    private static final float NORMAL_FRICTION = 0.6F;

    /** 只打一次日志用的键集合（log4j 的 debug 级别由玩家/日志配置控制，这里不额外判级别）。 */
    private static final Set<String> LOGGED_ONCE = ConcurrentHashMap.newKeySet();

    private MovementRuleOverrides()
    {
    }

    /**
     * 纯客户端守卫：只有「当前客户端的那个本地玩家」才被本组功能影响。
     *
     * <p>本实现直接用 {@code instanceof LocalPlayer}：{@code LocalPlayer} 这个类只在客户端存在，
     * 一个客户端世界里最多只有一个实例，比 UUID 比较更直接，也天然排除了
     * 集成服务端里的 {@code ServerPlayer} 与客户端世界里的其它 {@code RemotePlayer}。</p>
     *
     * <p><b>注意</b>：这个「严格只认 LocalPlayer」的口径对「纯客户端视觉 / 输入」类功能是正解，
     * 但对<b>会被服务端权威逻辑重复计算</b>的功能（蛛网 / 使用物品这类位移减速）是错的 ——
     * 那种情况要用 {@link #isLocalPlayerOrIntegratedServerSelf}。</p>
     */
    public static boolean isLocalPlayer(Entity entity)
    {
        return entity instanceof LocalPlayer;
    }

    /**
     * 「就是本机玩家」的身份判定 —— <b>先比对象，再比 UUID</b>。
     *
     * <p><b>为什么「禁用蛛网减速」必须用这个，而不是 {@code instanceof LocalPlayer}</b>
     * （用户实测「会拉回、装同类功能时不会」的根因）：</p>
     *
     * <p>{@code WebBlock.entityInside} 在<b>客户端与集成服务端各跑一次</b>：客户端跑的是
     * {@code LocalPlayer}，集成服务端跑的是同一位玩家的 {@code ServerPlayer} ——
     * 后者的 UUID 与 {@code Minecraft.player} 完全相同。只看 {@code instanceof LocalPlayer}
     * 就只关掉了客户端那一次，服务端依旧按原版把这位玩家的 {@code stuckSpeedMultiplier}
     * 设成 {@code (0.25, 0.05, 0.25)}（在 {@code Entity.move} 里把这一步位移整体压缩），
     * 并通过 {@code ServerPlayer.getKnownMovement()} 参与
     * {@code ServerGamePacketListenerImpl.handleMovePlayer} 的「移动过快 / 移动异常」校验，
     * 于是客户端被服务端<b>拉回</b>。</p>
     *
     * <p>本实现的两段判定是
     * {@code entity == player || entity.getUuid().equals(player.getUuid())}，
     * 所以在单人 / 集成服务器里<b>服务端那一份也会命中</b>，两边一致，才不会被拉回。
     * 也就是说：差别只在<b>守卫比的是 UUID 而不是类</b>，
     * 而「蛛网减速本身」同样拦在 {@code Entity#makeStuckInBlock} 这一层。</p>
     *
     * <p><b>边界（诚实说明）</b>：连到<b>专用服务器</b>时，服务端进程里既没有本模组也没有
     * {@code Minecraft}，服务端那一份减速无从关闭 —— 那种情况下「禁用蛛网减速」
     * 只能是纯客户端预测，仍可能被服务端拉回。这是纯客户端方案固有的限制
     * （本功能的守卫类本身也只在客户端存在）。</p>
     */
    public static boolean isLocalPlayerOrIntegratedServerSelf(Entity entity)
    {
        if (entity == null)
        {
            return false;
        }

        if (entity instanceof LocalPlayer)
        {
            return true;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer local = minecraft == null ? null : minecraft.player;

        return local != null && entity.getUUID().equals(local.getUUID());
    }

    /**
     * 首次真正生效时打一条 INFO 日志，方便玩家自证注入点确实命中了。
     *
     * <p><b>为什么是 INFO 而不是 DEBUG</b>：项目默认日志等级是
     * {@code NORMAL}，DEBUG 根本不会进 {@code xtweak/logs/xtweak.log}；
     * 而「这个功能到底有没有生效」恰恰是排查现场问题的第一手证据。
     * 每个子功能整个会话只打一条，不存在刷屏风险。</p>
     *
     * <p><b>签名刻意保持不变</b>：本方法被 {@code mixin/} 下的 9 个
     * {@code 移动修正 Mixin} 直接调用，而 mixin 不在本次改造的写入范围内。
     * 这里把「每帧一条」压成「整个会话一条」，并统一走
     * {@link XtweakLog}（前缀 / 级别 / 功能 / 步骤一次到位）；
     * 正文里旧写法遗留的 {@code "X-Tweak: "} 前缀会被 {@link XtweakLog#sanitize} 去掉。</p>
     *
     * @param key   子功能键（例如 {@code moveRuleNoCobwebSlowdown}），同时用作「只打一次」的键
     * @param message 旧写法传进来的整句日志
     */
    public static void logFirstApply(String key, String message)
    {
        // 双保险：LOGGED_ONCE 保证只打一次；外面再套 FeatureGuard，
        // 万一日志/文本处理本身出问题也不会顺着 mixin 冒到渲染或 tick 顶层
        if (LOGGED_ONCE.add(key))
        {
            FeatureGuard.run(key, "首次生效自证",
                    () -> XtweakLog.info("移动规则", key, message));
        }
    }

    // ------------------------------------------------------------------
    // 1 / 2：使用物品减速、潜行减速 —— 判定放在 mixin 里直接读原版窄方法，这里只留守卫
    // ------------------------------------------------------------------

    /**
     * 潜行减速：原版 {@code LocalPlayer#isMovingSlowly()}（yarn：{@code shouldSlowDown}）
     * 是 {@code isCrouching() || isVisuallyCrawling()}。
     *
     * <p>本实现把
     * {@code isInSneakingPose()}（Mojang：{@code Entity#isCrouching()}）那一次调用改成
     * {@code false}，等价于 {@code isMovingSlowly()} 只剩 {@code isVisuallyCrawling()}。
     * 直接在 {@code isMovingSlowly()} 的 RETURN 上做这件事，语义相同
     * （爬行状态保持原版减速）。</p>
     */
    public static boolean keepCrawlingSlowdownOnly(LivingEntity self)
    {
        return self.isVisuallyCrawling();
    }

    // ------------------------------------------------------------------
    // 5 / 8：冰面、粘液块的摩擦系数
    // ------------------------------------------------------------------

    /**
     * 替换 {@code LivingEntity#travelInAir(Vec3)} 里那个「本 tick 的地面摩擦系数」局部变量。
     *
     * <p>注入点：{@code LivingEntity#travelInAir} 的 {@code fstore_3}
     * （javap 反汇编偏移 {@code 30}，LVT 里是 {@code slot 3 / name f / signature F}）。
     * 原版这一处只在 {@code onGround()} 为真时才来自
     * {@code level.getBlockState(getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction()}，
     * 否则是常量 {@code 1.0f}；而这个局部变量随后被用在两处：</p>
     * <ol>
     *   <li>偏移 {@code 40}：作为参数传给
     *       {@code handleRelativeFrictionAndCalculateMovement(Vec3, float)}（影响输入加速度）；</li>
     *   <li>偏移 {@code 31-36}：{@code g = f * 0.91f}，偏移 {@code 199-224} 用它做水平阻力。</li>
     * </ol>
     * <p>所以只改「调用参数」是不够的（那样冰面上仍然滑），必须改这个局部变量本身。</p>
     *
     * <p><b>为什么不用 {@code @Redirect} 顶掉 {@code Block#getFriction()} 的调用</b>：
     * 本工程 common 子项目没有 MixinExtras，而重定向类注入器是<b>无条件应用</b>的
     * （重定向 {@code Block#getSlipperiness()} 的同类方案就是这样）——
     * 一旦再叠一个 {@code @Redirect} 会直接冲突崩启动。
     * 所以改用 {@code @ModifyVariable} 改这个局部变量本身。</p>
     *
     * @param self     注入目标（{@code LivingEntity}）
     * @param friction 原版本 tick 的摩擦系数
     * @return 要写入该局部变量的值；不生效时原样返回
     */
    public static float overrideGroundFriction(LivingEntity self, float friction)
    {
        boolean ice = XTweakConfigs.Features.MOVE_RULE_NO_ICE_SLIPPERINESS.getBooleanValue();
        boolean slime = XTweakConfigs.Features.MOVE_RULE_NO_SLIME_SLOWDOWN.getBooleanValue();

        if ((ice || slime) == false || isLocalPlayer(self) == false || self.onGround() == false)
        {
            return friction;
        }

        Block below = self.level().getBlockState(self.getBlockPosBelowThatAffectsMyMovement()).getBlock();

        if (ice && ICE_FAMILY.contains(below))
        {
            logFirstApply("moveRuleNoIceSlipperiness",
                    "X-Tweak: 禁用冰块打滑已生效 —— 把冰家族的摩擦系数换成普通地面 0.6（只对本机玩家本次移动）");
            return NORMAL_FRICTION;
        }

        if (slime && below instanceof SlimeBlock)
        {
            logFirstApply("moveRuleNoSlimeSlowdown",
                    "X-Tweak: 禁用粘液块减速已生效 —— 把粘液块的 0.8 摩擦系数换成普通地面 0.6（只对本机玩家本次移动）");
            return NORMAL_FRICTION;
        }

        return friction;
    }

    // ------------------------------------------------------------------
    // 6 / 7：灵魂沙、蜂蜜块的「方块速度 / 起跳系数」
    // ------------------------------------------------------------------

    /**
     * 替换 {@code Entity#getBlockSpeedFactor()} 的返回值。
     *
     * <p>1.21.11 里灵魂沙与蜂蜜块的减速<b>都在这里</b>（javap 核对
     * {@code Blocks.<clinit>} 的注册语句）：</p>
     * <ul>
     *   <li>{@code soul_sand} → {@code speedFactor(0.4f)}（<b>没有</b> jumpFactor）；</li>
     *   <li>{@code honey_block} → {@code speedFactor(0.4f)} + {@code jumpFactor(0.5f)}。</li>
     * </ul>
     *
     * <p>在 {@code Block} 类上直接对 {@code getVelocityMultiplier()}（= {@code getSpeedFactor()}）做
     * {@code @ModifyReturnValue} 是<b>方块级全局改写</b>，所有实体、所有调用者都会看到，
     * 只能靠一个 ThreadLocal（{@code isLocalPlayerTicking()}）收窄。
     * 本实现改成「本地玩家自己算速度系数的那一次调用」，不动方块本身，
     * 也不会在集成服务端里影响服务端实体。</p>
     *
     * <p>注入点用 RETURN 而不是 {@code @ModifyVariable}：原版这个方法把「主方块的速度系数」
     * 存进局部变量后再和 {@code 1.0f} 比较，一旦就地改写这个局部变量，原版的
     * {@code if (f == 1.0F)} 分支判断就会跟着变（会去读脚下方块），控制流被改坏。
     * 所以这里在 RETURN 上先<b>只读地</b>复算「到底是哪一块方块在减速」，再决定要不要钉成 1.0。</p>
     *
     * <p>原版逻辑（javap 逐字节核对 {@code Entity#getBlockSpeedFactor}）：</p>
     * <pre>
     * BlockState at = level.getBlockState(blockPosition());
     * float f = at.getBlock().getSpeedFactor();
     * if (at.is(Blocks.WATER) || at.is(Blocks.BUBBLE_COLUMN)) return f;
     * return (f == 1.0F) ? level.getBlockState(getBlockPosBelowThatAffectsMyMovement()).getBlock().getSpeedFactor() : f;
     * </pre>
     */
    public static float overrideSpeedFactor(Entity self, float original)
    {
        if (original >= 1.0F || isLocalPlayer(self) == false)
        {
            return original;
        }

        Block responsible = responsibleSpeedFactorBlock(self);

        if (responsible instanceof SoulSandBlock && XTweakConfigs.Features.MOVE_RULE_NO_SOUL_SAND_SLOWDOWN.getBooleanValue())
        {
            logFirstApply("moveRuleNoSoulSandSlowdown",
                    "X-Tweak: 禁用灵魂沙减速已生效 —— 灵魂沙的 speedFactor 0.4 在本机玩家身上按 1.0 处理");
            return 1.0F;
        }

        if (responsible instanceof HoneyBlock && XTweakConfigs.Features.MOVE_RULE_NO_HONEY_SLOWDOWN.getBooleanValue())
        {
            logFirstApply("moveRuleNoHoneySlowdown",
                    "X-Tweak: 禁用蜂蜜块减速已生效 —— 蜂蜜块的 speedFactor 0.4 在本机玩家身上按 1.0 处理");
            return 1.0F;
        }

        return original;
    }

    /**
     * 替换 {@code Entity#getBlockJumpFactor()} 的返回值。
     *
     * <p>1.21.11 里只有蜂蜜块有 {@code jumpFactor(0.5f)}（灵魂沙<b>没有</b>，
     * 所以在灵魂沙上覆写跳跃系数其实是无效果的）。</p>
     *
     * <p>原版逻辑（javap 逐字节核对 {@code Entity#getBlockJumpFactor}）：</p>
     * <pre>
     * float at = level.getBlockState(blockPosition()).getBlock().getJumpFactor();
     * float below = level.getBlockState(getBlockPosBelowThatAffectsMyMovement()).getBlock().getJumpFactor();
     * return (at == 1.0F) ? below : at;
     * </pre>
     */
    public static float overrideJumpFactor(Entity self, float original)
    {
        if (original >= 1.0F || isLocalPlayer(self) == false)
        {
            return original;
        }

        if (responsibleJumpFactorBlock(self) instanceof HoneyBlock
                && XTweakConfigs.Features.MOVE_RULE_NO_HONEY_SLOWDOWN.getBooleanValue())
        {
            logFirstApply("moveRuleNoHoneySlowdownJump",
                    "X-Tweak: 禁用蜂蜜块减速已生效 —— 蜂蜜块的 jumpFactor 0.5 在本机玩家身上按 1.0 处理");
            return 1.0F;
        }

        return original;
    }

    /**
     * 复算 {@code Entity#getBlockSpeedFactor()} 里真正生效的那块方块（只读，不改任何东西）。
     */
    private static Block responsibleSpeedFactorBlock(Entity self)
    {
        Level level = self.level();
        BlockState at = level.getBlockState(self.blockPosition());
        Block atBlock = at.getBlock();

        if (at.is(Blocks.WATER) || at.is(Blocks.BUBBLE_COLUMN))
        {
            return atBlock;
        }

        if (atBlock.getSpeedFactor() == 1.0F)
        {
            return level.getBlockState(self.getBlockPosBelowThatAffectsMyMovement()).getBlock();
        }

        return atBlock;
    }

    /**
     * 复算 {@code Entity#getBlockJumpFactor()} 里真正生效的那块方块（只读，不改任何东西）。
     */
    private static Block responsibleJumpFactorBlock(Entity self)
    {
        Level level = self.level();
        Block atBlock = level.getBlockState(self.blockPosition()).getBlock();

        if (atBlock.getJumpFactor() == 1.0F)
        {
            return level.getBlockState(self.getBlockPosBelowThatAffectsMyMovement()).getBlock();
        }

        return atBlock;
    }

    // ------------------------------------------------------------------
    // 9：跳跃延迟
    // ------------------------------------------------------------------

    /**
     * 把 {@code LivingEntity#noJumpDelay} 清零（每 tick 调用一次）。
     *
     * <p>javap 核对 1.21.11 的 {@code LivingEntity}：这个字段（yarn：{@code jumpingCooldown}，
     * 官方映射里的 official 名 {@code cx}）<b>只在自己一个方法 {@code aiStep()} 里被用到 3 次</b>：
     * 偏移 {@code 0-16} 每 tick 自减、偏移 {@code 455-459} 的
     * {@code if (this.noJumpDelay == 0) jumpFromGround(); this.noJumpDelay = 10;}、
     * 偏移 {@code 475-477} 的 {@code else { this.noJumpDelay = 0; }}。</p>
     *
     * <p>因为字段的所有读点都在 {@code aiStep} 内部，本实现只保留
     * <b>{@code aiStep} HEAD</b> 一处即可完全等价，也少 3 个注入点。
     * <b>用 {@code @Inject}（回调类注入器），同一位置上的多个 {@code @Inject} 可以叠加，不会冲突。</b></p>
     */
    public static int clearedJumpDelay()
    {
        return 0;
    }

    // ------------------------------------------------------------------
    // 10：粘液块「抑制弹跳」—— 复刻原版 isSuppressingBounce()==true 那条分支
    // ------------------------------------------------------------------

    /**
     * 重现原版「抑制弹跳」分支（= 潜行落在粘液块上）的完整效果。
     *
     * <p>本实现的注入点是
     * {@code onEntityLand}（1.21.11 Mojang 名 {@code SlimeBlock#updateEntityMovementAfterFallOn}），
     * 把 {@code Entity#bypassesLandingEffects()}（Mojang 名 {@code isSuppressingBounce()}）
     * 钉成 {@code true}。javap 逐字节核对这个方法的两个分支：</p>
     * <pre>
     * public void updateEntityMovementAfterFallOn(BlockGetter blockGetter, Entity entity) {
     *     if (entity.isSuppressingBounce()) {                                  // 0..4
     *         super.updateEntityMovementAfterFallOn(blockGetter, entity);       // 7..13
     *     } else {
     *         this.bounceUp(entity);                                           // 16..18
     *     }
     * }
     * </pre>
     * <p>而 {@code Block#updateEntityMovementAfterFallOn}（{@code HalfTransparentBlock} 没有覆写）
     * 的整个方法体是：</p>
     * <pre>
     * entity.setDeltaMovement(entity.getDeltaMovement().multiply(1.0, 0.0, 1.0));   // 把竖直速度清零
     * </pre>
     * <p>所以「抑制弹跳」= <b>不调 {@code bounceUp} + 把 {@code deltaMovement.y} 清零</b>。
     * 两件事必须一起做：只跳过 {@code bounceUp} 会让落地后 {@code onGround()==true}
     * 但 {@code deltaMovement.y} 仍是下落速度，和原版潜行分支并不等价。</p>
     *
     * <p>本方法就是那一句清零（写成 {@code multiply(1, 0, 1)} 是为了与
     * {@code Block#updateEntityMovementAfterFallOn} 语义一致；等价于
     * {@code setDeltaMovement(x, 0, z)}，但保留原版 {@code Vec3} 运算链）。</p>
     *
     * <p>幂等：原版本来也会走 {@code super} 做同一件事，重复执行没有副作用。</p>
     *
     * @param entity 落在粘液块上的实体（调用方已用 {@link #isLocalPlayer} 守卫）
     */
    public static void applySuppressedBounce(Entity entity)
    {
        entity.setDeltaMovement(entity.getDeltaMovement().multiply(1.0D, 0.0D, 1.0D));
        logFirstApply("moveRuleNoSlimeBounce",
                "X-Tweak: 禁用粘液块弹跳已生效 —— 按原版「抑制弹跳」分支处理：不调用 bounceUp，"
                        + "并把竖直速度清零（与潜行落在粘液块上一致）");
    }
}
