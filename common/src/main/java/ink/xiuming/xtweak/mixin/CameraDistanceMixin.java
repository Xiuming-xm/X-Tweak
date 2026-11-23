package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.feature.CameraDistance;
import net.minecraft.client.Camera;

@Mixin(Camera.class)
public abstract class CameraDistanceMixin
{
    




    @Redirect(method = "setup", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"), require = 0)
    private float xtweak$fixedCameraDistance(Camera camera, float desiredDistance)
    {
        if (ink.xiuming.xtweak.config.XTweakConfigs.Features.CAMERA_DISTANCE.getBooleanValue() == false
                || CameraDistance.isThirdPerson() == false)
        {
            return ((CameraAccessor) camera).xtweak$getMaxZoom(desiredDistance);
        }

        final double fixed = CameraDistance.currentDistance();
        final float distance = fixed >= 0.0D ? (float) fixed : desiredDistance;

        if (ink.xiuming.xtweak.config.PersonalConfig.CameraDistance.THROUGH_BLOCKS.getBooleanValue())
        {
            return distance;
        }

        return ((CameraAccessor) camera).xtweak$getMaxZoom(distance);
    }
}
