package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.PreciseHeartRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;

@Mixin(Gui.class)
public abstract class PreciseHeartGuiMixin
{
    @Inject(method = "renderHearts(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/player/Player;IIIIFIIIZ)V", at = @At("HEAD"))
    private void xtweak$preciseHeartsBegin(GuiGraphics guiGraphics, Player player, int leftX, int baseY,
            int rowSpacing, int regenerationIndex, float maxHealth, int ceilHealth, int displayHealth,
            int absorptionCeil, boolean blinking, CallbackInfo ci)
    {
        PreciseHeartRenderer.beginPass(player, leftX, baseY, rowSpacing, maxHealth);
    }

    @Inject(method = "renderHearts(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/player/Player;IIIIFIIIZ)V", at = @At("RETURN"))
    private void xtweak$preciseHeartsEnd(GuiGraphics guiGraphics, Player player, int leftX, int baseY,
            int rowSpacing, int regenerationIndex, float maxHealth, int ceilHealth, int displayHealth,
            int absorptionCeil, boolean blinking, CallbackInfo ci)
    {
        PreciseHeartRenderer.endPass();
    }
}
