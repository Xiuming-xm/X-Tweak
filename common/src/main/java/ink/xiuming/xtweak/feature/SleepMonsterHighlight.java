package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.feature.fix.GeometrySources;
import ink.xiuming.xtweak.feature.highlight.HighlightStyles;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/**
 * 「高亮影响你睡觉的怪物」—— 纯客户端的判定与渲染调度（需求 #21）。
 *
 * <p>判定参数<b>不靠转述</b>，而是直接对 1.21.11 官方映射 jar 做 {@code javap} 核对
 * （见第 2 节）。</p>
 *
 * <h2>1. 这个功能对应的 MC 版本 / 它的机制</h2>
 *
 * <p>目标版本是 <b>1.21.11</b>；实现所依据的机制是 1.21.9 那一代的行为
 * （实体描边通道 + 床周围敌对生物加发光效果）。</p>
 *
 * <p>它的机制（Yarn 名 → 官方映射名）：</p>
 * <ul>
 *   <li>{@code Minecraft.shouldEntityAppearGlowing(Entity)}
 *       在 {@code RETURN} 处对名单里的 {@code HostileEntity} 强行返回 {@code true}
 *       —— 也就是<b>借用原版的实体描边通道</b>（{@code OutlineBufferSource}）。</li>
 *   <li>{@code ServerPlayer.startSleepInBed(BlockPos)}
 *       在 {@code RETURN} 处看失败原因是不是 {@code NOT_SAFE}，是就把床周围
 *       ±8 / ±5 的 {@code HostileEntity} 加 3 秒发光效果（服务端路径，本实现不需要）。</li>
 *   <li>{@code MessageHandlerMixin.onGameMessage} 在<b>客户端</b>拦
 *       {@code block.minecraft.bed.not_safe} 这一条消息，同样是 ±8 / ±5 的盒子，
 *       给命中的实体加 <b>3 秒（60 tick）</b>发光 —— 这是唯一能在
 *       「任意服务器」上工作的路径，也就是<b>本实现现在采用的路径</b>。</li>
 * </ul>
 *
 * <h2>1.1 本实现的触发方式（需求 #1 改版：改成「瞬时」，不再持续扫描）</h2>
 *
 * <p><b>旧版</b>是「总开关打开后每 tick 重算名单」的持续扫描 —— 那样虽然能让
 * 「只在夜晚 / 只在手持床」这类前置条件随时起作用，但它与用户要的行为不符：
 * 用户原话是「<i>右键床如果睡不着才高亮会影响睡觉的怪物一会，不是持续高亮</i>」。
 * 持续扫描还会让高亮在「能睡成功的时候」也亮着，而玩家此时根本没有睡不着的诉求。</p>
 *
 * <p><b>现版</b>只在<b>玩家右键床但没能睡成</b>的那一瞬间点火：</p>
 * <ol>
 *   <li>服务端 {@code BedBlock.useWithoutItem} 里 {@code Player.startSleepInBed(...)}
 *       返回 {@code Either.left(NOT_SAFE)}，随后 {@code Either.ifLeft(...)} 调
 *       {@code Player.displayClientMessage(problem.message(), true)}（javap 见第 2.2 节），
 *       于是客户端收到一条<b>可翻译文本为 {@code block.minecraft.bed.not_safe} 的系统消息</b>；
 *   <li>客户端在 {@code ChatListener.handleSystemMessage(Component, boolean)} 的入口
 *       识别这条消息（{@link ink.xiuming.xtweak.mixin.SleepThreatChatMixin}），
 *       调用 {@link #onChatMessage(Component)}；
 *   <li>此刻以<b>玩家所在方块底部中心</b>为盒心、按配置半径做<b>唯一一次</b>
 *       {@code getEntitiesOfClass(Monster.class, AABB)}，把结果存成<b>快照</b>；
 *   <li>快照存活 {@link PersonalConfig.SleepMonsterHighlight#HIGHLIGHT_DURATION}
 * tick（默认 <b>60 tick = 3 秒</b>，与常见的
 *       3 秒一致），期间<b>不再重扫</b>；到期自动熄灭。</li>
 * </ol>
 *
 * <p>「不重扫」在代码上的含义是：{@link #onClientTick()} 里<b>一次
 * {@code getEntitiesOfClass} 都没有</b>，它只做「换世界清空」与「到期清空」两件
 * 记账的事；扫描只可能发生在 {@link #onChatMessage(Component)} 里，而它只在
 * 那条睡不着的消息到达时被调用。实体被移除 / 死亡时，渲染侧按
 * {@code isRemoved()} / {@code isAlive()} 顺带跳过（见 {@link #submitBoxes} 与
 * {@link #applyRenderState} 前的名单判断），不做补扫。</p>
 *
 * <p><b>保留的子设置</b>：样式（OUTLINE / GLOW / BOX）、范围、只在夜晚、只在手持床
 * ——「只在夜晚 / 只在手持床」现在是<b>点火时的前置条件</b>（不满足就不点火），
 * 语义比旧版更直观。新增「高亮时长」（默认 60 tick）。</p>
 *
 * <h2>2. 原版「附近有怪物就不能睡」的真实判定（javap 证据）</h2>
 *
 * <p>javap 核对命令（jar 用当前工程实际在用的该官方映射产物）：</p>
 *
 * <pre>
 * javap -p -c -cp "&lt;loom-cache&gt;\1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2\
 *   minecraft-merged-1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2.jar" \
 *   net.minecraft.server.level.ServerPlayer
 * </pre>
 *
 * <p>{@code ServerPlayer.startSleepInBed(BlockPos)} 字节码 {@code :177-295}
 * （原文沿用，含偏移）：</p>
 *
 * <pre>
 * 177: aload_0
 * 178: invokevirtual isCreative:()Z
 * 181: ifne          296          // 创造模式直接跳过下面整段怪物检查
 * 184: ldc2_w        #2342   // double 8.0d
 * 187: dstore        6
 * 189: ldc2_w        #2344   // double 5.0d
 * 192: dstore        8
 * 194: aload_1
 * 195: invokestatic  Vec3.atBottomCenterOf:(Lnet/minecraft/core/Vec3i;)Lnet/minecraft/world/phys/Vec3;
 * 198: astore        10
 * 200: aload_0
 * 201: invokevirtual level:()Lnet/minecraft/server/level/ServerLevel;
 * 204: ldc_w         class net/minecraft/world/entity/monster/Monster     // ← 扫的是 Monster，不是 HostileEntity
 * 207-265: new AABB(x-8, y-5, z-8, x+8, y+5, z+8)                        // ← 盒心 = 床方块底部中心
 * 268: aload_0
 * 269: invokedynamic #2371  test:(Lnet/minecraft/server/level/ServerPlayer;)Ljava/util/function/Predicate;
 * 274: invokevirtual ServerLevel.getEntitiesOfClass:(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;
 * 279-286: List.isEmpty()
 * 289: getstatic     Player$BedSleepingProblem.NOT_SAFE
 * 292: invokestatic  Either.left
 * </pre>
 *
 * <p>那个 {@code invokedynamic} 的引导方法在常量池里指向
 * {@code Monster.isPreventingPlayerRest:(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/player/Player;)Z}
 * （{@code javap -v} 的 {@code #3776 Methodref}）。所以原版判定是
 * <b>「床方块为中心、水平 ±8、垂直 ±5 的 AABB 内，存在
 * {@code Monster} 且 {@code isPreventingPlayerRest(level, player)} 为真」</b>，
 * 并且<b>创造模式整段跳过</b>。</p>
 *
 * <p>{@code Monster.isPreventingPlayerRest} 的默认实现是 {@code return true}
 * （{@code iconst_1 / ireturn}）。全 jar 只有<b>一个</b>子类覆写它：
 * {@code ZombifiedPiglin.isPreventingPlayerRest} → {@code this.isAngryAt(player, level)}
 * （{@code findstr /s /m /c:"isPreventingPlayerRest"} 只命中
 * {@code ServerPlayer} / {@code Monster} / {@code ZombifiedPiglin} 三个 class）。</p>
 *
 * <h3>2.1 客户端拿不到什么（为什么这里是「等价推断」）</h3>
 *
 * <ul>
 *   <li>原版判定整个在<b>服务端</b>类 {@code ServerPlayer} 里，客户端根本没有这段逻辑；
 *       {@code ServerLevel}、{@code ZombifiedPiglin} 那条 {@code isAngryAt(player, serverLevel)}
 *       也是服务端状态（{@code NeutralMob.isAngryAt} 读的是
 *       {@code isAngryAtAllPlayers(ServerLevel)} 与 {@code getPersistentAngerTarget()}，
 *       都是不发给客户端的持久化愤怒数据）。所以客户端<b>无法</b>逐字调用这个谓词。</li>
 *   <li>本实现的等价推断：<b>盒心换成玩家所在方块的底部中心</b>
 *       （原版是床方块；玩家必须紧贴床才能睡，两者最多差 3 格），
 *       <b>水平 / 垂直半径默认取原版的 8 / 5</b>，实体集合取 {@code Monster}，
 *       谓词取「{@code Monster} 默认返回 true」这一支 —— 也就是<b>除了僵尸猪灵以外等价</b>；
 *       僵尸猪灵因为上面那条服务端状态拿不到，采取与客户端路径相同的做法
 *       （范围内一律算「会妨碍睡觉」，宁可多标不误导少标）。这些取舍都写在界面说明里。</li>
 *   
 * </ul>
 *
 * <h3>2.2 触发点是怎么选定的（javap 证据）</h3>
 *
 * <p>1.21.11 里<b>没有</b> {@code ClientboundPlayerSleepPacket} —— 整个 jar 的
 * {@code net/minecraft/network/protocol/game/} 下与睡眠相关的只剩
 * {@code ClientboundGameEventPacket}（其常量表里没有任何睡眠事件）。
 * 「睡没睡成」也不是靠 {@code LocalPlayer.startSleepInBed} 的返回值：</p>
 *
 * <pre>
 * BedBlock.useWithoutItem(BlockState, Level, BlockPos, Player, BlockHitResult)
 *    0: aload_2
 *    1: invokevirtual Level.isClientSide:()Z
 *    4: ifeq          11
 *    7: getstatic     InteractionResult.SUCCESS_SERVER        // ← 客户端直接返回，根本不调 startSleepInBed
 *   10: areturn
 *  ...（服务端分支）
 *  217: aload         4
 *  219: aload_3
 *  220: invokevirtual Player.startSleepInBed:(Lnet/minecraft/core/BlockPos;)Lcom/mojang/datafixers/util/Either;
 *  223: aload         4
 *  225: invokedynamic #294  accept:(Lnet/minecraft/world/entity/player/Player;)Ljava/util/function/Consumer;
 *  230: invokevirtual Either.ifLeft:(Ljava/util/function/Consumer;)Lcom/mojang/datafixers/util/Either;
 *  233: pop
 *  234: getstatic     InteractionResult.SUCCESS_SERVER
 *
 * private static void method_55767(Player, BedSleepingProblem)      // ifLeft 的 lambda
 *    0: aload_1
 *    1: invokevirtual Player$BedSleepingProblem.message:()Lnet/minecraft/network/chat/Component;
 *    4: ifnull        16
 *    7: aload_0
 *    8: aload_1
 *    9: invokevirtual Player$BedSleepingProblem.message:()Lnet/minecraft/network/chat/Component;
 *   12: iconst_1
 *   13: invokevirtual Player.displayClientMessage:(Lnet/minecraft/network/chat/Component;Z)V
 * </pre>
 *
 * <p>而 {@code Player$BedSleepingProblem.NOT_SAFE} 的静态初始化里
 * {@code ldc "block.minecraft.bed.not_safe"} → {@code Component.translatable(String)}
 * （javap {@code Player$BedSleepingProblem.&lt;clinit&gt;:41-53}），所以
 * <b>失败原因 NOT_SAFE ⇔ 客户端最终收到一条键为 {@code block.minecraft.bed.not_safe}
 * 的可翻译消息</b>。这条消息由服务端发出（{@code displayClientMessage}），
 * 客户端经 {@code ClientboundSystemChatPacket} → {@code ClientPacketListener.handleSystemChat}
 * → {@code Minecraft.getChatListener().handleSystemMessage(content, overlay)}
 * （javap {@code handleSystemChat:12-30}）落到聊天栏。</p>
 *
 * <p>因此最稳的客户端可观察信号就是这条消息本身，注入点取
 * {@code ChatListener.handleSystemMessage(Component, boolean)} 的 {@code HEAD}
 * —— 它<b>不依赖语言</b>（读的是组件里的翻译键而不是渲染后的字符串）、
 * <b>不依赖服务端类型</b>（原版服务端 / 插件服只要走原版那条 {@code BedBlock} 路径都一样）、
 * 也<b>不需要</b> {@code @At(target = "Lnet/minecraft/...")} 那种字符串描述符
 * （本项目硬约束 4）。它同时覆盖了 {@code ServerPlayer.startSleepInBed:322-330}
 * 那条 {@code sleep.not_possible}（那是「服务器不允许跳过夜晚」，不是「有怪物」，
 * 所以<b>不</b>算触发条件）。</p>
 *
 * <p>为什么不用 {@code LocalPlayer.startSleepInBed} 的返回值：客户端那条路径压根
 * 不会被调用（上面 {@code useWithoutItem} 的 0-10 分支就是客户端早退），
 * 它只会在服务端被调用；即使把注入写在 {@code Player.startSleepInBed} 上，
 * 客户端也永远收不到 {@code NOT_SAFE}（那要 {@code ServerLevel}）。</p>
 *
 * <h2>3. 高亮怎么画（1.21.9+ 的 RenderState 制）</h2>
 *
 * <p>1.21.9 起实体渲染被拆成「抽帧 → 提交 → 绘制」三段，实体的描边信息落在
 * {@code EntityRenderState.outlineColor}（{@code 0} = {@code NO_OUTLINE}，
 * {@code appearsGlowing()} 的实现就是 {@code outlineColor != 0}）。
 * 写这个字段的<b>唯一</b>地方是 {@code EntityRenderer.extractRenderState} 的末尾
 * （{@code :850-880}：{@code Minecraft.shouldEntityAppearGlowing(entity)}
 * → {@code ARGB.opaque(entity.getTeamColor())}）。而 {@code shouldEntityAppearGlowing}
 * 的第一句就是 {@code Entity.isCurrentlyGlowing()}（{@code :0-4}：
 * {@code invokevirtual Entity.isCurrentlyGlowing:()Z / ifne 47}），
 * 所以需求里点名的三个东西本来就是同一条链：
 * {@code Entity.isCurrentlyGlowing} → {@code Minecraft.shouldEntityAppearGlowing}
 * → {@code EntityRenderState.outlineColor} → {@code OutlineBufferSource}。</p>
 *
 * <p>因此本实现<b>不</b>去改 {@code Minecraft.shouldEntityAppearGlowing}（的做法），
 * 而是在 {@code EntityRenderDispatcher.extractEntity(Entity, float)} 的 {@code TAIL}
 * —— 整个抽帧链的出口、拿到的是完全填好的 {@code EntityRenderState} —— 上写字段：</p>
 *
 * <ul>
 *   <li><b>OUTLINE（描边轮廓）</b>：{@code outlineColor = 0xFFFFFFFF}（仅在原版没给颜色时填，
 *       不覆盖真正发光 / 队伍色的实体）。之后原版自己会走
 *       {@code OutlineBufferSource} + {@code RenderType.outline} 把轮廓画出来
 *       （{@code LevelRenderer.extractVisibleEntities:345-359} 看到
 *       {@code appearsGlowing()} 就把 {@code LevelRenderState.haveGlowingEntities} 置真，
 *       主渲染段的 {@code submitEntities:63-73} 便不会把 {@code outlineColor} 清掉，
 *       {@code method_62214:404-411} 再 {@code outlineBufferSource.endOutlineBatch()} 出图）。</li>
 *   <li><b>GLOW（发光效果）</b>：描边之上再把 {@code EntityRenderState.lightCoords}
 *       改成 {@code LightTexture.FULL_BRIGHT}，模型在暗处也满亮度 —— 原版的
 *       {@code Glowing} 效果本身只有描边，本实现把 GLOW 做成「描边 + 全身自发光」，
 *       两者才有可见区别。</li>
 *   
 * </ul>
 *
 * <h2>4. 线程与失效</h2>
 *
 * <p>点火发生在聊天消息处理（客户端主线程），渲染段只读，两者都在客户端主线程上。
 * {@link #onClientTick()}（{@code Minecraft.tick()} 的 HEAD）只做记账：
 * 换世界 / 退世界立即清空（不留上一局的实体强引用），到期把名单清空。
 * <b>这里没有任何实体查询</b>，所以「瞬间点火 + 定时熄灭」不会退化成持续扫描。</p>
 *
 * <h2>5. 性能与兼容性</h2>
 *
 * <p>整条链上只有<b>一次</b> {@code getEntitiesOfClass(Monster.class, AABB)}
 * （走区块实体段索引，不是全表扫描），发生在玩家右键床失败的那一刻；
 * 名单通常不超过个位数实体，渲染段按名单长度线性提交。
 * 只碰 {@code outlineColor} / {@code lightCoords} 两个 RenderState 字段与一次
 * {@code RenderTypes.lines()} 提交，不改 pipeline、不改 RenderType、不写信道，
 * 与光影 / 钠没有状态冲突；BOX 用的是原版方框轮廓同一个 {@code lines()} 渲染类型，
 * 与「连接方块轮廓」之类的方块轮廓改动互不干扰（那条走
 * {@code LevelRenderer.renderHitOutline}）。</p>
 */
