package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * <b>「无冷却弩」子项：提前松手视为充满</b>（MC-306408）。
 *
 * <p>靶点：{@code CrossbowItem.releaseUsing(ItemStack, Level, LivingEntity, int)} 的 <b>RETURN</b>
 * （javap 实测 intermediary {@code method_7840}，参数 4 = <b>剩余使用 tick</b>）。
 * 原版返回 {@code getPowerForTime(remaining) >= 1.0f && isCharged(stack)}；
 * 子项打开且剩余 ≤ 2 tick 时，把 false 改成 true —— 等价于"差一点点松手也算完成"，
 * 正好对掉"稍微提前松手可绕过快速装填结算"的那个行为。</p>
 *
 * <p>只在 {@link CrossbowNoCooldown#shouldTreatAsCharged} 成立时生效（含 {@code Player} 守卫），
 * 不动掠夺者的弩逻辑。</p>
 */
@Mixin(CrossbowItem.class)
public abstract class CrossbowEarlyReleaseMixin
{
    @Inject(
            method = "releaseUsing(Lnet/minecraft/world/item/ItemStack;"
                    + "Lnet/minecraft/world/level/Level;"
                    + "Lnet/minecraft/world/entity/LivingEntity;I)Z",
            at = @At("RETURN"),
            cancellable = true,
            require = 0)
    private void xtweak$earlyRelease(ItemStack stack, Level level, LivingEntity entity, int remainingTicks,
            CallbackInfoReturnable<Boolean> cir)
    {
        ink.xiuming.xtweak.feature.CrossbowNoCooldown.trace("releaseUsing ret=" + cir.getReturnValue() + " timeLeft=" + remainingTicks);

        if (cir.getReturnValue() != null && cir.getReturnValue() == false
                && CrossbowNoCooldown.shouldTreatAsCharged(entity, remainingTicks))
        {
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}