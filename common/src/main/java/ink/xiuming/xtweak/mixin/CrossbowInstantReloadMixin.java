package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;

@Mixin(CrossbowItem.class)
public abstract class CrossbowInstantReloadMixin
{
    @Inject(method = "method_7775", at = @At("RETURN"), cancellable = true, remap = false)
    private static void xtweak$instantReload(ItemStack stack, LivingEntity entity,
            CallbackInfoReturnable<Integer> cir)
    {
        if (CrossbowNoCooldown.shouldInstantReload(stack))
        {
            cir.setReturnValue(Integer.valueOf(1));
        }
    }
}