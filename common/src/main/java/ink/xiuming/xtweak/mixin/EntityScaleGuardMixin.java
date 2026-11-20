package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.EntityScaleGuard;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityScaleGuardMixin
{
    @Inject(
            method = "shouldRender(Lnet/minecraft/world/entity/Entity;"
                    + "Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z",
            at = @At("HEAD"),
            cancellable = true,
            require = 0)
    private void xtweak$skipOversizedEntity(Entity entity, Frustum frustum,
            double camX, double camY, double camZ, CallbackInfoReturnable<Boolean> cir)
    {
        if (EntityScaleGuard.shouldSkip(entity))
        {
            cir.setReturnValue(Boolean.FALSE);
        }
    }
}