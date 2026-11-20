package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.SpecialMovement;
import ink.xiuming.xtweak.feature.WallSlide;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 在本地玩家的 travel 前后接 Quake / Celeste 移动逻辑（空中加速、连跳速度保留、硬上限）。
 */
@Mixin(LivingEntity.class)
public abstract class SpecialMovementMixin
{
    @ModifyVariable(method = "travel", at = @At("HEAD"), argsOnly = true)
    private Vec3 xtweak$wallSlideTravelInput(Vec3 travelVector)
    {
        if ((Object) this instanceof LocalPlayer player)
        {
            return WallSlide.projectTravelInput(player, travelVector);
        }

        return travelVector;
    }

    @Inject(method = "travel", at = @At("HEAD"))
    private void xtweak$specialMovementBeforeTravel(Vec3 travelVector, CallbackInfo ci)
    {
        if ((Object) this instanceof LocalPlayer player)
        {
            try
            {
                SpecialMovement.preTravel(player);
            }
            catch (RuntimeException ignored)
            {
            }
        }
    }

    @Inject(method = "travel", at = @At("RETURN"))
    private void xtweak$specialMovementAfterTravel(Vec3 travelVector, CallbackInfo ci)
    {
        if ((Object) this instanceof LocalPlayer player)
        {
            try
            {
                SpecialMovement.postTravel(player);
                WallSlide.postTravel(player);
            }
            catch (RuntimeException ignored)
            {
            }
        }
    }
}
