package ink.xiuming.xtweak.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.render.GuiContext;
import ink.xiuming.xtweak.util.math.MathTooltip;








@Mixin(value = fi.dy.masa.malilib.render.RenderUtils.class, remap = false)
public class RenderUtilsHoverTextMixin
{
    @Inject(method = "drawHoverText(Lfi/dy/masa/malilib/render/GuiContext;IILjava/util/List;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void xtweak$drawMathHoverText(GuiContext context, int x, int y, List<String> lines,
            CallbackInfo ci)
    {
        if (context == null || lines == null || lines.isEmpty() || MathTooltip.containsMath(lines) == false)
        {
            return;
        }

        try
        {
            MathTooltip.draw(context, context.fontRenderer(), x, y, lines);
            ci.cancel();
        }
        catch (Throwable ignored)
        {
            
        }
    }
}
