package ink.xiuming.xtweak.mixin;

import com.mojang.blaze3d.platform.NativeImage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.TextureOptimization;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.resources.Identifier;

@Mixin(MipmapGenerator.class)
public abstract class MipmapGeneratorMixin
{
    @Inject(method = "generateMipLevels", at = @At("HEAD"), cancellable = true)
    private static void xtweak$lookupMipmaps(Identifier name, NativeImage[] byMipLevel, int maxLevel,
            MipmapStrategy strategy, float alphaCutoffBias, CallbackInfoReturnable<NativeImage[]> cir)
    {
        if (TextureOptimization.isEnabled() == false)
        {
            return;
        }

        NativeImage[] cached = TextureOptimization.lookup(name, byMipLevel, maxLevel, strategy, alphaCutoffBias);

        if (cached != null)
        {
            cir.setReturnValue(cached);
        }
    }

    @Inject(method = "generateMipLevels", at = @At("RETURN"))
    private static void xtweak$storeMipmaps(Identifier name, NativeImage[] byMipLevel, int maxLevel,
            MipmapStrategy strategy, float alphaCutoffBias, CallbackInfoReturnable<NativeImage[]> cir)
    {
        if (TextureOptimization.isEnabled() == false)
        {
            return;
        }

        TextureOptimization.store(name, byMipLevel, maxLevel, strategy, alphaCutoffBias, cir.getReturnValue());
    }
}
