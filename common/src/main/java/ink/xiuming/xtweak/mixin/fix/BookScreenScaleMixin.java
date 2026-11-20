package ink.xiuming.xtweak.mixin.fix;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import ink.xiuming.xtweak.feature.fix.BookCenter;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookSignScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ BookViewScreen.class, BookEditScreen.class, BookSignScreen.class })
public abstract class BookScreenScaleMixin
{
    @Inject(method = "render", at = @At("HEAD"))
    private void xtweak$pushBookPose(GuiGraphics graphics, int mouseX, int mouseY,
                                     float partialTick, CallbackInfo ci)
    {
        BookCenter.pushPose(graphics);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void xtweak$popBookPose(GuiGraphics graphics, int mouseX, int mouseY,
                                    float partialTick, CallbackInfo ci)
    {
        BookCenter.popPose(graphics);
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, index = 2)
    private int xtweak$unscaleMouseX(int mouseX)
    {
        return BookCenter.unscaleX(mouseX);
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, index = 3)
    private int xtweak$unscaleMouseY(int mouseY)
    {
        return BookCenter.unscaleY(mouseY);
    }

    @Redirect(method = "renderBackground",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit"
                            + "(Lcom/mojang/blaze3d/pipeline/RenderPipeline;"
                            + "Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
    private void xtweak$blitScaledBook(GuiGraphics graphics, RenderPipeline pipeline, Identifier texture,
                                       int x, int y, float u, float v, int width, int height,
                                       int textureWidth, int textureHeight)
    {
        BookCenter.pushPose(graphics);
        graphics.blit(pipeline, texture, x, y, u, v, width, height, textureWidth, textureHeight);
        BookCenter.popPose(graphics);
    }
}
