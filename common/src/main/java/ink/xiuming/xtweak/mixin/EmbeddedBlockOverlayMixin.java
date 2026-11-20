package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.display.EmbeddedBlockOverlay;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

@Mixin(ScreenEffectRenderer.class)
public abstract class EmbeddedBlockOverlayMixin
{
    @Inject(method = "renderTex", at = @At("HEAD"), cancellable = true)
    private static void xtweak$skipEmbeddedBlockOverlay(TextureAtlasSprite sprite, PoseStack poseStack,
            MultiBufferSource bufferSource, CallbackInfo ci)
    {
        if (EmbeddedBlockOverlay.isEnabled())
        {
            ci.cancel();
        }
    }
}
