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

@Mixin(LivingEntity.class)
public abstract class ElytraBounceMixin
{
    @Unique
    private double xtweak$preTravelSpeed;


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
            ElytraBounce.onFallFlyingTravelReturn(player, this.xtweak$preTravelSpeed);
        }
        catch (Throwable ignored)
        {
        }
    }
}
