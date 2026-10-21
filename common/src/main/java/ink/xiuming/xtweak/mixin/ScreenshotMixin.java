package ink.xiuming.xtweak.mixin;

import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.mojang.blaze3d.platform.NativeImage;

import ink.xiuming.xtweak.feature.ScreenshotClipboard;
import net.minecraft.client.Screenshot;

/**
 * 截图复制到剪贴板（参考 half 的 {@code mixin/截图相关实现.java}，1.21.5~26.1 那条分支）。
 *
 * <pre>
 * &#64;ModifyVariable(method = "takeScreenshot(Lcom/mojang/blaze3d/pipeline/RenderTarget;ILjava/util/function/Consumer;)V",
 *         at = &#64;At("HEAD"), argsOnly = true, ordinal = 0)
 * private static Consumer&lt;NativeImage&gt; half$wrapScreenshotConsumer(Consumer&lt;NativeImage&gt; original) {
 *     return ScreenshotClipboard.wrap(original);
 * }
 * </pre>
 *
 * <p>1.21.11 里 {@code Screenshot} 同时有
 * {@code takeScreenshot(RenderTarget, Consumer)} 与
 * {@code takeScreenshot(RenderTarget, int, Consumer)}，这里挂后者（F2 截图走的 {@code grab} 内部会调用它）。</p>
 */
@Mixin(Screenshot.class)
public abstract class ScreenshotMixin
{
    @ModifyVariable(
            method = "takeScreenshot(Lcom/mojang/blaze3d/pipeline/RenderTarget;ILjava/util/function/Consumer;)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0)
    private static Consumer<NativeImage> xtweak$wrapScreenshotConsumer(Consumer<NativeImage> original)
    {
        return ScreenshotClipboard.wrap(original);
    }
}