public final class SleepMonsterHighlight
{
    // ------------------------------------------------------------------
    // 原版参数（javap ServerPlayer.startSleepInBed 字节码 :184-192 的 8.0d / 5.0d）
    // ------------------------------------------------------------------

    /** 原版水平半径（格）。 */
    public static final double VANILLA_HORIZONTAL_RANGE = 8.0D;

    /** 原版垂直半径（格）。 */
    public static final double VANILLA_VERTICAL_RANGE = 5.0D;

    /**
     * 睡觉失败的原因键（javap {@code Player$BedSleepingProblem.<clinit>:41-53} 的
     * {@code ldc "block.minecraft.bed.not_safe"}）—— 客户端点火就认这一个键。
     *
     * <p>其余三个键（{@code too_far_away} / {@code obstructed} / {@code occupied}）
     * 与「附近有怪物」无关，<b>不</b>触发高亮：前者是距离 / 遮挡 / 被占，
     * 后者的怪物本来就不是原因。{@code sleep.not_possible}（服务器不允许跳过夜晚）
     * 同理不算。</p>
     */
    public static final String NOT_SAFE_MESSAGE_KEY = "block.minecraft.bed.not_safe";

    /** 原版不带队伍时的描边色（{@code Entity.getTeamColor()} 的默认白）。 */
    private static final int OUTLINE_WHITE = 0xFFFFFFFF;

