package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.SkipLoadingScreenManager;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.InputQuirks;

@Mixin(MouseHandler.class)
public class ForceCloseMouseHandlerLoadingMixin
{
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private boolean mouseGrabbed;

    @Inject(
            method = "grabMouse",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/KeyMapping;setAll()V",
                    shift = At.Shift.AFTER
            )
    )
    private void xtweak$restoreSprintKeysOnMouseGrab(CallbackInfo ci)
    {
        if (SkipLoadingScreenManager.shouldHideReconfigScreen() == false)
        {
            return;
        }

        if (this.minecraft.isWindowActive()
                && this.mouseGrabbed
                && InputQuirks.REPLACE_CTRL_KEY_WITH_CMD_KEY == false)
        {
            KeyMapping.setAll();
        }
    }
}
