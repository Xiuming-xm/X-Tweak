package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.EntityStackManager;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin
{
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void xtweak$skipStackedEntities(Entity entity, Frustum frustum,
            double cameraX, double cameraY, double cameraZ, CallbackInfoReturnable<Boolean> cir)
    {
        if (EntityStackManager.isSuppressed(entity))
        {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void xtweak$labelStackedEntities(Entity entity, float partialTick,
            CallbackInfoReturnable<EntityRenderState> cir)
    {
        EntityRenderState state = cir.getReturnValue();

        if (state == null)
        {
            return;
        }

        Component label = EntityStackManager.getLabel(entity);

        if (label != null)
        {
            state.nameTag = label;
            state.nameTagAttachment = new Vec3(0.0D, entity.getBbHeight() + 0.2D, 0.0D);
        }
    }
}
