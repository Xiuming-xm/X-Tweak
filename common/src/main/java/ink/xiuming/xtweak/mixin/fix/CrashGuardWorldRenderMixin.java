package ink.xiuming.xtweak.mixin.fix;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;

import ink.xiuming.xtweak.feature.fix.CrashGuard;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;

@Mixin(LevelRenderer.class)
public abstract class CrashGuardWorldRenderMixin
{
    @WrapMethod(method = "renderLevel"
            + "(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;"
            + "Lnet/minecraft/client/DeltaTracker;"
            + "ZLnet/minecraft/client/Camera;"
            + "Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;"
            + "Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"
            + "Lorg/joml/Vector4f;"
            + "Z)V")
    private void xtweak$guardWorldRender(GraphicsResourceAllocator resourceAllocator,
            DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera,
            Matrix4f frustumMatrix, Matrix4f projectionMatrix, Matrix4f positionMatrix,
            GpuBufferSlice fogBuffer, Vector4f fogColor, boolean shouldRenderSky,
            Operation<Void> original)
    {
        try
        {
            original.call(resourceAllocator, deltaTracker, renderBlockOutline, camera,
                    frustumMatrix, projectionMatrix, positionMatrix, fogBuffer, fogColor, shouldRenderSky);
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("世界渲染", "renderLevel", error))
            {
                return;
            }

            throw error;
        }
    }
}