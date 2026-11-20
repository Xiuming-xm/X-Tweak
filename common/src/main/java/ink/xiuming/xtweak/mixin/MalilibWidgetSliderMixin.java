package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * malilib 的滑块手柄宽度 = clamp((宽-4)/maxSteps, 8, (宽-4)/2)。
 * 数值范围很小时（如 1..5 只有 4 步）手柄会被算成近百像素宽，看起来就像滑块变粗/变宽。
 * 这里统一把手柄宽度压到 16px 以内，轨道映射仍由 malilib 自己计算。
 */
@Mixin(fi.dy.masa.malilib.gui.widgets.WidgetSlider.class)
public abstract class MalilibWidgetSliderMixin
{
    @Shadow
    protected int sliderWidth;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void xtweak$capSliderKnobWidth(CallbackInfo ci)
    {
        // 统一 8px 手柄，与数值范围无关。
        this.sliderWidth = 8;
    }
}
