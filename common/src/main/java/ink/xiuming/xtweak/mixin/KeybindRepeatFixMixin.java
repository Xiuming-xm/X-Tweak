package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.platform.InputConstants;

import ink.xiuming.xtweak.feature.fix.KeybindRepeatFix;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;

@Mixin(KeyboardHandler.class)
public abstract class KeybindRepeatFixMixin
{
    @Unique
    private boolean xtweak$suppressRepeatClick;

    @Inject(method = "keyPress", at = @At("HEAD"))
    private void xtweak$markRepeatKeybindClick(long window, int action, KeyEvent event, CallbackInfo ci)
    {
        if (KeybindRepeatFix.isEnabled() == false)
        {
            return;
        }

        this.xtweak$suppressRepeatClick = KeybindRepeatFix.shouldSuppressRepeatClick(action, event);
    }

    @Redirect(
            require = 0,
            method = "keyPress",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/class_304;method_1420(Lnet/minecraft/class_3675$class_306;)V")
    )
    private void xtweak$skipRepeatKeybindClick(InputConstants.Key key)
    {
        if (this.xtweak$suppressRepeatClick)
        {
            KeybindRepeatFix.countSkippedRepeatClick();

            return;
        }

        KeyMapping.click(key);
    }
}
