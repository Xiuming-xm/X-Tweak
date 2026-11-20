package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import ink.xiuming.xtweak.feature.MalilibScrollMemoryFeature;

@Mixin(value = GuiConfigsBase.class, remap = false)
public abstract class ConfigScrollMemoryScreenMixin
{
    @Inject(method = "initGui()V", at = @At("HEAD"), require = 0)
    private void xtweak$onInitGui(CallbackInfo ci)
    {
        MalilibScrollMemoryFeature.onScreenInit(this, this.getClass().getName());
    }

    @Inject(method = "removed()V", at = @At("HEAD"), require = 0)
    private void xtweak$onRemoved(CallbackInfo ci)
    {
        MalilibScrollMemoryFeature.onScreenRemoved(this);
    }
}
