package ink.xiuming.xtweak.mixin;

import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.mojang.blaze3d.platform.NativeImage;

import ink.xiuming.xtweak.feature.ScreenshotClipboard;
import net.minecraft.client.Screenshot;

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
