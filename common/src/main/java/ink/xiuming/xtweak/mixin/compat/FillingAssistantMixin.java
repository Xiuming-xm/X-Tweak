package ink.xiuming.xtweak.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.LpctoolsCompat;


@Mixin(targets = "lpctools.tools.fillingAssistant.FillingAssistant")
public abstract class FillingAssistantMixin
{
    @Inject(method = "disableTool", at = @At("HEAD"), cancellable = true)
    private static void xtweak$keepAliveWhileShulker(String reason, CallbackInfo ci)
    {
        if (("placeableItemRanOut".equals(reason) || "GUIOpened".equals(reason))
                && LpctoolsCompat.shouldPauseFilling())
        {
            ci.cancel();
        }
    }
}
