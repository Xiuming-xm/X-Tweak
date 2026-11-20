package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.Camera;

@Mixin(Camera.class)
public interface CameraAccessor
{
    @Invoker("getMaxZoom")
    float xtweak$getMaxZoom(float desiredDistance);
}