    /** BOX 的线框颜色（不透明红，和原版方块轮廓的黑/高对比度区分开）。 */
    private static final int BOX_COLOR = 0xFFFF5555;

    /** BOX 线宽，与方块轮廓同量级。 */
    private static final float BOX_LINE_WIDTH = 1.5F;

    /**
     * 当前需要高亮的实体快照（{@code Entity} 没有覆写 {@code equals}，所以这是恒等集合）。
     *
     * <p>只在客户端主线程上读写（点火写、tick 记账写、渲染读）。</p>
     */
    private static final Set<Entity> HIGHLIGHTED = new HashSet<>();

    /** 名单所属的世界，换世界立刻失效（也顺手丢掉旧世界的实体强引用）。 */
    private static Level cachedLevel;

    /**
     * 快照到期的时刻（{@code System.nanoTime()} 口径，{@code 0} = 没有生效中的快照）。
     *
     * <p>用单调时钟而不是 tick 计数：即使某一帧 / 某一 tick 被卡住很久，
     * 「一小段时间」也只会长一点点，不会因为掉帧而整段延长。</p>
     */
    private static long highlightUntilNanos;

    /** 只打一次的「首次生效」日志。 */
    private static boolean loggedFirstUse;

    private SleepMonsterHighlight()
    {
    }

