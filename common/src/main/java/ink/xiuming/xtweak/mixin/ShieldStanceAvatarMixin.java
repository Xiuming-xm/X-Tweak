package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ShieldStance;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;

/**
 * 右键格挡（二）：第三人称那条手臂摆成 {@code ArmPose.BLOCK}。
 *
 * <p>配对的是 {@link ShieldStanceItemInHandMixin}（第一人称）。逻辑与
 * 「为什么只是表现、不会减伤」的完整论证都在 {@link ShieldStance} 的类注释里。</p>
 *
 * <h2>目标类身份（javap -p，1.21.11 官方映射 jar）</h2>
 *
 * <pre>
 * public class net.minecraft.client.renderer.entity.player.AvatarRenderer
 *         &lt;AvatarlikeEntity extends net.minecraft.world.entity.Avatar
 *                           &amp; net.minecraft.client.entity.ClientAvatarEntity&gt;
 *       extends net.minecraft.client.renderer.entity.LivingEntityRenderer&lt;...&gt; {   // ← class，不是 interface
 *   public void extractRenderState(AvatarlikeEntity, AvatarRenderState, float);
 *   private static HumanoidModel$ArmPose getArmPose(Avatar, HumanoidArm);
 *   private static HumanoidModel$ArmPose getArmPose(Avatar, ItemStack, InteractionHand);
 * }
 * public class net.minecraft.client.renderer.entity.state.AvatarRenderState
 *       extends net.minecraft.client.renderer.entity.state.HumanoidRenderState {
 *   public net.minecraft.world.entity.player.PlayerSkin skin;
 *   ...
 * }
 * // rightArmPose / leftArmPose 继承自 ArmedEntityRenderState：
 * public class net.minecraft.client.renderer.entity.state.ArmedEntityRenderState ... {
 *   public net.minecraft.world.entity.HumanoidArm mainArm;
 *   public net.minecraft.client.model.HumanoidModel$ArmPose rightArmPose;
 *   public net.minecraft.client.model.HumanoidModel$ArmPose leftArmPose;
 * }
 * </pre>
 *
 * <p>证据文件，
 * {@code ShieldStance-AvatarRenderer-members.txt}、{@code ShieldStance-AvatarRenderState-members.txt}、
 * {@code ShieldStance-ArmedEntityRenderState-members.txt}。</p>
 *
 * <h2>泛型擦除与签名</h2>
 *
 * <p>{@code AvatarRenderer} 的 {@code AvatarlikeEntity} 上界是
 * {@code Avatar &amp; ClientAvatarEntity}，所以字节码里
 * {@code extractRenderState} 的参数类型是<b>擦除后的 {@code Avatar}</b>
 * （javap {@code -c} 里紧跟其后调用的 {@code getArmPose:(Lnet/minecraft/world/entity/Avatar;...)}
 * 与 {@code Avatar.getArrowCount()} 都证实了这一点），
 * 描述符为 {@code (Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V}。
 * 本 mixin 的 {@code method} 就写这一个 —— 它同时也把父类的
 * {@code extractRenderState(LivingEntity, LivingEntityRenderState, F)V}
 * （javap 里真实存在，是另一条桥接）与 {@code (Entity, EntityRenderState, F)V} 区分开了。</p>
 *
 * <p>1.21.11 里 {@code Player} 是 {@code Avatar} 的子类
 * （javap：{@code public abstract class Player extends Avatar implements ContainerUser}），
 * 所以能直接 {@code instanceof LocalPlayer}/{@code getId()} 比对。</p>
 *
 * <h2>注入点：{@code @At("TAIL")}</h2>
 *
 * <p>用 {@code @At("TAIL")} 是<b>必须</b>的：
 * 原版 {@code extractRenderState} 自己会在偏移 18-36 写
 * {@code state.leftArmPose = getArmPose(entity, LEFT)}
 * 与 {@code state.rightArmPose = getArmPose(entity, RIGHT)}
 * （javap 偏移 25 / 36 两条 {@code putfield}），HEAD 注入会被它们覆盖掉。</p>
 *
 * <p>本 mixin <b>没有</b>任何 {@code target = "Lnet/minecraft/...;..."} 字符串
 * （本工程实测那会被 Loom 重映射成 {@code LLnet/minecraft/...} 导致启动崩），
 * 只有 HEAD / TAIL 这类不带靶子的 {@code @At}。</p>
 */
@Mixin(AvatarRenderer.class)
public abstract class ShieldStanceAvatarMixin
{
    /**
     * 第三人称摆姿势 —— 挂在 {@code extractRenderState} 的 TAIL。
     *
     * <p>做法是把主手那一侧的 {@code ArmPose} 钉成 {@code BLOCK}；本实现多了一层
     * {@link ShieldStance#shouldOverrideAvatarArmPose} 保护，只在原版算出来的姿势是
     * {@code EMPTY} / {@code ITEM} 时才覆盖，以免把拉弓 / 蓄弩 / 望远镜这些
     * 「已经是对的」的姿势顶掉（主手是剑时本来就不会是那几种，属于防御性写法）。</p>
     *
     * <p><b>纯客户端</b>：{@code AvatarRenderState} 是每帧提取出来的渲染状态对象，
     * 只被渲染线程读；写它不发包、不改实体、不影响服务端的任何判定。</p>
     */
    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"))
    private void xtweak$shieldStanceAvatarPose(Avatar entity, AvatarRenderState state, float tickDelta,
            CallbackInfo ci)
    {
        HumanoidArm arm = entity.getMainArm();

        if (arm == HumanoidArm.RIGHT)
        {
            if (ShieldStance.shouldOverrideAvatarArmPose(entity, arm, state.rightArmPose))
            {
                state.rightArmPose = HumanoidModel.ArmPose.BLOCK;
            }
        }
        else
        {
            if (ShieldStance.shouldOverrideAvatarArmPose(entity, arm, state.leftArmPose))
            {
                state.leftArmPose = HumanoidModel.ArmPose.BLOCK;
            }
        }
    }
}
