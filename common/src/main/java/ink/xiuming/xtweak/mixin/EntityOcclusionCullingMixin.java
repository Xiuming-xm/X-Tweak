package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.EntityOcclusionCulling;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;





@Mixin(value = EntityRenderer.class, priority = 1500)
public abstract class EntityOcclusionCullingMixin
{
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void xtweak$occlusionCull(Entity entity, Frustum frustum, double camX, double camY, double camZ,
            CallbackInfoReturnable<Boolean> cir)
    {
        if (EntityOcclusionCulling.isOccluded(entity, camX, camY, camZ))
        {
            cir.setReturnValue(false);
        }
    }
}