    // ------------------------------------------------------------------
    // 开关 / 样式
    // ------------------------------------------------------------------

    /** 总开关。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.SLEEP_MONSTER_HIGHLIGHT.getBooleanValue();
    }

    /** 当前样式枚举（拿不到时回退 OUTLINE）。 */
    public static ConfigEnums.SleepMonsterHighlightStyle getStyle()
    {
        IConfigOptionListEntry value = PersonalConfig.SleepMonsterHighlight.STYLE.getOptionListValue();

        if (value instanceof ConfigEnums.SleepMonsterHighlightStyle style)
        {
            return style;
        }

        return ConfigEnums.SleepMonsterHighlightStyle.OUTLINE;
    }

    /** 是否走「描边 / 发光」（两者都在 RenderState 上写描边，只是 GLOW 多一个满亮度）。 */
    public static boolean isOutlineOrGlow()
    {
        ConfigEnums.SleepMonsterHighlightStyle style = getStyle();
        return style == ConfigEnums.SleepMonsterHighlightStyle.OUTLINE
                || style == ConfigEnums.SleepMonsterHighlightStyle.GLOW;
    }

    /** 是否走「方框」。 */
    public static boolean isBox()
    {
        return getStyle() == ConfigEnums.SleepMonsterHighlightStyle.BOX;
    }

