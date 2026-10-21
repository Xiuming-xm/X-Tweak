package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import ink.xiuming.xtweak.config.XTweakConfigs;

import java.util.List;

/**
 * 右键格挡 —— <b>纯客户端</b>的第一人称 / 第三人称「格挡姿态」表现。
 *
 * <h2>⚠️ 它不会真正减免任何伤害</h2>
 *
 * <p>本类只做两件事，都发生在<b>渲染阶段</b>：</p>
 * <ol>
 *   <li>{@code ItemInHandRenderer} 里那只「拿剑的手」的 {@code PoseStack} 变换
 *       （第一人称视角：剑被举到身前像 1.7 的格挡姿势，可选择同时把副手盾牌藏起来）；</li>
 *   <li>{@code AvatarRenderState} 上的 {@code leftArmPose} / {@code rightArmPose}
 *       渲染状态字段（第三人称视角：那条手臂摆成原版的 {@code BLOCK} 姿态）。</li>
 * </ol>
 *
 * <p>两者都<b>没有</b>碰下面这些东西，所以「格挡」不会产生任何实际效果：</p>
 * <ul>
 *   <li>不发任何网络包 —— 既不写 {@code ServerboundUseItemPacket}，也不写
 *       {@code ServerboundPlayerActionPacket}，全类唯一的游戏交互是
 *       {@link Minecraft#options} 的<b>只读</b> {@code keyUse.isDown()}；</li>
 *   <li>不改 {@code Player#isBlocking()} / {@code isUsingItem()} /
 *       {@code getUseItem()} —— 服务端的 {@code ServerGamePacketListenerImpl} 与被攻击时的
 *       {@code LivingEntity#hurtServer} 完全看不到本功能，减伤判定（原版盾牌那套
 *       {@code isDamageSourceBlocked}）依旧只认真正举起来的盾；</li>
 *   <li>不改任何实体属性、伤害倍率、护甲值或 {@code DamageSource}；</li>
 *   
 * </ul>
 *
 * <p>换句话说：<b>关了就是原版，开着也只是「看起来像在格挡」</b>。
 * 服务端仍然按「你手里拿着一把剑、没有任何减伤」来计算伤害。</p>
 *
 * <h2>实现机制（先读源码再动手）</h2>
 *
 * <p>本工程的目标版本是 <b>1.21.11</b>（Mojang 官方映射），所以
 * {@code net.minecraft.client.renderer.ItemInHandRenderer} 等目标类 / 字段 / 方法名
 * 都能逐字对照，不需要 yarn/官方 互译。</p>
 *
 * <p>本功能拆成两个模块：</p>
 *
 * <ul>
 *   <li><b>「右键格挡」（{@code shieldStance} 总开关，默认 {@code false}）</b>
 *       —— 实现全在 {@code mixin/ShieldStanceItemInHandMixin}：
 *       <ul>
 *         <li>在 {@code renderArmWithItem} 的 <b>HEAD</b> 注入并
 *             {@code ci.cancel()}，然后用 {@code poseStack} 自己摆姿势再
 *             {@code this.renderItem(...)} 重画一次 —— 也就是<b>整个替换掉主手物品的渲染</b>；</li>
 *         <li>触发条件：
 *             {@code 总开关 && 主手是剑 && (keyUse.isDown() || 自动模式命中目标 || 设置界面正打开)}，
 *             其中「主手是剑」判的是 {@code ItemTags.SWORDS}；</li>
 *         <li>若副手拿着盾牌，直接 {@code ci.cancel()} 掉副手那次调用 ——
 *             把副手物品藏起来（{@code shieldStanceHideOffhandItem}，默认开），让画面只剩剑；</li>
 *         <li>{@code renderOldSwordStance()} 是那段格挡姿势的数学：
 *             {@code translate(-0.2, 0.126, 0.2)}、
 *             {@code Axis.XP -102.25°}、{@code Axis.YP i*15°}、{@code Axis.ZP i*80°}
 *             （{@code i} = ±1，按主手左右取符号）；</li>
 *       </ul>
 *   </li>
 *   <li><b>「自动格挡」（{@code shieldStanceAutoHold}，默认 {@code false}）</b>
 *       —— 不按右键，只要 {@code shieldStanceRange}（默认 {@code 3.0} 格）内有别的玩家
 *       就自动摆姿势。判定 {@code isEntityInRange()}：
 *       以自己为中心取边长 {@code 2*r} 的 {@code AABB}，筛
 *       {@code e instanceof Player && !isSpectator() && isAlive()}，再逐个
 *       {@code distanceTo(entity) <= r}。</li>
 *   <li>第三人称那一半在 {@code mixin/ShieldStanceAvatarMixin}：
 *       {@code 总开关 && keyUse.isDown() && 主手是剑} 时，把
 *       {@code AvatarRenderState.rightArmPose}（或 {@code leftArmPose}）设成
 *       {@code HumanoidModel.ArmPose.BLOCK}。</li>
 * </ul>
 *
 * <h2>配置项一览（本实现）</h2>
 *
 * <pre>
 * 本实现配置名                          默认值    说明
 * shieldStance（总开关）                false     「右键格挡」总开关
 * shieldStanceOffsetX / Y / Z           0        剑的平移微调
 * shieldStanceAnimSpeed                 1.0      抬手瞬间的摆动幅度
 * shieldStanceAutoHold                  false    附近有人就自动摆姿势
 * shieldStanceRange                     3.0      上面那个判定半径
 * shieldStanceHideOffhandItem           true     是否藏起副手物品
 * </pre>
 *
 * <h2>javap 证据（1.21.11 官方映射 jar）</h2>
 *
 * <p>命令 {@code javap -p -c -cp <jar> net.minecraft.client.renderer.ItemInHandRenderer}，
 * 完整输出留档在本工程的过程资料目录里。</p>
 *
 * <pre>
 * public class net.minecraft.client.renderer.ItemInHandRenderer {        // ← class，不是 interface
 *   private net.minecraft.world.item.ItemStack mainHandItem;             // 偏移 2131 putfield #193
 *   private float mainHandHeight;                                        // 偏移 2158 putfield #603
 *   private float oMainHandHeight;                                       // 偏移 2113 putfield #601
 *   private void applyItemArmTransform(com.mojang.blaze3d.vertex.PoseStack,
 *                                      net.minecraft.world.entity.HumanoidArm, float);
 *   public void renderItem(LivingEntity, ItemStack, ItemDisplayContext,
 *                          PoseStack, SubmitNodeCollector, int);
 *   private void renderArmWithItem(AbstractClientPlayer, float, float, InteractionHand, float,
 *                                  ItemStack, float, PoseStack, SubmitNodeCollector, int);
 * }
 *
 * 字节码里「某个靶子出现几次」（本实现一律不用 @At(target=...)，所以全都写 HEAD / TAIL）：
 *   PoseStack.pushPose()V                      在 renderArmWithItem 里出现 1 次（偏移 46）
 *   PoseStack.popPose()V                       在 renderArmWithItem 里出现 1 次（偏移 1518）
 *   ItemInHandRenderer.applyItemArmTransform    在 renderArmWithItem 里出现 5 次
 *                                              （偏移 171 / 626 / 710 / 1348 / 1415）
 *   → 5 次意味着任何 @At(target=...applyItemArmTransform) 都必须写 ordinal，
 *     否则 defaultRequire = 1 下会「撞多候选」启动即崩。所以这里只写 @At("HEAD") / @At("TAIL")。
 *
 * mainHandHeight 的读点（javap 实测：renderArmWithItem 完全不读它，
 * 全类 21 处引用只分布在 tick()V 与 itemUsed()V 两个方法里）：
 * tick()V 偏移 2152/2158 / 2195/2198/2204 / 2218，换物品判定在偏移 2217-2224
 *     if (mainHandHeight < 0.1F) mainHandItem = player.getMainHandItem();
 *   即「钉住高度」只会让「切换物品时画面滞后」，不会改任何游戏状态。
 * </pre>
 */
