package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;

import ink.xiuming.xtweak.feature.fix.RenderCrashGuard;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;

@Mixin(MultiBufferSource.BufferSource.class)
public abstract class MultiBufferSourceMixin
{
    @Unique
    private RenderType xtweak$flushType;

    @Inject(
            method = "endBatch(Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/mojang/blaze3d/vertex/BufferBuilder;)V",
            at = @At("HEAD"))
    private void xtweak$captureFlushType(RenderType type, BufferBuilder builder, CallbackInfo ci)
    {
        this.xtweak$flushType = type;
    }

    @Redirect(
            method = "endBatch(Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/mojang/blaze3d/vertex/BufferBuilder;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;build()Lcom/mojang/blaze3d/vertex/MeshData;"))
    private MeshData xtweak$guardBuild(BufferBuilder builder)
    {
        try
        {
            return builder.build();
        }
        catch (RuntimeException | Error throwable)
        {
            if (!RenderCrashGuard.onFlushFailure(this.xtweak$flushType, throwable))
            {
                throw throwable;
            }

            return null;
        }
    }
}
