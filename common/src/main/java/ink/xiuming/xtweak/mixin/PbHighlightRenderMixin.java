package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.areafill.AreaFillRenderer;
import ink.xiuming.xtweak.feature.containerfill.ContainerFillHighlight;
import ink.xiuming.xtweak.feature.debug.BlockHighlightTestRenderer;
import ink.xiuming.xtweak.feature.piston.PbHighlightRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;

@Mixin(LevelRenderer.class)
public abstract class PbHighlightRenderMixin
{
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$pbBreakHighlight(PoseStack poseStack, LevelRenderState levelRenderState,
                                         SubmitNodeCollector collector, CallbackInfo ci)
    {
        PbHighlightRenderer.submit(poseStack, levelRenderState, collector);
    }

    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$areaFillHighlight(PoseStack poseStack, LevelRenderState levelRenderState,
                                          SubmitNodeCollector collector, CallbackInfo ci)
    {
        AreaFillRenderer.submit(poseStack, levelRenderState, collector);
    }

    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$containerFillHighlight(PoseStack poseStack, LevelRenderState levelRenderState,
                                               SubmitNodeCollector collector, CallbackInfo ci)
    {
        ContainerFillHighlight.submit(poseStack, levelRenderState, collector);
    }

    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$blockHighlightTest(PoseStack poseStack, LevelRenderState levelRenderState,
                                           SubmitNodeCollector collector, CallbackInfo ci)
    {
        BlockHighlightTestRenderer.submit(poseStack, levelRenderState, collector);
    }
}