public final class ShieldStance
{
    private ShieldStance()
    {
    }

    // ------------------------------------------------------------------
    // 触发判定
    // ------------------------------------------------------------------

    /**
     * 这一只手当前是否应该画成格挡姿态。
     *
     * <p>第一人称与第三人称共用这一个判定入口，于是两者永远同进同出。</p>
     *
     * <p>⚠️ 只读 {@code options.keyUse.isDown()}，<b>不消费点击</b>、不改 {@code useItem}，
     * 所以按住右键该用物品还是照常用（剑本来就没有使用动作，所以对剑毫无影响）。</p>
     */
    public static boolean isBlockArmActive(InteractionHand hand)
    {
        if (XTweakConfigs.Features.PVP_BLOCKING.getBooleanValue() == false)
        {
            return false;
        }

        Minecraft client = Minecraft.getInstance();

        if (client == null || client.player == null || hand == null)
        {
            return false;
        }

        Player player = client.player;

        if (player.getMainHandItem().is(net.minecraft.tags.ItemTags.SWORDS) == false)
        {
            return false;
        }

        return isUseKeyDown() || isAutoHoldActive();
    }

    /**
     * 副手那个物品要不要在<b>第一人称</b>里藏起来。
     *
     * <p>本实现抽成开关（{@code shieldStanceHideOffhandItem}），默认 <b>true</b> ——
     * 也就是默认保持「有盾就藏、画面只剩剑」这一观感。
     * 只影响第一人称那只手的渲染，副手物品本身、它的耐久与任何判定都不受影响。</p>
     */
    public static boolean shouldHideOffhandItem(InteractionHand hand)
    {
        return hand == InteractionHand.OFF_HAND
                && XTweakConfigs.Features.PVP_BLOCKING.getBooleanValue()
                && PersonalConfigValue.hideOffhandItem()
                && isBlockArmActive(hand);
    }

