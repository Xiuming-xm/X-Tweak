package ink.xiuming.xtweak.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.LpctoolsCompat;


@Mixin(targets = "lpctools.tools.liquidCleaner.LiquidCleanerRunner")
public abstract class LiquidCleanerRunnerMixin
{
    @Inject(method = "onEndTick", at = @At("HEAD"), cancellable = true)
    private void xtweak$pauseCleaning(CallbackInfo ci)
    {
        if (LpctoolsCompat.shouldPauseFilling())
        {
            ci.cancel();
        }
    }
}