    /** 某实体是否在本次高亮名单里。 */
    public static boolean isHighlighted(Entity entity)
    {
        return HIGHLIGHTED.isEmpty() == false && HIGHLIGHTED.contains(entity);
    }

    /** 名单大小（调试 / 日志用）。 */
    public static int highlightedCount()
    {
        return HIGHLIGHTED.size();
    }

    /** 当前是否有生效中的快照（{@code 0} 或已过期都算没有）。 */
    public static boolean isActive()
    {
        return highlightUntilNanos != 0L && System.nanoTime() < highlightUntilNanos;
    }

    /** 高亮时长（ tick）—— 配置项 {@code sleepMonsterHighlightDuration}。 */
    public static int highlightDurationTicks()
    {
        return PersonalConfig.SleepMonsterHighlight.HIGHLIGHT_DURATION.getIntegerValue();
    }

    // ------------------------------------------------------------------
    // 触发：睡觉失败的那条消息
    // ------------------------------------------------------------------

    /**
     * 客户端收到聊天 / 系统消息时的入口 —— 只认「睡不着」那一条。
     *
     * <p>调用点：{@link ink.xiuming.xtweak.mixin.SleepThreatChatMixin}
     * 注入 {@code ChatListener.handleSystemMessage(Component, boolean)} 的 {@code HEAD}。</p>
     *
     * <p>命中时做<b>唯一一次</b>实体扫描并写下快照与到期时刻；没有命中时一行都不做。</p>
     *
     * @param message 这条消息的组件（可能是可翻译组件，也可能是拼出来的复合组件）
     */
    public static void onChatMessage(Component message)
    {
        if (isEnabled() == false || message == null || containsTranslatableKey(message, NOT_SAFE_MESSAGE_KEY) == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;

        if (level == null || player == null)
        {
            return;
        }

        // 原版 ServerPlayer.startSleepInBed:177-181 是 if (!isCreative())，创造模式整段跳过
        if (player.isCreative())
        {
            return;
        }

        // 前置条件（点火时刻判定一次，之后不再重判 —— 这正是「瞬时」的语义）
        if (PersonalConfig.SleepMonsterHighlight.NIGHT_ONLY.getBooleanValue() && isNight(level) == false)
        {
            return;
        }

        if (PersonalConfig.SleepMonsterHighlight.BED_ONLY.getBooleanValue() && isHoldingBed(player) == false)
        {
            return;
        }

        double horizontal = PersonalConfig.SleepMonsterHighlight.RANGE.getDoubleValue();
        double vertical = verticalRangeFor(horizontal);

        // 等价推断：原版盒心是床方块底部中心（Vec3.atBottomCenterOf(bedPos)），
        // 客户端拿不到床的位置，这里用玩家所在方块的底部中心代替（最多差 3 格）
        Vec3 center = Vec3.atBottomCenterOf(player.blockPosition());
        AABB box = new AABB(
                center.x - horizontal, center.y - vertical, center.z - horizontal,
                center.x + horizontal, center.y + vertical, center.z + horizontal);

        List<Monster> monsters = level.getEntitiesOfClass(Monster.class, box, SleepMonsterHighlight::preventsRest);

        HIGHLIGHTED.clear();
        HIGHLIGHTED.addAll(monsters);
        cachedLevel = level;
        highlightUntilNanos = System.nanoTime() + highlightDurationTicks() * 50_000_000L;

        if (loggedFirstUse == false)
        {
            loggedFirstUse = true;
            XtweakLog.debug("高亮影响睡觉的怪物", "首次生效",
                    "已生效（纯客户端，瞬时触发）：本次命中 {} 只，半径 水平 {} / 垂直 {}，时长 {} tick，样式 {}",
                    monsters.size(), horizontal, vertical, highlightDurationTicks(),
                    getStyle().getStringValue());
        }
    }

    /**
     * 组件树里是否含有指定的翻译键。
     *
     * <p>只认 {@code TranslatableContents.getKey()}，<b>不看渲染后的字符串</b> ——
     * 这样中英文 / 任意语言包 / 服务器改过语言文件都不会漏判或误判。
     * 递归走一遍 {@code getSiblings()}（原版会把这条消息包一层，
     * 例如 {@code displayClientMessage} 之后的行首缩进 / 颜色修饰）。</p>
     */
    private static boolean containsTranslatableKey(Component component, String key)
    {
        if (component == null)
        {
            return false;
        }

        ComponentContents contents = component.getContents();

        if (contents instanceof TranslatableContents translatable && key.equals(translatable.getKey()))
        {
            return true;
        }

        for (Component sibling : component.getSiblings())
        {
            if (containsTranslatableKey(sibling, key))
            {
                return true;
            }
        }

        return false;
    }

    // ------------------------------------------------------------------
    // 每 tick 记账（不是扫描）
    // ------------------------------------------------------------------

    /**
     * 客户端每 tick 的记账 —— <b>只做清空，不做任何实体查询</b>。
     *
     * <p>调用点：{@link ink.xiuming.xtweak.mixin.SleepThreatTickMixin}
     * 注入 {@code Minecraft.tick()} 的 {@code HEAD}。两个职责：</p>
     * <ol>
     *   <li>换世界 / 退世界（{@code level} 实例变了）→ 立刻丢掉名单；
     *   <li>快照到期 → 清空名单（渲染侧因此当帧就不再画）。</li>
     * </ol>
     *
     * <p><b>这里没有 {@code getEntitiesOfClass}</b>：名单只在
     * {@link #onChatMessage(Component)} 里产生一次，这就是需求 #1 要的「瞬时 +
     * 高亮一小段时间 + 期间不重扫」。</p>
     */
    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;

        // 换世界 / 退世界：先把旧名单清掉，避免残留强引用
        if (cachedLevel != level)
        {
            cachedLevel = level;
            HIGHLIGHTED.clear();
            highlightUntilNanos = 0L;
        }

        if (HIGHLIGHTED.isEmpty())
        {
            return;
        }

        if (isEnabled() == false || System.nanoTime() >= highlightUntilNanos)
        {
            HIGHLIGHTED.clear();
            highlightUntilNanos = 0L;
        }
    }

