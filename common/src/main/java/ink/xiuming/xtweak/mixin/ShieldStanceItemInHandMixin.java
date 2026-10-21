package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.ShieldStance;
import ink.xiuming.xtweak.feature.ShieldStanceHeightAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 右键格挡（一）：第一人称把「拿剑的手」摆成格挡姿势。
 *
 * <p>配对的是 {@link ShieldStanceAvatarMixin}：那一半负责第三人称那条手臂的
 * {@code ArmPose.BLOCK}，这一半负责第一人称整只手的重画。逻辑与证据都在
 * {@link ShieldStance} 的类注释里，这里只留「注入点为什么这么选」。</p>
 *
 * <h2>目标类身份（javap -p，1.21.11 官方映射 jar）</h2>
 *
 * <pre>
 * public class net.minecraft.client.renderer.ItemInHandRenderer {   // ← class，不是 interface
 *   private net.minecraft.world.item.ItemStack mainHandItem;
 *   private float mainHandHeight;
 *   private float oMainHandHeight;
 *   private void applyItemArmTransform(com.mojang.blaze3d.vertex.PoseStack,
 *                                      net.minecraft.world.entity.HumanoidArm, float);
 *   public void renderItem(net.minecraft.world.entity.LivingEntity, net.minecraft.world.item.ItemStack,
 *                          net.minecraft.world.item.ItemDisplayContext, com.mojang.blaze3d.vertex.PoseStack,
 *                          net.minecraft.client.renderer.SubmitNodeCollector, int);
 *   private void renderArmWithItem(net.minecraft.client.player.AbstractClientPlayer, float, float,
 *                                  net.minecraft.world.InteractionHand, float,
 *                                  net.minecraft.world.item.ItemStack, float,
 *                                  com.mojang.blaze3d.vertex.PoseStack,
 *                                  net.minecraft.client.renderer.SubmitNodeCollector, int);
 *   public void tick();
 * }
 * </pre>
 *
 * <p>证据文件：
 * （{@code javap -p -c} 全文 2204 行），成员表在
 * {@code ShieldStance-ItemInHandRenderer-members.txt}。</p>
 *
 * <h2>注入点：为什么只有 {@code @At("HEAD")} / {@code @At("TAIL")}</h2>
 *
 * <p>本工程不写任何 {@code @At(target = "Lnet/minecraft/...")} 字符串
 * （Loom 会二次加前缀成 {@code LLnet/minecraft/...}，启动即崩），
 * 所以全部用方法边界的 HEAD / TAIL。</p>
 *
 * <h2>⚠️ 本 mixin 的 {@code require} 语义</h2>
 *
 * <p>{@code xtweak-common.mixins.json} 里 {@code injectors.defaultRequire = 1}：
 * 上面两个 {@code @Inject} 的方法名与描述符必须与 javap 等价，否则<b>启动即崩</b>。
 * 本次已用 {@code javap -p -c} 核对，方法名 / 描述符 / 参数顺序全部沿用字节码
 * （{@code (Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V}）。</p>
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ShieldStanceItemInHandMixin
{
    /** 原版 {@code tick()} 用来判断「可见物品该不该换」与做上举插值的高度（javap 偏移 2152-2224）。 */
    @Shadow
    private float mainHandHeight;

    /** 上一 tick 的高度（javap 偏移 2113 {@code putfield #601}）。 */
    @Shadow
    private float oMainHandHeight;

    /** 当前真的画在手上的那一件（javap 偏移 2131 {@code getfield #193}）。 */
    @Shadow
    private ItemStack mainHandItem;

    /** 原版的私有定位方法，本实现复用它做「手臂在哪儿」这一步（javap 偏移 1055）。 */
    @Shadow
    private void applyItemArmTransform(PoseStack poseStack, HumanoidArm humanoidArm, float equippedProgress) {}

    /** 原版渲染主手 / 副手物品的私有方法（javap 签名 `(Lchl;Ldlt;Ldlr;Lfzm;Lhpo;I)V`）。 */
    @Shadow
    private void renderItem(LivingEntity livingEntity, ItemStack itemStack,
            ItemDisplayContext itemDisplayContext, PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector, int light) {}

    /**
     * 「本次 {@code renderArmWithItem} 调用已经被我们接管（原版渲染已 cancel）」的标记。
     *
     * <p>真正保证 {@code pushPose} / {@code popPose} 配对的是 {@code try ... finally}
     * （见 {@link #xtweak$shieldStanceRenderArm}）；这个字段只是让状态显式化，
     * 并给 {@code @At("TAIL")} 留一个可以复位的地方 —— {@code ci.cancel()} 那条路径
     * 不会走原方法的 {@code RETURN}，所以不会出现「上一帧的标记留到下一帧」。</p>
     */
    @Unique
    private boolean xtweak$shieldStanceTookOver;

    /**
     * 第一人称主 / 副手渲染的替换点 —— 挂在 {@code renderArmWithItem} 的 HEAD。
     *
     * <p>三种结果：</p>
     * <ol>
     *   <li>本功能关闭、不是剑、没按右键、附近没人 → 直接 {@code return}，
     *       <b>原版路径逐字节不变</b>（这是「关掉就等于没装」的保证）；</li>
     *   
     *   
     * </ol>
     *
     * <p>{@code isScoping()} 那一层守卫也沿用的做法：原版
     * {@code renderArmWithItem} 的第一件事就是 {@code if (player.isScoping()) return;}
     * （javap 偏移 0-7），所以戴着雕刻南瓜时我们也要放行，否则会多画一只手。</p>
     */
    @Inject(
            method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At("HEAD"),
            cancellable = true)
    private void xtweak$shieldStanceRenderArm(AbstractClientPlayer player, float tickDelta, float pitch,
            InteractionHand hand, float swingProgress, ItemStack itemStack, float equippedProgress,
            PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int light, CallbackInfo ci)
    {
        if (ShieldStance.isBlockArmActive(hand) == false || player.isScoping())
        {
            return;
        }

        if (hand == InteractionHand.OFF_HAND)
        {
            // 副手盾牌：直接不画（画面只剩举在身前的剑）
            if (ShieldStance.shouldHideOffhandItem(hand))
            {
                ci.cancel();
            }

            return;
        }

        ci.cancel();
        this.xtweak$shieldStanceTookOver = true;

        HumanoidArm arm = player.getMainArm();
        int side = ShieldStance.armSide(arm);

        poseStack.pushPose();

        try
        {
            ShieldStance.applyBlockArmStance(poseStack, arm, swingProgress, side, this::applyItemArmTransform);

            this.renderItem(player, player.getMainHandItem(),
                    arm == HumanoidArm.RIGHT
                            ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                            : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                    poseStack, submitNodeCollector, light);
        }
        finally
        {
            poseStack.popPose();
        }
    }

    /**
     * 与 {@link #xtweak$shieldStanceRenderArm} 严格配对的收尾。
     *
     * <p>Mixin 的 TAIL 注元是在原方法最后一条 {@code RETURN} 之前、也就是
     * {@code popPose()}（javap 偏移 1518）之后；但 HEAD 里 {@code ci.cancel()} 的那条路径
     * <b>不会</b>经过这里（取消是直接 return 出方法体，不算原方法的 RETURN），
     * 所以这里只用来复位自己的标记，不会重复 pop。</p>
     */
    @Inject(
            method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At("TAIL"))
    private void xtweak$shieldStanceResetAfter(AbstractClientPlayer player, float tickDelta, float pitch,
            InteractionHand hand, float swingProgress, ItemStack itemStack, float equippedProgress,
            PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int light, CallbackInfo ci)
    {
        this.xtweak$shieldStanceTookOver = false;
    }

    /**
     * 把「主手举起高度」钉在 1.0 —— 挂在 {@code tick()} 的 TAIL。
     *
     * <p>为什么需要钉：javap 实测 {@code tick()} 末尾（偏移 2217-2224）是
     * {@code if (mainHandHeight < 0.1F) mainHandItem = player.getMainHandItem();}
     * —— 高度降到 0.1 以下才会把「可见物品」换成手上的那件（那是原版切物品的
     * 收起 / 掏出插值）。高度被钉死后这一步不再触发，所以这里手动同步一次
     * {@code mainHandItem}；逻辑在
     * {@link ShieldStance#pinMainHandHeight})。</p>
     *
     * <h2>⚠️ 这里为什么<b>不能</b>写匿名内部类</h2>
     *
     * <p>本方法原先写成 {@code new ShieldStance.HeightAccess() { ... }}。javac 会把匿名内部类
     * 编成一个<b>独立的</b> class 文件
     * {@code ink/xiuming/xtweak/mixin/ShieldStanceItemInHandMixin$1.class}，
     * 而 {@code xtweak-common.mixins.json} 把 {@code ink.xiuming.xtweak.mixin.*} 整个声明成了
     * mixin 包 —— 那个 {@code $1} 就是「落在 mixin 包里的非 mixin 类」，Mixin 对它抛
     * {@code IllegalClassLoadError: ... cannot be referenced directly}
     * → 类加载失败 → {@code BootstrapMethodError} → <b>资源重载失败</b> → 客户端崩
     * （本工程 2026-10-16 已因 {@code ItemEntityPhysicsRenderState} 的同一问题实际崩过一次）。</p>
     *
     * <p>所以桥接类改用 {@code feature} 包下的具名类 {@link ShieldStanceHeightAccess}：
     * 它不碰渲染器，只当一块暂存板，mixin 在调用前后把三个 {@code @Shadow} 字段拷进 / 拷出。
     * 这样本 mixin 里既没有匿名 / 内部类，也没有 {@code invokedynamic}（lambda / 方法引用），
     * 只有 {@code new} 具名类 + 普通虚方法调用 + 直接读写自己的 {@code @Shadow} 字段。</p>
     *
     * <p><b>纯表现</b>：这两个字段只被 {@code tick()} 与 {@code itemUsed()} 读写
     * （javap 全文 21 处引用全在这两个方法里），不参与任何伤害 / 命中 / 网络同步。</p>
     */
    @Inject(method = "tick", at = @At("TAIL"))
    private void xtweak$shieldStancePinHeight(CallbackInfo ci)
    {
        ShieldStanceHeightAccess height = new ShieldStanceHeightAccess(this.mainHandHeight, this.mainHandItem);

        ShieldStance.pinMainHandHeight((ItemInHandRenderer) (Object) this, height);

        // 与原来的匿名类逐条等价：pinMainHandHeight 只有真的动手时才会写这两处，
        // 提前 return 时 isHeightWritten() / isVisibleItemWritten() 都是 false，一个字段都不碰。
        if (height.isHeightWritten())
        {
            this.mainHandHeight = height.height();
            this.oMainHandHeight = height.height();
        }

        if (height.isVisibleItemWritten())
        {
            this.mainHandItem = height.newVisibleItem();
        }
    }
}
