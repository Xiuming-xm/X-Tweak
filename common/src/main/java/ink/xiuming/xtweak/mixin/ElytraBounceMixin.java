package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ElytraBounce;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 鞘翅弹跳 —— 在 {@code LivingEntity.travelFallFlying} 的 HEAD/RETURN 上记录速度并施加弹跳脉冲
 * （2026-10-17 新增）。
 *
 * <h2>1. 为什么选 travelFallFlying</h2>
 *
 * <p>javap 实测 1.21.11 的这个方法就是滑翔 tick 的唯一入口（{@code private void travelFallFlying(Vec3)}，
 * 调用链 {@code LivingEntity.aiStep → travel → travelFallFlying}）。它在方法体里依次做：</p>
 * <pre>
 *  onClimbable? → travelInAir + stopFallFlying + return
 *  setDeltaMovement(updateFallFlyingMovement(delta))
 *  move(MoverType.SELF, getDeltaMovement())          // ← 这里才更新 onGround
 *  if (!level.isClientSide) handleFallFlyingCollisions(旧速度, 新速度)
 * </pre>
 *
 * <p>因此 <b>RETURN</b> 是「本次移动已经落定、{@code onGround()} 可信」的最早时刻；
 * HEAD 用来记下「进入本 tick 前的水平速度」（RETURN 时 {@code move()} 可能已经把速度
 * 改小，直接读会低估触发速度）。两个注入点都不写 {@code target=}。</p>
 *
 * <h2>2. 本 mixin 只做速度脉冲</h2>
 *
 * <p>本实现不碰「改写共享标志 7」那条指令（它与原版/其它模组抢同一条 {@code setSharedFlag}
 * 调用，冲突面太大），改成「速度脉冲 + 重新走原版三步进入滑翔」。</p>
 *
 * <p><b>2026-10-17 ③、2026-10-18 修正判据</b>：曾经在这里用
 * {@link ElytraBounceEntityAccessor} 调 {@code setSharedFlag(7, true)}，那只改了客户端本地标志位 ——
 * 共享标志是服务端 → 客户端的同步数据，下一帧服务端的值就把它覆盖回去，所以
 * 「弹起后看起来弹了、但没有继续滑翔」。现在续滑翔由 {@link ElytraBounce#onClientTick()} 走
 * {@code tryToStartFallFlying()} + {@code ServerboundPlayerCommandPacket(START_FALL_FLYING)}，
 * 本 mixin <b>只负责施加速度脉冲</b>。{@code @Invoker} 访问器保留（无害，仍可用于调试），
 * 但这里不再写本地标志位。</p>
 *
 * <h2>3. 安全</h2>
 *
 * <p>回调内部有 {@code try/catch}（{@link ElytraBounce} 里的判定不会抛，但 {@code level()}
 * 在极端卸载状态下可能为空），并且只对 {@code LocalPlayer} 生效；开关关闭时
 * {@link ElytraBounce#onFallFlyingTravelReturn} 第一行就返回 false，本 mixin 不写任何东西。</p>
 */
@Mixin(LivingEntity.class)
public abstract class ElytraBounceMixin
{
    /** 进入本 tick 前的水平速度（HEAD 写入、RETURN 读取）。 */
    @Unique
    private double xtweak$preTravelSpeed;

    /*
     * 2026-10-17 ③：这里不再调用 setSharedFlag。
     *
     * 历史教训（别删，后面还会有人想「顺手把标志位置回去」）：
     * {@code setSharedFlag(int, boolean)} 声明在父类 {@code Entity} 上（javap 实测），
     * 而 @Shadow 只认「声明在靶类自己身上」的成员 —— 上一轮在 ElytraBounceMixin
     * （靶子 LivingEntity）里写 @Shadow 就是运行期
     * "was not located in the target class" 崩溃的原因。
     * 后来改用 {@link ElytraBounceEntityAccessor}（接口 mixin 打在 Entity 上）虽然不崩，
     * 但它改的只是客户端本地的共享标志，服务端不知道 ⇒ 下一帧被服务端覆盖
     * ⇒ 「弹起后没有继续滑翔」。正确做法是发包，见 ElytraGlideStart。
     * {@link ElytraBounceEntityAccessor} 仍然注册着（无害，调试时可用）。
     */

    @Inject(method = "travelFallFlying", at = @At("HEAD"))
    private void xtweak$captureTravelSpeed(Vec3 movement, CallbackInfo ci)
    {
        this.xtweak$preTravelSpeed = ((LivingEntity) (Object) this).getDeltaMovement().horizontalDistance();
    }

    @Inject(method = "travelFallFlying", at = @At("RETURN"))
    private void xtweak$applyElytraBounce(Vec3 movement, CallbackInfo ci)
    {
        Object self = this;

        if ((self instanceof LocalPlayer) == false)
        {
            return;
        }

        LocalPlayer player = (LocalPlayer) self;

        try
        {
            // 2026-10-17 ③：**不再**在这里 setSharedFlag(7, true)。
            // 本地标志位服务端不认，下一帧就被覆盖；续滑翔走
            // ElytraGlideStart（tryToStartFallFlying + START_FALL_FLYING 包），
            // 由 ElytraBounce.onClientTick() 在离地后重试。
            ElytraBounce.onFallFlyingTravelReturn(player, this.xtweak$preTravelSpeed);
        }
        catch (Throwable ignored)
        {
            // 弹跳是纯增益：任何异常都只放弃这一次脉冲，绝不打断原版移动
        }
    }
}
