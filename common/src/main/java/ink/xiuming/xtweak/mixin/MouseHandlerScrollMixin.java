package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import ink.xiuming.xtweak.feature.FasterGuiScrolling;
import net.minecraft.client.MouseHandler;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerScrollMixin
{
    @ModifyVariable(method = "onScroll", at = @At("HEAD"), argsOnly = true, index = 3)
    private double xtweak$fasterGuiScrollHorizontal(double xOffset)
    {
        return FasterGuiScrolling.scaleWheelDelta(xOffset);
    }

    @ModifyVariable(method = "onScroll", at = @At("HEAD"), argsOnly = true, index = 5)
    private double xtweak$fasterGuiScrollVertical(double yOffset)
    {
        return FasterGuiScrolling.scaleWheelDelta(yOffset);
    }
}
