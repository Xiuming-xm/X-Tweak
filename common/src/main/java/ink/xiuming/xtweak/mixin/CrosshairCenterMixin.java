package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.Window;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

@Mixin(Gui.class)
public abstract class CrosshairCenterMixin
{
    @Redirect(
            require = 0,
            method = "renderCrosshair(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
                    ordinal = 0)
    )
    private void xtweak$centerCrosshair(GuiGraphics graphics, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height)
    {
        if (XTweakConfigs.Features.CENTERED_CROSSHAIR.getBooleanValue() == false)
        {
            graphics.blitSprite(pipeline, sprite, x, y, width, height);
            return;
        }

        Window window = Minecraft.getInstance().getWindow();
        int scale = Math.max(1, window.getGuiScale());

        float centerX = window.getWidth() / (2.0F * scale);
        float centerY = window.getHeight() / (2.0F * scale);

        float dx = Math.round((centerX - width / 2.0F) * 4.0F) / 4.0F - x;
        float dy = Math.round((centerY - height / 2.0F) * 4.0F) / 4.0F - y;

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(dx, dy);
        graphics.blitSprite(pipeline, sprite, x, y, width, height);
        pose.popMatrix();
    }
}