    /** 只读按键状态；{@code options} 在极早期可能为 null，套一层保护。 */
    private static boolean isUseKeyDown()
    {
        Minecraft client = Minecraft.getInstance();

        return client != null && client.options != null && client.options.keyUse.isDown();
    }

    private static boolean isAutoHoldActive()
    {
        if (XTweakConfigs.Features.PVP_BLOCKING.getBooleanValue() == false
                || PersonalConfigValue.autoHold() == false)
        {
            return false;
        }

        return hasOtherPlayerInRange(PersonalConfigValue.range());
    }

    /**
     * 「附近有没有别的玩家」—— 沿用的做法 {@code ItemInHandRendererMixin.java:46-59}。
     *
     * <p>只读客户端世界（{@code client.level.getEntities}），纯本地判定，
     * 不发包、不查服务端。</p>
     */
    public static boolean hasOtherPlayerInRange(double range)
    {
        Minecraft client = Minecraft.getInstance();

        if (client == null || client.player == null || client.level == null || range <= 0.0)
        {
            return false;
        }

        Player self = client.player;
        Vec3 pos = self.position();
        AABB area = new AABB(pos.x - range, pos.y - range, pos.z - range,
                pos.x + range, pos.y + range, pos.z + range);

        List<Entity> entities = client.level.getEntities(self, area,
                (entity) -> entity instanceof Player && entity.isSpectator() == false && entity.isAlive());

        for (Entity entity : entities)
        {
            if (self.distanceTo(entity) <= range)
            {
                return true;
            }
        }

        return false;
    }

    // ------------------------------------------------------------------
    // 摆姿势用的数值
    // ------------------------------------------------------------------

    public static float offsetX()
    {
        return PersonalConfigValue.offsetX();
    }

    public static float offsetY()
    {
        return PersonalConfigValue.offsetY();
    }

    public static float offsetZ()
    {
        return PersonalConfigValue.offsetZ();
    }

    /** 过渡速度：越大越快贴到格挡姿势（默认 1.0）。 */
    public static float animSpeed()
    {
        return PersonalConfigValue.animSpeed();
    }

    public static int armSide(HumanoidArm arm)
    {
        return arm == HumanoidArm.RIGHT ? 1 : -1;
    }

    // ------------------------------------------------------------------
    // 第一人称：把 PoseStack 摆成「举剑格挡」
    // ------------------------------------------------------------------

    /**
     * 先做通用的手臂 / 物品定位 —— 等价于
     * {@code applyHeldItemPositionOffset} + {@code applyItemArmTransform(poseStack, arm, 0.0F)} 这两步。
     *
     * <p>注意这里传的 {@code equippedProgress} 是常量 {@code 0.0F}（不是原版那个
     * {@code fload 7}）：格挡姿势不应该跟着「掏出物品」的插值上下浮动，
     * 否则钉住的 {@code mainHandHeight} 反而会露出破绽。</p>
     *
     * @param shadow {@code ItemInHandRenderer} 自己的私有方法 {@code applyItemArmTransform}，
     *               由 mixin 的 {@code @Shadow} 暴露出来（本类不能直接引用私有方法，
     *               所以通过 {@link ArmTransform} 这个函数式接口回调）。
     * @param swingProgress 原版 {@code renderArmWithItem} 的第 5 个 float 参数
     *               （javap：{@code fload 5}，局部变量表里就是 {@code swingProgress}）；
     *               用的是同一个值（{@code Mth.sqrt(h)}）。
     */
    public static void applyBlockArmStance(com.mojang.blaze3d.vertex.PoseStack poseStack, HumanoidArm arm,
            float swingProgress, int side, ArmTransform shadow)
    {
        poseStack.translate(offsetX() * side, offsetY(), offsetZ());
        shadow.apply(poseStack, arm, 0.0F);

        // 抬手 / 收手的过渡：swingProgress 是原版穿进来的挥手进度（0 = 静止，1 = 挥到最开）。
        // 用 1.0F - sin(sqrt(h) * PI) 做「抬手那一瞬间」的插值。
        float blend = 1.0F - Mth.sin(Mth.sqrt(swingProgress) * (float) Math.PI);

        applyOldSwordStance(poseStack, side, swingProgress, blend, animSpeed());
    }

