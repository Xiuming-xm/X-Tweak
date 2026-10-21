package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.feature.AutoFlipControls;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 自动翻转操作 —— 替换滑翔计算里那一次 {@code getLookAngle()} 的返回值。
 *
 * <h2>1. 注入点（javap 实证，1.21.11 官方映射）</h2>
 *
 * <p>滑翔的移动计算不在 {@code travelFallFlying} 里，而在它调用的私有方法：</p>
 *
 * <pre>
 * private void LivingEntity.travelFallFlying(Vec3);
 *   ...
 *  27: aload_0 / 28: aload_0 / 29: aload_2
 *  30: invokevirtual updateFallFlyingMovement:(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;
 *  33: invokevirtual setDeltaMovement:(Lnet/minecraft/world/phys/Vec3;)V
 *
 * private net.minecraft.world.phys.Vec3 LivingEntity.updateFallFlyingMovement(net.minecraft.world.phys.Vec3);
 *  0: aload_0
 *  1: invokevirtual #3625  // Method getLookAngle:()Lnet/minecraft/world/phys/Vec3;   ← 唯一一次
 *  4: astore_2
 * </pre>
 *
 * <p><b>owner 必须是 {@code LivingEntity}，不能写 {@code Entity}</b>：
 * {@code javap -v} 的常量池里 {@code #3625 = Methodref #2.#3624}，
 * 而 {@code #2 = Class #1 // net/minecraft/world/entity/LivingEntity}。
 * 也就是说字节码里的调用 owner 是<b>接收者静态类型 LivingEntity</b>
 * （{@code getLookAngle} 本身声明在 {@code Entity} 上，但常量池记的是 {@code LivingEntity}）。
 * 上一轮「{@code @At(target=)} owner 猜错」的事故就是这种地方 —— 写成 {@code Entity}
 * 会 {@code Scanned 0 target(s)} 直接启动崩溃。</p>
 *
 * <p>同一方法里 {@code getLookAngle()} 只出现一次（偏移 1），
 * {@code injectors.defaultRequire = 1} 恰好命中一条，不需要 {@code ordinal}。</p>
 *
 * <h2>2. 为什么 {@code @Redirect} 是安全的</h2>
 *
 * <ul>
 *   <li>这是<b>纯 getter</b>，无副作用；返回同一个 {@link Vec3} 就是原版行为；</li>
 *   <li>handler 非 static，第一个参数就是<b>被调用方法的接收者</b>（{@code LivingEntity}），
 *       与工程里已有的 {@code PlayerAttackSprintMixin} 写法一致；</li>
 *   <li>目标方法 {@code updateFallFlyingMovement} 在 {@code LivingEntity} 里唯一，
 *       不写 {@code target=} 以外的任何选择器，也不碰 {@code @At} 的 pattern。</li>
 * </ul>
 *
 * <p>关闭开关 / 不是本地玩家 / 没在滑翔 / 没颠倒时，{@link AutoFlipControls#compensateLookAngle}
 * 原样返回同一个实例 —— 与原版等价。</p>
 */
@Mixin(LivingEntity.class)
public abstract class ElytraFlipMixin
{
    /**
     * 把 {@code updateFallFlyingMovement} 里那次 {@code getLookAngle()} 换成补偿后的视线。
     *
     * <p>handler 里调用的 {@code instance.getLookAngle()} 是<b>我们自己的</b>调用点，
     * 不在目标方法体内，因此不会被这次 {@code @Redirect} 再套一次（不会递归）。</p>
     */
    @Redirect(
            method = "updateFallFlyingMovement",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;getLookAngle()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 xtweak$compensateFallFlyingLook(LivingEntity instance)
    {
        return AutoFlipControls.compensateLookAngle(instance, instance.getLookAngle());
    }
}
