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
        if (cir.getReturnValue() != null && cir.getReturnValue() == false
                && CrossbowNoCooldown.shouldTreatAsCharged(entity, remainingTicks))
        {
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}