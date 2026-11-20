package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import ink.xiuming.xtweak.feature.PreciseHeartRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

@Mixin(GuiGraphics.class)
public abstract class PreciseHeartGraphicsMixin
{
    @Unique
    private boolean xtweak$clipping;

    @Shadow
    public abstract void enableScissor(int x0, int y0, int x1, int y1);

    @Shadow
    public abstract void disableScissor();

    @Inject(
            method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
            at = @At("HEAD"),
            cancellable = true)
    private void xtweak$preciseHeartsClip(RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, CallbackInfo ci)
    {
        if (PreciseHeartRenderer.isActive() == false)
        {
            return;
        }

        int clip = PreciseHeartRenderer.clipWidthFor(sprite, x, y);

        if (clip < 0)
        {
            return;
        }

        if (clip == 0)
        {
            ci.cancel();
            return;
        }

        this.enableScissor(x, y, x + clip, y + height);
        this.xtweak$clipping = true;
    }

    @Inject(
            method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
            at = @At("RETURN"))
    private void xtweak$preciseHeartsEndClip(RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, CallbackInfo ci)
    {
        if (this.xtweak$clipping)
        {
            this.xtweak$clipping = false;
            this.disableScissor();
        }
    }
}
