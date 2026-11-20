package ink.xiuming.xtweak.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import fi.dy.masa.malilib.hotkeys.IKeybind;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import ink.xiuming.xtweak.feature.ItemScrollerCreativeCompat;

/** 接管 ItemScroller 在创造模式背包里的「丢弃所有同类物品」。 */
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
