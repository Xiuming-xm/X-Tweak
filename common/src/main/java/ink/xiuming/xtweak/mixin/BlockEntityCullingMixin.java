package ink.xiuming.xtweak.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.BlockEntityCulling;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.LevelRenderState;

@Mixin(LevelRenderer.class)
public abstract class BlockEntityCullingMixin
{
    @Inject(method = "extractVisibleEntities", at = @At("HEAD"))
    private void xtweak$captureCullFrustum(Camera camera, Frustum frustum, DeltaTracker deltaTracker,
                                          LevelRenderState levelRenderState, CallbackInfo ci)
    {
        BlockEntityCulling.captureFrustum(camera, frustum);
    }

    @Redirect(
            require = 0,
            method = "extractVisibleBlockEntities",
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Ljava/util/List;add(Ljava/lang/Object;)Z"))
    private boolean xtweak$cullBlockEntity(List<BlockEntityRenderState> states, Object state)
    {
        if (state instanceof BlockEntityRenderState beState && BlockEntityCulling.shouldCull(beState))
        {
            return false;
        }

        return states.add((BlockEntityRenderState) state);
    }
}
