package ink.xiuming.xtweak.mixin;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.textures.GpuTexture;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import ink.xiuming.xtweak.feature.SkipLoadingScreenManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.resources.Identifier;

@Mixin(LoadingOverlay.class)
public abstract class SkipLoadingOverlayMixin
{
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private long fadeOutStart;

    @ModifyExpressionValue(
            method = "render",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/gui/screens/LoadingOverlay;fadeIn:Z",
                    opcode = Opcodes.GETFIELD
            )
    )
    private boolean xtweak$skipFadeIn(boolean original)
    {
        return SkipLoadingScreenManager.shouldSkipResourcePackOverlay() ? false : original;
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void xtweak$silentBegin(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci)
    {
        if (SkipLoadingScreenManager.shouldSilenceLoadingBar())
        {
            SkipLoadingScreenManager.beginLoadingOverlayRender();
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void xtweak$silentEnd(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci)
    {
        SkipLoadingScreenManager.endLoadingOverlayRender();
    }

    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V",
                    ordinal = 0
            ),
            require = 0)
    private static void xtweak$silentOverlayFill0(GuiGraphics graphics, int x1, int y1, int x2, int y2,
            int color, Operation<Void> original)
    {
        xtweak$silentFill(graphics, x1, y1, x2, y2, color, original);
    }

    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V",
                    ordinal = 1
            ),
            require = 0)
    private static void xtweak$silentOverlayFill1(GuiGraphics graphics, int x1, int y1, int x2, int y2,
            int color, Operation<Void> original)
    {
        xtweak$silentFill(graphics, x1, y1, x2, y2, color, original);
    }

    @Unique
    private static void xtweak$silentFill(GuiGraphics graphics, int x1, int y1, int x2, int y2,
            int color, Operation<Void> original)
    {
        if (SkipLoadingScreenManager.shouldSilenceLoadingBar())
        {
            return;
        }

        original.call(graphics, x1, y1, x2, y2, color);
    }

    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit("
                            + "Lcom/mojang/blaze3d/pipeline/RenderPipeline;"
                            + "Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V",
                    ordinal = 0
            ),
            require = 0)
    private static void xtweak$silentBarBlit0(GuiGraphics graphics, RenderPipeline pipeline,
            Identifier texture, int x, int y, float u, float v, int width, int height,
            int i1, int i2, int i3, int i4, int i5, Operation<Void> original)
    {
        xtweak$silentBlit(graphics, pipeline, texture, x, y, u, v, width, height,
                i1, i2, i3, i4, i5, original);
    }

    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit("
                            + "Lcom/mojang/blaze3d/pipeline/RenderPipeline;"
                            + "Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V",
                    ordinal = 1
            ),
            require = 0)
    private static void xtweak$silentBarBlit1(GuiGraphics graphics, RenderPipeline pipeline,
            Identifier texture, int x, int y, float u, float v, int width, int height,
            int i1, int i2, int i3, int i4, int i5, Operation<Void> original)
    {
        xtweak$silentBlit(graphics, pipeline, texture, x, y, u, v, width, height,
                i1, i2, i3, i4, i5, original);
    }

    @Unique
    private static void xtweak$silentBlit(GuiGraphics graphics, RenderPipeline pipeline,
            Identifier texture, int x, int y, float u, float v, int width, int height,
            int i1, int i2, int i3, int i4, int i5, Operation<Void> original)
    {
        if (SkipLoadingScreenManager.shouldSilenceLoadingBar())
        {
            return;
        }

        original.call(graphics, pipeline, texture, x, y, u, v, width, height,
                i1, i2, i3, i4, i5);
    }

}
