package ink.xiuming.xtweak.mixin.fix;

import ink.xiuming.xtweak.feature.fix.BookCenter;

import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.input.MouseButtonEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(BookViewScreen.class)
public abstract class BookViewClickMixin
{
    @ModifyVariable(method = "mouseClicked", at = @At("HEAD"), argsOnly = true, index = 1)
    private MouseButtonEvent xtweak$remapClickForLinks(MouseButtonEvent event)
    {
        return BookCenter.remapMouse(this, event);
    }
}
