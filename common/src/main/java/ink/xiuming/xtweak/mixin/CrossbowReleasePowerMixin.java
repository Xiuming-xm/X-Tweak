package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.world.item.CrossbowItem;

/**
 * <b>无冷却弩 · 瞬间充满</b>：把 {@code CrossbowItem.releaseUsing} 里
 * {@code getPowerForTime(...)} 的返回值直接压成 1.0。
 *
 * <h2>为什么不是"压 duration"</h2>
 *
 * <p>原版逻辑：{@code i = getUseDuration() - timeLeft; power = getPowerForTime(i, ...)}；
 * 只有 {@code power >= 1.0 && isCharged(stack)} 才算装填完成。
 * 所以<b>把 duration 调小反而让 i 变小</b>，松手时更不充满（实机验证：只剩首次装填仍需等满）。
 * 正确做法是把这一步的结果直接置 1.0 —— 等价于"任何时候松手都视为已充满"。</p>
 *
 * <p>{@code getPowerForTime} 在该方法里可能被调用多次，{@code @ModifyExpressionValue}
 * 会全部替换（这正是我们要的）。开关关闭时原样返回。</p>
 */
@Mixin(CrossbowItem.class)
public abstract class CrossbowReleasePowerMixin
{
    @ModifyExpressionValue(
            method = "releaseUsing(Lnet/minecraft/world/item/ItemStack;"
                    + "Lnet/minecraft/world/level/Level;"
                    + "Lnet/minecraft/world/entity/LivingEntity;I)Z",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/CrossbowItem;getPowerForTime("
                            + "ILnet/minecraft/world/item/ItemStack;"
                            + "Lnet/minecraft/world/entity/LivingEntity;)F"),
            require = 0)
    private float xtweak$forceCharge(float original)
    {
        if (CrossbowNoCooldown.shouldForceCharge())
        {
            CrossbowNoCooldown.diag("getPowerForTime", null);
            CrossbowNoCooldown.trace("getPowerForTime forced (orig=" + original + ")");

            return 1.0F;
        }

        return original;
    }
}