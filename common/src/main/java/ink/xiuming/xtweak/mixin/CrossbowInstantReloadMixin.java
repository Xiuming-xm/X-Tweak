package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;

/**
 * <b>「无冷却弩」的瞬间装填</b>：把 {@code CrossbowItem.getChargeDuration(ItemStack, LivingEntity)}
 * 的返回值压到 <b>1 tick</b>。
 *
 * <h2>为什么不是 getUseDuration（上一版的错误）</h2>
 *
 * <p>javap 实测 1.21.11 的装填判定在 <b>{@code onUseTick}</b> 里：</p>
 *
 * <pre>
 * f = (stack.getUseDuration(entity) - remainingTicks) / CrossbowItem.getChargeDuration(stack, entity);
 * if (f >= 1.0f &amp;&amp; !isCharged(stack) &amp;&amp; tryLoadProjectiles(entity, stack)) { 写入"已装填"组件 }
 * </pre>
 *
 * <p>也就是说真正决定"装填多久"的是 <b>{@code getChargeDuration}</b>；而
 * {@code getUseDuration} 只是"最长能按住多久"（弩是 72000）。压缩 {@code getUseDuration}
 * 反而会让 {@code (duration - remaining)} 变小 ⇒ 永远到不了 1.0
 * （实机证据：{@code getUseDuration dur=72000} 被改成 2 后，{@code releaseUsing ret=false}、
 * {@code timeLeft=2} 且 {@code power=0.0}）。</p>
 *
 * <p>压 {@code getChargeDuration} 到 1 之后：{@code f} 在第一个 tick 就 ≥ 1 ⇒ 立刻写入已装填组件。</p>
 */
@Mixin(CrossbowItem.class)
public abstract class CrossbowInstantReloadMixin
{
    @Inject(method = "method_7775", at = @At("RETURN"), cancellable = true, remap = false)
    private static void xtweak$instantReload(ItemStack stack, LivingEntity entity,
            CallbackInfoReturnable<Integer> cir)
    {
        if (CrossbowNoCooldown.shouldInstantReload(stack))
        {
            CrossbowNoCooldown.trace("getChargeDuration orig=" + cir.getReturnValue() + " -> 1");

            cir.setReturnValue(Integer.valueOf(1));
        }
    }
}