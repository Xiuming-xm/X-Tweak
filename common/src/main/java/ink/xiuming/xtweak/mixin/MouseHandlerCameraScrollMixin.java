package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import ink.xiuming.xtweak.feature.CameraDistance;
import net.minecraft.client.MouseHandler;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerCameraScrollMixin
{
    @ModifyVariable(method = "onScroll", at = @At("HEAD"), argsOnly = true, index = 5)
    private double xtweak$cameraDistanceScroll(double yOffset)
    {
        if (CameraDistance.onScroll(yOffset))
        {
            return 0.0D;
        }

        return yOffset;
    }
}
