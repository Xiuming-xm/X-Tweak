package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import ink.xiuming.xtweak.feature.noclip.CreativeNoBlockCollision;
import net.minecraft.client.renderer.LevelRenderer;

@Mixin(LevelRenderer.class)
public abstract class CreativeNoBlockCollisionRenderMixin
{
    @ModifyArg(method = "renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;"
            + "Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;"
            + "Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;"
            + "Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V",
            at = @At(value = "INVOKE",
                    target = "method_74752(Lnet/minecraft/class_4184;Lnet/minecraft/class_4604;Z)V",
                    remap = false),
            index = 2)
    private boolean xtweak$creativeNoBlockSpectatorCamera(boolean spectator)
    {
        return spectator || CreativeNoBlockCollision.shouldUseSpectatorCamera();
    }
}