    /**
     * 垂直半径：默认等于原版的 5；玩家把水平半径调离 8 之后按同比例缩放。
     *
     * <p>原版那个 AABB 是写死的 {@code ±8 / ±5}（看到「8.0d / 5.0d」两个常量），
     * 并没有「垂直 = 水平 × 5/8」这种换算；这里定这条规则只是为了让「范围」这一个
     * 配置项同时管住两个轴，且<b>在默认值 8.0 时与原版等价</b>。</p>
     */
    public static double verticalRangeFor(double horizontal)
    {
        if (horizontal == VANILLA_HORIZONTAL_RANGE)
        {
            return VANILLA_VERTICAL_RANGE;
        }

        return VANILLA_VERTICAL_RANGE * (horizontal / VANILLA_HORIZONTAL_RANGE);
    }

    /**
     * 客户端能算的那部分「会妨碍睡觉」谓词。
     *
     * <p>原版是 {@code Monster.isPreventingPlayerRest(ServerLevel, Player)}：
     * 基类 {@code Monster} 返回 {@code true}，全 jar 只有 {@code ZombifiedPiglin}
     * 覆写成 {@code isAngryAt(player, level)}（服务端持久的愤怒数据，客户端不可见）。
     * 所以这里对 {@code Monster} 一律算「妨碍」，僵尸猪灵也一样 ——
     * 与的客户端路径同策略，宁可多标。</p>
     */
    private static boolean preventsRest(Monster monster)
    {
        return monster.isAlive();
    }

