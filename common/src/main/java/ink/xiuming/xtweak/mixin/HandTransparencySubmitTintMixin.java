package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.minecraft.client.renderer.SubmitNodeStorage;

import ink.xiuming.xtweak.feature.display.HandTransparency;

@Mixin(SubmitNodeStorage.class)
public abstract class HandTransparencySubmitTintMixin
{
    @ModifyArg(
            require = 0,
            method = "submitModel",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/SubmitNodeCollection;"
                            + "submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;"
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;III"
                            + "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;I"
                            + "Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"),
            index = 6)
    private int xtweak$alphaSubmitModel(int tintColor)
    {
        return HandTransparency.applySubmitTint(tintColor);
    }

    @ModifyArg(
            require = 0,
            method = "submitModelPart",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/SubmitNodeCollection;"
                            + "submitModelPart(Lnet/minecraft/client/model/geom/ModelPart;"
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;II"
                            + "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;ZZI"
                            + "Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;I)V"),
            index = 8)
    private int xtweak$alphaSubmitModelPart(int tintColor)
    {
        return HandTransparency.applySubmitTint(tintColor);
    }
}
