package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.opt.ItemFrameOptimization;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.MapRenderState;

@Mixin(MapRenderer.class)
public abstract class MapRendererGuardMixin
{
    @Inject(
            method = "render(Lnet/minecraft/client/renderer/state/MapRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ZI)V",
            at = @At("HEAD"),
            cancellable = true)
    private void xtweak$skipRenderWhenTextureMissing(MapRenderState state, PoseStack poseStack,
            SubmitNodeCollector collector, boolean bl, int light, CallbackInfo ci)
    {
        if (state == null)
        {
            ci.cancel();

            return;
        }

        if (ItemFrameOptimization.stateTextureMissing(state))
        {
            ci.cancel();
        }
    }
}
