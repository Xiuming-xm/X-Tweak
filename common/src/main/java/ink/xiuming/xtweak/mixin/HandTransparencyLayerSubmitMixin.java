package ink.xiuming.xtweak.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.ItemDisplayContext;

import ink.xiuming.xtweak.feature.display.HandTransparency;

@Mixin(ItemStackRenderState.LayerRenderState.class)
public abstract class HandTransparencyLayerSubmitMixin
{
    @ModifyExpressionValue(
            require = 0,
            method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V",
            at = @At(value = "FIELD",
                    target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;"
                            + "displayContext:Lnet/minecraft/world/item/ItemDisplayContext;"))
    private ItemDisplayContext xtweak$noteContext(ItemDisplayContext original)
    {
        HandTransparency.enterSubmit(original);

        return original;
    }

    @ModifyExpressionValue(
            require = 0,
            method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V",
            at = @At(value = "FIELD",
                    target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState$LayerRenderState;"
                            + "tintLayers:[I"))
    private int[] xtweak$alphaTints(int[] original)
    {
        return HandTransparency.prepareTints(original);
    }

    @ModifyExpressionValue(
            require = 0,
            method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V",
            at = @At(value = "FIELD",
                    target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState$LayerRenderState;"
                            + "quads:Ljava/util/List;"))
    private List<BakedQuad> xtweak$remapQuads(List<BakedQuad> original)
    {
        return HandTransparency.prepareQuads(original);
    }

    @ModifyExpressionValue(
            require = 0,
            method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V",
            at = @At(value = "FIELD",
                    target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState$LayerRenderState;"
                            + "renderType:Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private RenderType xtweak$swapRenderType(RenderType original)
    {
        return HandTransparency.prepareRenderType(original);
    }

    @Inject(
            method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V",
            at = @At("RETURN"))
    private void xtweak$endSubmit(CallbackInfo ci)
    {
        HandTransparency.exitSubmit();
    }
}
