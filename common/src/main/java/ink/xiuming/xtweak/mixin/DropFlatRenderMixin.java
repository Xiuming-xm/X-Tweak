package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.DropStyleManager;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

@Mixin(ItemEntityRenderer.class)
public abstract class DropFlatRenderMixin extends EntityRenderer<net.minecraft.world.entity.item.ItemEntity, ItemEntityRenderState>
{
    @Shadow
    @Final
    private RandomSource random;

    protected DropFlatRenderMixin(EntityRendererProvider.Context context)
    {
        super(context);
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void xtweak$submitFlat2D(ItemEntityRenderState state, PoseStack poseStack,
            SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci)
    {
        if (DropStyleManager.isFlat2DMode() == false)
        {
            return;
        }

        if (state == null || state.item.isEmpty())
        {
            return;
        }

        boolean gui3d = state.item.usesBlockLight();

        boolean faceCamera = gui3d == false || DropStyleManager.shouldAffect3DModels();

        poseStack.pushPose();

        try
        {
            net.minecraft.world.phys.AABB box = state.item.getModelBoundingBox();

            float hover = (float) -box.minY + 0.0625F;

            float bob = Mth.sin(state.ageInTicks / 10.0F + state.bobOffset) * 0.1F + 0.1F;

            poseStack.translate(0.0F, bob + hover, 0.0F);

            if (faceCamera)
            {
                poseStack.mulPose(camera.orientation);
            }
            else
            {
                float spin = net.minecraft.world.entity.item.ItemEntity.getSpin(state.ageInTicks, state.bobOffset);
                poseStack.mulPose(com.mojang.math.Axis.YP.rotation(spin));
            }

            ItemEntityRenderer.submitMultipleFromCount(poseStack, collector, state.lightCoords, state, this.random, box);
        }
        finally
        {
            poseStack.popPose();
        }

        super.submit(state, poseStack, collector, camera);

        ci.cancel();
    }
}
