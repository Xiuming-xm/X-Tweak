package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;






@Mixin(fi.dy.masa.malilib.gui.widgets.WidgetSlider.class)
public abstract class MalilibWidgetSliderMixin
{
    @Shadow
    protected int sliderWidth;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void xtweak$capSliderKnobWidth(CallbackInfo ci)
    {
        
        this.sliderWidth = 8;
    }
}
