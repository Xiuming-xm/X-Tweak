package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.WingTrailContour;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;

@Mixin(LevelRenderer.class)
public abstract class WingTrailContourRenderMixin
{
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$wingTrailContour(PoseStack poseStack, LevelRenderState levelRenderState,
                                           SubmitNodeCollector collector, CallbackInfo ci)
    {
        WingTrailContour.render(poseStack, levelRenderState, collector);
    }
}
