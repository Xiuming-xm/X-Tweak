package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;

@Mixin(AbstractBoat.class)
public abstract class BoatFreeViewMixin
{
    @Redirect(
            require = 0,
            method = "clampRotation",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(FFF)F")
    )
    private float xtweak$freeBoatView(float value, float min, float max, Entity passenger)
    {
        float clamped = Mth.clamp(value, min, max);

        if (XTweakConfigs.Features.BOAT_VIEW_360.getBooleanValue() && passenger instanceof Player)
        {
            if (clamped != value)
            {
                passenger.setYBodyRot(passenger.getViewYRot(1.0F) - clamped);
            }

            return value;
        }

        return clamped;
    }
}
