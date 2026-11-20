package ink.xiuming.xtweak.mixin.modmenu;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.terraformersmc.modmenu.gui.widget.ModListWidget;
import ink.xiuming.xtweak.feature.ModListScrollMemoryFeature;
import ink.xiuming.xtweak.feature.XtweakLog;

@Mixin(value = ModListWidget.class, remap = false)
public abstract class ModListWidgetMixin
{
    @Shadow
    private Double restoreScrollY;

    private boolean xtweak$scrollRestored = false;

    @Inject(method = "setScrollAmount", at = @At("HEAD"), require = 0)
    private void xtweak$onSetScrollAmount(double amount, CallbackInfo ci)
    {
        ModListScrollMemoryFeature.onScrollAmountChanged(amount);
    }

    @Inject(method = "finalizeInit", at = @At("HEAD"), require = 0)
    private void xtweak$restoreScrollAmount(CallbackInfo ci)
    {
        if (this.xtweak$scrollRestored)
        {
            return;
        }

        double saved = ModListScrollMemoryFeature.getSavedScrollAmount();

        if (saved < 0.0)
        {
            return;
        }

        this.xtweak$scrollRestored = true;
        this.restoreScrollY = saved;

        XtweakLog.debug("模组列表滚动", "恢复", "恢复模组列表滚动位置 -> {}", saved);
    }
}
