package ink.xiuming.xtweak.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.render.GuiContext;
import ink.xiuming.xtweak.util.math.MathTooltip;

/**
 * 配置项悬停提示里支持 {@code $...$} 公式。
 *
 * <p>malilib 的悬停提示走 {@code RenderUtils.drawHoverText(GuiContext, x, y, List&lt;String&gt;)}，
 * 而不是原版 tooltip 管线，所以公式只能在这里接管：只有当某一行真的写了公式时才取消原方法，
 * 其余情况完全不碰（外观、换行、颜色都由 malilib 自己处理）。</p>
 */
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
            // 画不出来就交回 malilib 的原文显示，绝不因为公式把提示弄没
        }
    }
}