    /**
     * <b>本功能唯一的格挡姿势</b> —— 1.7 姿势 + 抬手那一瞬间的摆动。
     *
     * <p>其它几种姿势（推 / 1.7+ / 新版）按用户要求已<b>整体删除</b>：
     * 本方法不再有 {@code switch}，也没有任何「切换姿势」的入口，
     * 配置里对应的姿势枚举一并移除。</p>
     *
     * <p>{@code speed} 在这唯一一种姿势里的作用是：
     * 缩放「抬手那一瞬间」那一段位移，
     * 不影响任何动画计时 / 攻击速度 / 伤害判定。</p>
     *
     * @param swingProgress 原版 {@code renderArmWithItem} 的挥手进度
     * @param blend         {@code 1 - sin(sqrt(swingProgress) * PI)}，抬手 / 收手插值
     * @param speed         {@code shieldStanceAnimSpeed}（默认 1.0）
     */
    private static void applyOldSwordStance(com.mojang.blaze3d.vertex.PoseStack poseStack, int side,
            float swingProgress, float blend, float speed)
    {
        float sqrt = Mth.sqrt(swingProgress);
        float scale = Mth.clamp(speed, 0.0F, 4.0F);

        poseStack.translate(side * (-0.139F * blend * scale), 0.06F * blend * scale, 0.20F * blend * scale);
        poseStack.translate(side * 0.430F, -0.190F, 0.520F);
        poseStack.translate(side * -0.141F, 0.08F, -0.72F);

        float f17 = Mth.sin(swingProgress * swingProgress * (float) Math.PI);
        float f22 = Mth.sin(sqrt * (float) Math.PI);
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * (45.0F + f17 * -20.0F)));
        poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * f22 * -20.0F));
        poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(f22 * -80.0F));
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * -45.0F));
        renderOldSwordStance(poseStack, side);
    }

    /**
     * 1.7 那把「举在身前」的剑的固定姿态（这段是 1.7 客户端
     * 格挡分支里的常量）。
     */
    private static void renderOldSwordStance(com.mojang.blaze3d.vertex.PoseStack poseStack, int side)
    {
        poseStack.translate(-0.2F, 0.126F, 0.2F);
        poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-102.25F));
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * 15.0F));
        poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * 80.0F));
    }

    /** {@code @Shadow} 出来的私有方法 {@code applyItemArmTransform} 的回调壳。 */
    @FunctionalInterface
    public interface ArmTransform
    {
        void apply(com.mojang.blaze3d.vertex.PoseStack poseStack, HumanoidArm arm, float equippedProgress);
    }

    // ------------------------------------------------------------------
    // tick 时钉住手臂高度
    // ------------------------------------------------------------------

    /**
     * 本机玩家正在摆格挡姿势时，把「主手举起高度」钉在 {@code 1.0F}。
     *
     * <p>为什么需要：原版 {@code ItemInHandRenderer.tick()} 里有两件事都看这个高度
     * （javap 偏移 2152-2158 / 2195-2204 / 2217-2224）：</p>
     * <ol>
     *   <li>高度没到 {@code 0.1F} 时才会把 {@code mainHandItem} 换成手上的物品
     *       （偏移 2217-2224），也就是说高度被钉死后，<b>切换物品时画面不会立刻更新</b>；</li>
     *   <li>高度参与「掏出物品」的上举插值。</li>
     * </ol>
     *
     * <p>所以本方法做两件事：钉死
     * {@code mainHandHeight} / {@code oMainHandHeight}，并把 {@code mainHandItem}
     * 手动同步成「玩家手上真正拿着的那一件」。</p>
     *
     * <p><b>纯表现</b>：这两个字段只被 {@code tick()} 与 {@code itemUsed()} 读写，
     * 不参与任何伤害 / 命中 / 服务端同步计算；而且渲染时主手物品是被我们整个替换掉的
     * （见 {@code ShieldStanceItemInHandMixin} 的 HEAD cancel），
     * 所以这份高度只影响「原版那条渲染路径要不要接管」。</p>
     *
     * @return 是否动了手（{@code false} = 完全按原版走）
     */
    public static boolean pinMainHandHeight(net.minecraft.client.renderer.ItemInHandRenderer renderer,
            HeightAccess height)
    {
        if (XTweakConfigs.Features.PVP_BLOCKING.getBooleanValue() == false
                || isBlockArmActive(InteractionHand.MAIN_HAND) == false)
        {
            return false;
        }

        Minecraft client = Minecraft.getInstance();

        if (client == null || client.player == null)
        {
            return false;
        }

        ItemStack held = client.player.getMainHandItem();

        height.set(1.0F);

        if (ItemStack.matches(held, height.visibleItem()) == false)
        {
            height.setVisibleItem(held);
        }

        return true;
    }

    /**
     * 专门给 {@code @Mixin(ItemInHandRenderer.class)} 用的「钉高度」回调接口。
     *
     * <p><b>为什么不直接在这个类里 {@code @Shadow}：</b>{@code ShieldStance} 不是 mixin，
     * 不能出现在 mixin 目标类的字段上；这些私有字段只能由 mixin 通过
     * {@code @Shadow} 拿到，再回调进来。这样做也让 {@link ShieldStance} 保持纯粹的逻辑类，
     * 方便单测与阅读。</p>
     */
    public interface HeightAccess
    {
        /** 写 {@code ItemInHandRenderer.mainHandHeight} 与 {@code oMainHandHeight}。 */
        void set(float value);

        /** 读 {@code ItemInHandRenderer.mainHandItem}。 */
        ItemStack visibleItem();

        /** 写 {@code ItemInHandRenderer.mainHandItem}。 */
        void setVisibleItem(ItemStack stack);
    }

    /**
     * 第三人称「这只手臂该摆什么姿势」。
     *
     * <p>做法是把 {@code state.rightArmPose} 写成
     * {@code HumanoidModel.ArmPose.BLOCK}；
     * 本实现多加了一条「别把正在用的东西的姿势顶掉」的保护：
     * 原版在客户端玩家身上会用 {@code getArmPose(...)} 算出
     * {@code BOW_AND_ARROW} / {@code CROSSBOW_CHARGE} / {@code SPYGLASS} 等姿势
     * （javap {@code AvatarRenderer.getArmPose} 的 tableswitch 分支），
     * 那些姿势一旦被顶掉，拉弓 / 看望远镜的第三视觉会明显错位。剑不会是那些物品，
     * 但副手 / 主手组合仍有可能，所以只在姿势属于「空手 / 普通物品」时才覆盖。</p>
     */
    public static boolean shouldOverrideAvatarArmPose(Avatar entity, HumanoidArm arm,
            net.minecraft.client.model.HumanoidModel.ArmPose current)
    {
        if (isBlockArmActive(InteractionHand.MAIN_HAND) == false)
        {
            return false;
        }

        Minecraft client = Minecraft.getInstance();

        if (client == null || client.player == null || entity == null
                || entity.getId() != client.player.getId())
        {
            return false;
        }

        if (entity.getMainArm() != arm)
        {
            return false;
        }

        return current == net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY
                || current == net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
    }

    /**
     * 直接读配置的小工具（集中在这里，方便对按同类逻辑 {@code Config.java} 的字段名）。
     *
     * <p>引用 {@link XTweakConfigs.Features#PVP_BLOCKING} 时会触发
     * {@code Features} 的静态初始化 —— 那正是本工程其它 feature 类的做法，
     * Mixin 只在渲染 / tick 期调用本类，此时配置早已建好。</p>
     */
    private static final class PersonalConfigValue
    {
        private static boolean autoHold()
        {
            return ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.AUTO_HOLD.getBooleanValue();
        }

        private static boolean hideOffhandItem()
        {
            return ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.HIDE_OFFHAND_ITEM.getBooleanValue();
        }

        private static double range()
        {
            return ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.RANGE.getDoubleValue();
        }

        private static float offsetX()
        {
            return (float) ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.OFFSET_X.getDoubleValue();
        }

        private static float offsetY()
        {
            return (float) ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.OFFSET_Y.getDoubleValue();
        }

        private static float offsetZ()
        {
            return (float) ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.OFFSET_Z.getDoubleValue();
        }

        private static float animSpeed()
        {
            return (float) ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.ANIM_SPEED.getDoubleValue();
        }
    }
}
