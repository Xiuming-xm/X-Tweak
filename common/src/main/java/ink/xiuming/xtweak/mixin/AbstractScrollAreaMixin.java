package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import ink.xiuming.xtweak.feature.FasterGuiScrolling;
import net.minecraft.client.gui.components.AbstractScrollArea;

@Mixin(AbstractScrollArea.class)
public abstract class AbstractScrollAreaMixin
{
    @ModifyVariable(method = "mouseScrolled", at = @At("HEAD"), argsOnly = true, index = 7)
    private double xtweak$fasterGuiScroll(double scrollY)
    {
        return scrollY * FasterGuiScrolling.getMultiplier();
    }
}
