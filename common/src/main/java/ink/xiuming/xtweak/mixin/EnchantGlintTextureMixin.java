package ink.xiuming.xtweak.mixin;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;

import ink.xiuming.xtweak.feature.display.EnchantGlint;

@Mixin(TextureManager.class)
public abstract class EnchantGlintTextureMixin
{
    @Inject(
            method = "getTexture(Lnet/minecraft/resources/Identifier;)"
                    + "Lnet/minecraft/client/renderer/texture/AbstractTexture;",
            at = @At("HEAD"),
            cancellable = true)
    private void xtweak$overrideGlintTexture(Identifier id, CallbackInfoReturnable<AbstractTexture> cir)
    {
        AbstractTexture override = EnchantGlint.overrideTexture(id);

        if (override != null)
        {
            cir.setReturnValue(override);
        }
    }

    @Inject(
            method = "reload(Lnet/minecraft/server/packs/resources/PreparableReloadListener$SharedState;"
                    + "Ljava/util/concurrent/Executor;"
                    + "Lnet/minecraft/server/packs/resources/PreparableReloadListener$PreparationBarrier;"
                    + "Ljava/util/concurrent/Executor;)"
                    + "Ljava/util/concurrent/CompletableFuture;",
            at = @At("RETURN"))
    private void xtweak$afterTextureReload(PreparableReloadListener.SharedState currentReload,
            Executor taskExecutor, PreparableReloadListener.PreparationBarrier preparationBarrier,
            Executor reloadExecutor, CallbackInfoReturnable<CompletableFuture<Void>> cir)
    {
        EnchantGlint.onResourceReload();
    }
}
