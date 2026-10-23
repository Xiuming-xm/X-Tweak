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
 * <b>「无冷却弩」的瞬间装填</b>：{@code CrossbowItem.getUseDuration(ItemStack, LivingEntity)} 的 RETURN。
 *
 * <p>弩的"装填"就是 {@code use} 的持续时间：原版约 1250 tick（受快速装填附魔缩短）。
 * 把返回值压成 <b>2 tick</b> ⇒ 按下右键后 2 tick 装填完成，
 * 配合「免冷却」（{@code ItemCooldowns.addCooldown} 被取消）即可<b>连续发射</b>。</p>
 *
 * <p>作用点为什么是这里而不是充能进度：原版 {@code getPowerForTime} 只影响「射出去的力度」，
 * 而"要举多久"完全由 {@code getUseDuration} 决定；压返回值是唯一不会与声音/动画错位的做法。</p>
 *
 * <p>只在 {@link CrossbowNoCooldown#shouldInstantReload} 成立时生效（开关 + 子项 + 持弩），
 * 关掉时逐字节回原版。</p>
 */
@Mixin(CrossbowItem.class)
public abstract class CrossbowInstantReloadMixin
{
    @Inject(
            method = "getUseDuration(Lnet/minecraft/world/item/ItemStack;"
                    + "Lnet/minecraft/world/entity/LivingEntity;)I",
            at = @At("RETURN"),
            cancellable = true,
            require = 0)
    private void xtweak$instantReload(ItemStack stack, LivingEntity entity, CallbackInfoReturnable<Integer> cir)
    {
        CrossbowNoCooldown.diag("getUseDuration", stack);
        CrossbowNoCooldown.trace("getUseDuration dur=" + cir.getReturnValue());
        if (CrossbowNoCooldown.shouldInstantReload(stack))
        {
            cir.setReturnValue(Integer.valueOf(2));
        }
    }
}