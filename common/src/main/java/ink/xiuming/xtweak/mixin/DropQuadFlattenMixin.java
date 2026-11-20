package ink.xiuming.xtweak.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import ink.xiuming.xtweak.feature.DropStyleManager;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;

@Mixin(ItemStackRenderState.LayerRenderState.class)
public abstract class DropQuadFlattenMixin
{
    @Shadow
    @Final
    private ItemStackRenderState field_55345;

    @ModifyArg(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitItem("
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/world/item/ItemDisplayContext;"
                            + "III[I"
                            + "Ljava/util/List;"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;"
                            + "Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V"),
            index = 6, require = 1)
    private List<BakedQuad> xtweak$flattenItemSides(List<BakedQuad> quads)
    {
        ItemDisplayContext displayContext = ((DropStateAccessor) this.field_55345).getDisplayContext();

        return DropStyleManager.flattenQuads(quads, displayContext);
    }
}
