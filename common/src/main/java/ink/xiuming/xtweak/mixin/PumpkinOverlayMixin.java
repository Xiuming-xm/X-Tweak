package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.feature.display.OverlayModify;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

@Mixin(Gui.class)
public abstract class PumpkinOverlayMixin
{
    @Shadow
    private void renderTextureOverlay(GuiGraphics graphics, Identifier texture, float opacity)
    {
        throw new AssertionError();
    }

    @Redirect(
            require = 0,
            method = "renderCameraOverlays",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Gui;renderTextureOverlay(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/Identifier;F)V"
            )
    )
    private void xtweak$pumpkinOpacity(Gui gui, GuiGraphics graphics, Identifier texture, float opacity)
    {
        if (OverlayModify.isPumpkinOverlay(texture))
        {
            this.renderTextureOverlay(graphics, texture, OverlayModify.pumpkinOpacity(opacity));
            return;
        }

        this.renderTextureOverlay(graphics, texture, opacity);
    }
}
