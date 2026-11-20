package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.DropStyleManager;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;

@Mixin(EntityRenderer.class)
public abstract class DropShadowMixin
{
    @Inject(method = "getShadowRadius(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)F",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void xtweak$itemStyleShadowRadius(EntityRenderState state, CallbackInfoReturnable<Float> cir)
    {
        if (state instanceof ItemEntityRenderState
                && DropStyleManager.isFlat2DMode()
                && DropStyleManager.shouldCastShadows() == false)
        {
            cir.setReturnValue(0.0F);
        }
    }
}