    /**
     * 重现原版经典的夜晚判定（1.21.11 的 {@code Level} 里已经没有
     * {@code isNight()} 了，只有 {@code getDayTime()} 与
     * {@code dimensionType().hasFixedTime()} —— 两项都经 javap 确认存在）。
     */
    private static boolean isNight(Level level)
    {
        if (level.dimensionType().hasFixedTime())
        {
            return false;
        }

        long time = level.getDayTime() % 24000L;
        return time >= 13000L && time <= 23000L;
    }

    /** 主手或副手拿着床（任何颜色的床，{@code BedBlock} 的实例）。 */
    private static boolean isHoldingBed(LocalPlayer player)
    {
        return isBed(player.getMainHandItem()) || isBed(player.getOffhandItem());
    }

    private static boolean isBed(ItemStack stack)
    {
        return stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof BedBlock;
    }

    // ------------------------------------------------------------------
    // 渲染：把样式写到抽帧产出的 EntityRenderState 上
    // ------------------------------------------------------------------

    /**
     * 在 {@code EntityRenderDispatcher.extractEntity} 的出口处给名单内的实体打上描边
     * （GLOW 再补一个满亮度）。
     *
     * <p>调用点：{@link ink.xiuming.xtweak.mixin.SleepThreatRenderMixin}。</p>
     *
     * @param entity      这一帧被抽帧的实体
     * @param renderState 已经填好的实体渲染状态；可能为 {@code null}（异常路径）
     */
    public static void applyRenderState(Entity entity, EntityRenderState state)
    {
        if (state == null || isActive() == false || isOutlineOrGlow() == false || isHighlighted(entity) == false)
        {
            return;
        }

        // outlineColor == 0 就是 NO_OUTLINE；已经发光的实体（药水 / 队伍）保持原色不动
        if (state.outlineColor == 0)
        {
            state.outlineColor = OUTLINE_WHITE;
        }

        if (getStyle() == ConfigEnums.SleepMonsterHighlightStyle.GLOW)
        {
            state.lightCoords = LightTexture.FULL_BRIGHT;
        }
    }

