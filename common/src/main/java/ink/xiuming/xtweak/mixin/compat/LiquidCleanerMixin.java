package ink.xiuming.xtweak.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ShulkerExtraction;






@Mixin(targets = "lpctools.tools.liquidCleaner.LiquidCleaner")
public abstract class LiquidCleanerMixin
{
    @Inject(method = "disableTool", at = @At("HEAD"), cancellable = true)
    private static void xtweak$keepAliveWhileStealthMenu(String reason, CallbackInfo ci)
    {
        if ("GUIOpened".equals(reason) && ShulkerExtraction.isBusy())
        {
            ci.cancel();
        }
    }
}
