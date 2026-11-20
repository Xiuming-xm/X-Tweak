package ink.xiuming.xtweak.mixin.fix;

import ink.xiuming.xtweak.feature.fix.BookCenter;

import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.input.MouseButtonEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ContainerEventHandler.class)
public interface BookScreenInputMixin
{
    @ModifyVariable(method = "mouseClicked", at = @At("HEAD"), argsOnly = true, index = 1)
    private MouseButtonEvent xtweak$remapClick(MouseButtonEvent event)
    {
        return BookCenter.remapMouse(this, event);
    }

    @ModifyVariable(method = "mouseDragged", at = @At("HEAD"), argsOnly = true, index = 1)
    private MouseButtonEvent xtweak$remapDrag(MouseButtonEvent event)
    {
        return BookCenter.remapMouse(this, event);
    }
}