    // ------------------------------------------------------------------
    // 渲染：BOX 样式的线框提交
    // ------------------------------------------------------------------

    /**
     * 在 {@code LevelRenderer.submitEntities} 的出口处，把名单内实体的包围盒以线框提交。
     *
     * <p>调用点：{@link ink.xiuming.xtweak.mixin.SleepThreatBoxMixin}。</p>
     */
    public static void submitBoxes(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector collector)
    {
        if (HIGHLIGHTED.isEmpty() || isActive() == false || isBox() == false || levelRenderState == null)
        {
            return;
        }

        Vec3 cameraPos = levelRenderState.cameraRenderState.pos;

        if (cameraPos == null)
        {
            return;
        }

        for (Entity entity : new ArrayList<>(HIGHLIGHTED))
        {
            // 快照期间实体可能已经死了 / 被移除了：跳过即可，不补扫
            if (entity.isRemoved() || entity.isAlive() == false)
            {
                continue;
            }

            AABB box = entity.getBoundingBox().inflate(0.05D);

            // 线与实体一样是相机相对坐标：把盒子平移到原点附近再提交，偏移量单独传给写出函数
            double offsetX = box.minX - cameraPos.x;
            double offsetY = box.minY - cameraPos.y;
            double offsetZ = box.minZ - cameraPos.z;
            VoxelShape shape = Shapes.create(box.move(-box.minX, -box.minY, -box.minZ));

            // 颜色 / 粗细 / 穿透 取自「高亮方式」的错误组（统一开关关闭时用本功能原色）
            int color = HighlightStyles.color(HighlightStyles.Kind.ERROR, BOX_COLOR);
            float width = HighlightStyles.width(HighlightStyles.Kind.ERROR, BOX_LINE_WIDTH);
            boolean penetrate = HighlightStyles.penetrate(HighlightStyles.Kind.ERROR);

            RenderType lineType = HighlightStyles.linesType(penetrate);
            int lineMask = HighlightStyles.maskOf(lineType);

            // 登记「这条管线刚刚是本功能在用」——渲染崩溃时用它做归因
            GeometrySources.markAt("睡眠怪物高亮", lineType,
                    entity.getX(), entity.getY(), entity.getZ());

            collector.submitCustomGeometry(poseStack, lineType,
                    (pose, consumer) -> writeBoxEdges(consumer, pose, shape, offsetX, offsetY, offsetZ,
                            color, width, lineMask));
        }
    }

    /**
     * 逐条边写出线框顶点 —— 与 {@code ShapeRenderer} 私有边写法一致
     * （{@code method_62299} 字节码：法线 = 终点-起点单位向量）。
     *
     * <p>法线与线宽按<b>管线要求的顶点元素</b>写（{@code mask}）——
     * 穿透渲染用的是 {@code POSITION_COLOR} 管线，没有法线与线宽，
     * 无条件写就会在缓冲刷新时抛「Missing elements」。</p>
     */
    private static void writeBoxEdges(VertexConsumer consumer,
                                      PoseStack.Pose pose,
                                      VoxelShape shape,
                                      double offsetX, double offsetY, double offsetZ,
                                      int color, float lineWidth, int mask)
    {
        shape.forAllEdges((x1, y1, z1, x2, y2, z2) ->
        {
            Vector3f normal = new Vector3f(
                    (float) (x2 - x1), (float) (y2 - y1), (float) (z2 - z1)).normalize();

            HighlightStyles.vertex(consumer, pose, color, mask, lineWidth,
                    normal.x, normal.y, normal.z,
                    (float) (x1 + offsetX), (float) (y1 + offsetY), (float) (z1 + offsetZ));

            HighlightStyles.vertex(consumer, pose, color, mask, lineWidth,
                    normal.x, normal.y, normal.z,
                    (float) (x2 + offsetX), (float) (y2 + offsetY), (float) (z2 + offsetZ));
        });
    }
}
