package ink.xiuming.xtweak.mixin;

import com.mojang.blaze3d.vertex.PoseStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ElytraWingPoints;
import net.minecraft.client.model.object.equipment.ElytraModel;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;

@Mixin(ModelFeatureRenderer.class)
public abstract class ElytraWingTipRenderMixin
{
    @Shadow
    private PoseStack poseStack;

    @Inject(
            method = "renderModel(Lnet/minecraft/client/renderer/SubmitNodeStorage$ModelSubmit;"
                    + "Lnet/minecraft/client/renderer/rendertype/RenderType;"
                    + "Lcom/mojang/blaze3d/vertex/VertexConsumer;"
                    + "Lnet/minecraft/client/renderer/OutlineBufferSource;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;)V",
            at = @At("HEAD"))
    @SuppressWarnings("rawtypes")
    private void xtweak$sampleElytraWingTip(SubmitNodeStorage.ModelSubmit submit,
            net.minecraft.client.renderer.rendertype.RenderType renderType,
            com.mojang.blaze3d.vertex.VertexConsumer buffer,
            net.minecraft.client.renderer.OutlineBufferSource outlineBufferSource,
            net.minecraft.client.renderer.MultiBufferSource.BufferSource bufferSource,
            CallbackInfo ci)
    {
        Object model = submit.model();

        if (model instanceof ElytraModel)
        {
            ElytraWingPoints.sample(model, submit.state(), submit.pose());
        }
    }
}
