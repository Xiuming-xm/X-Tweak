package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.fix.GuiUseFix;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

@Mixin(Minecraft.class)
public abstract class GuiUseFixMixin
{
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void xtweak$guiUseFixHead(Screen screen, CallbackInfo ci)
    {
        if (GuiUseFix.shouldClearQueuedUse() && GuiUseFix.isAffectedScreen(screen))
        {
            GuiUseFix.clearQueuedUse((Minecraft) (Object) this);
        }
    }

    @Inject(method = "setScreen", at = @At("RETURN"))
    private void xtweak$guiUseFixReturn(Screen screen, CallbackInfo ci)
    {
        if (GuiUseFix.shouldReleaseUsing() && GuiUseFix.isAffectedScreen(screen))
        {
            GuiUseFix.releaseUsing((Minecraft) (Object) this);
        }
    }
}