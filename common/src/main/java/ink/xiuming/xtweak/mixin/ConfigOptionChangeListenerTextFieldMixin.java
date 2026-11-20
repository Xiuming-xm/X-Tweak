package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import fi.dy.masa.malilib.config.IStringRepresentable;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.config.gui.ConfigOptionChangeListenerTextField;

@Mixin(ConfigOptionChangeListenerTextField.class)
public abstract class ConfigOptionChangeListenerTextFieldMixin
{
    @Shadow
    protected IStringRepresentable config;

    @Shadow
    protected GuiTextFieldGeneric textField;

    @Inject(
            method = "onTextChange(Lfi/dy/masa/malilib/gui/GuiTextFieldGeneric;)Z",
            at = @At("RETURN"))
    private void xtweak$commitOnEveryChange(GuiTextFieldGeneric field,
            CallbackInfoReturnable<Boolean> cir)
    {
        try
        {
            String text = field.getValue();

            if (text == null)
            {
                return;
            }

            if (text.equals(this.config.getStringValue()) == false)
            {
                this.config.setValueFromString(text);
            }
        }
        catch (RuntimeException | LinkageError ignored)
        {
        }
    }
}
