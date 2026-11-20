package ink.xiuming.xtweak.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAsset;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ArmorSeeThrough;

@Mixin(EquipmentLayerRenderer.class)
public abstract class ArmorSeeThroughLayerMixin
{
    @Inject(
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
                    + "Lnet/minecraft/resources/ResourceKey;"
                    + "Lnet/minecraft/client/model/Model;"
                    + "Ljava/lang/Object;"
                    + "Lnet/minecraft/world/item/ItemStack;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "ILnet/minecraft/resources/Identifier;II)V",
            at = @At("HEAD"))
    private void xtweak$beginArmorSeeThrough(EquipmentClientInfo.LayerType layerType,
            ResourceKey<EquipmentAsset> assetKey, Model<?> model, Object object, ItemStack stack,
            PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier texture,
            int order, int outlineColor, CallbackInfo ci)
    {
        ArmorSeeThrough.begin(object instanceof EntityRenderState state ? state : null, stack,
                layerType);
    }

    @Redirect(
            require = 0,
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
                    + "Lnet/minecraft/resources/ResourceKey;"
                    + "Lnet/minecraft/client/model/Model;"
                    + "Ljava/lang/Object;"
                    + "Lnet/minecraft/world/item/ItemStack;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "ILnet/minecraft/resources/Identifier;II)V",
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;"
                            + "armorCutoutNoCull(Lnet/minecraft/resources/Identifier;)"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private static RenderType xtweak$translucentArmorType(Identifier texture)
    {
        if (ArmorSeeThrough.needsTranslucentRenderType())
        {
            return RenderTypes.armorTranslucent(texture);
        }

        return RenderTypes.armorCutoutNoCull(texture);
    }

    @Redirect(
            require = 0,
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
                    + "Lnet/minecraft/resources/ResourceKey;"
                    + "Lnet/minecraft/client/model/Model;"
                    + "Ljava/lang/Object;"
                    + "Lnet/minecraft/world/item/ItemStack;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "ILnet/minecraft/resources/Identifier;II)V",
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel("
                            + "Lnet/minecraft/client/model/Model;"
                            + "Ljava/lang/Object;"
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;"
                            + "III"
                            + "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"
                            + "I"
                            + "Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private static void xtweak$submitArmor(OrderedSubmitNodeCollector collector, Model<?> model,
            Object object, PoseStack poseStack, RenderType renderType, int light, int overlay,
            int color, TextureAtlasSprite sprite, int outlineColor,
            ModelFeatureRenderer.CrumblingOverlay crumbling)
    {
        if (ArmorSeeThrough.isFullyHidden())
        {
            return;
        }

        xtweak$forwardSubmitModel(collector, model, object, poseStack, renderType, light, overlay,
                ArmorSeeThrough.applyAlpha(color), sprite, outlineColor, crumbling);
    }

    @Redirect(
            require = 0,
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
                    + "Lnet/minecraft/resources/ResourceKey;"
                    + "Lnet/minecraft/client/model/Model;"
                    + "Ljava/lang/Object;"
                    + "Lnet/minecraft/world/item/ItemStack;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "ILnet/minecraft/resources/Identifier;II)V",
            at = @At(value = "INVOKE", ordinal = 1,
                    target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel("
                            + "Lnet/minecraft/client/model/Model;"
                            + "Ljava/lang/Object;"
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;"
                            + "III"
                            + "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"
                            + "I"
                            + "Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private static void xtweak$submitGlint(OrderedSubmitNodeCollector collector, Model<?> model,
            Object object, PoseStack poseStack, RenderType renderType, int light, int overlay,
            int color, TextureAtlasSprite sprite, int outlineColor,
            ModelFeatureRenderer.CrumblingOverlay crumbling)
    {
        if (ArmorSeeThrough.isFullyHidden())
        {
            return;
        }

        xtweak$forwardSubmitModel(collector, model, object, poseStack, renderType, light, overlay,
                ArmorSeeThrough.applyAlpha(color), sprite, outlineColor, crumbling);
    }

    @Redirect(
            require = 0,
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
                    + "Lnet/minecraft/resources/ResourceKey;"
                    + "Lnet/minecraft/client/model/Model;"
                    + "Ljava/lang/Object;"
                    + "Lnet/minecraft/world/item/ItemStack;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "ILnet/minecraft/resources/Identifier;II)V",
            at = @At(value = "INVOKE", ordinal = 2,
                    target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel("
                            + "Lnet/minecraft/client/model/Model;"
                            + "Ljava/lang/Object;"
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;"
                            + "III"
                            + "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"
                            + "I"
                            + "Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private static void xtweak$submitTrim(OrderedSubmitNodeCollector collector, Model<?> model,
            Object object, PoseStack poseStack, RenderType renderType, int light, int overlay,
            int color, TextureAtlasSprite sprite, int outlineColor,
            ModelFeatureRenderer.CrumblingOverlay crumbling)
    {
        if (ArmorSeeThrough.isFullyHidden())
        {
            return;
        }

        if (ArmorSeeThrough.isTranslucent())
        {
            renderType = RenderTypes.armorTranslucent(Sheets.ARMOR_TRIMS_SHEET);
            color = ArmorSeeThrough.applyAlpha(color);
        }

        xtweak$forwardSubmitModel(collector, model, object, poseStack, renderType, light, overlay,
                color, sprite, outlineColor, crumbling);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void xtweak$forwardSubmitModel(OrderedSubmitNodeCollector collector, Model<?> model,
            Object object, PoseStack poseStack, RenderType renderType, int light, int overlay,
            int color, TextureAtlasSprite sprite, int outlineColor,
            ModelFeatureRenderer.CrumblingOverlay crumbling)
    {
        ((OrderedSubmitNodeCollector) collector).submitModel((Model) model, object, poseStack,
                renderType, light, overlay, color, sprite, outlineColor, crumbling);
    }
}
