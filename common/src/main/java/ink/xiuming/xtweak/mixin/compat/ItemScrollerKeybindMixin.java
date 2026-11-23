package ink.xiuming.xtweak.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import fi.dy.masa.malilib.hotkeys.IKeybind;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import ink.xiuming.xtweak.feature.ItemScrollerCreativeCompat;


@Mixin(targets = "fi.dy.masa.itemscroller.event.KeybindCallbacks")
public abstract class ItemScrollerKeybindMixin
{
    @Inject(method = "onKeyActionImpl", at = @At("HEAD"), cancellable = true)
    private void xtweak$creativeDropAllMatching(KeyAction action, IKeybind key,
            CallbackInfoReturnable<Boolean> cir)
    {
        if (ItemScrollerCreativeCompat.onKeyAction(action, key))
        {
            cir.setReturnValue(true);
        }
    }
}
