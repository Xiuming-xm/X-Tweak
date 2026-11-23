package ink.xiuming.xtweak.mixin.compat;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import ink.xiuming.xtweak.config.DeveloperMode;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;


@Mixin(value = GuiConfigsBase.class, remap = false)
public abstract class ConfigTitleDevModeMixin
{
    @Inject(method = "onMouseClicked", at = @At("HEAD"), require = 0, cancellable = true)
    private void xtweak$devModeTitleClicks(MouseButtonEvent event, boolean doubleClick,
            CallbackInfoReturnable<Boolean> cir)
    {
        if (DeveloperMode.onTitleClick(this, (int) event.x(), (int) event.y(), event.button()))
        {
            cir.setReturnValue(true);
        }
    }
}
