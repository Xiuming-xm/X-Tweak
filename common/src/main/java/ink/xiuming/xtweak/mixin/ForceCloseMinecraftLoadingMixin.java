package ink.xiuming.xtweak.mixin;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.SkipLoadingReconfigBridgeScreen;
import ink.xiuming.xtweak.feature.SkipLoadingScreenManager;
import ink.xiuming.xtweak.feature.SkipLoadingTitleBridgeScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerReconfigScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;

@Mixin(Minecraft.class)
public abstract class ForceCloseMinecraftLoadingMixin
{
    @Shadow
    @Nullable
    public abstract ClientPacketListener getConnection();

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen xtweak$replaceLoadingScreens(Screen screen)
    {
        if (SkipLoadingScreenManager.shouldHideReconfigScreen()
                && screen instanceof ServerReconfigScreen)
        {
            ClientPacketListener listener = this.getConnection();

            if (listener != null)
            {
                return new SkipLoadingReconfigBridgeScreen(listener.getConnection());
            }

            return screen;
        }

        if (SkipLoadingScreenManager.shouldHideTitleScreenFade()
                && screen instanceof TitleScreen)
        {
            return new SkipLoadingTitleBridgeScreen();
        }

        return screen;
    }

    @Inject(method = "clearClientLevel", at = @At("HEAD"))
    private void xtweak$captureFrameOnLevelClear(Screen screen, CallbackInfo ci)
    {
        SkipLoadingScreenManager.captureLastFrame();
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
    private void xtweak$resetOnDisconnect(Screen screen, boolean saving, boolean showProgress, CallbackInfo ci)
    {
        SkipLoadingScreenManager.onDisconnect();
    }
}
