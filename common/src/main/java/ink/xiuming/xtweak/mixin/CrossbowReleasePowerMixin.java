package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.world.item.CrossbowItem;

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
            return 1.0F;
        }

        return original;
    }
}