package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.feature.CameraDistance;
import net.minecraft.client.Camera;

@Mixin(Camera.class)
public abstract class CameraDistanceMixin
{
    /**
     * 原版通过 getMaxZoom() 做方块碰撞收缩，把相机拉近到方块前。
     * 这里返回设定距离，让第三人称相机无视方块碰撞、保持固定距离；
     * 关闭「穿透方块相机」时仍调用原版碰撞逻辑，但以配置距离为期望距离。
     */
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
