package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.SkipLoadingScreenManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LevelLoadingScreen;

@Mixin(LevelLoadingScreen.class)
public abstract class ForceCloseLevelLoadingScreenMixin
{
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void xtweak$hideWorldLoadingScreen(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci)
    {
        if (SkipLoadingScreenManager.shouldHideWorldLoadingScreen()
                && SkipLoadingScreenManager.isInitialJoin() == false)
        {
            ci.cancel();
        }
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void xtweak$hideWorldLoadingScreenBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci)
    {
        if (SkipLoadingScreenManager.shouldHideWorldLoadingScreen()
                && SkipLoadingScreenManager.isInitialJoin() == false)
        {
            ci.cancel();
        }
    }

    @Inject(method = "onClose", at = @At("HEAD"))
    private void xtweak$markNotInitialJoin(CallbackInfo ci)
    {
        SkipLoadingScreenManager.onLevelLoadingScreenClosed();
    }
}
