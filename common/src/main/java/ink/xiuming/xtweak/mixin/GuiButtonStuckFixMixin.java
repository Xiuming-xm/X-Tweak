package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ButtonFix;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.MouseButtonInfo;

@Mixin(MouseHandler.class)
public abstract class GuiButtonStuckFixMixin
{
    @Inject(
            method = "onButton",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z",
                    shift = At.Shift.AFTER)
    )
    private void xtweak$clearButtonFocusAfterClick(long window, MouseButtonInfo buttonInfo, int action,
            CallbackInfo ci)
    {
        ButtonFix.clearFocusIfFocusedIs(AbstractButton.class);
    }

    @Inject(
            method = "onButton",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screens/Screen;mouseReleased(Lnet/minecraft/client/input/MouseButtonEvent;)Z",
                    shift = At.Shift.AFTER)
    )
    private void xtweak$clearSliderFocusAfterRelease(long window, MouseButtonInfo buttonInfo, int action,
            CallbackInfo ci)
    {
        ButtonFix.clearFocusIfFocusedIs(AbstractSliderButton.class);
    }
}
