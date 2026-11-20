package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.EntityOcclusionCulling;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;

/**
 * 在实体渲染器决定是否渲染时插入遮挡判断。优先于其它剔除模组的“已剔除”结果（返回 false 时我们不会再改回），
 * 同时补上它没剔除的实体，所以它和 EC 共存时是“覆盖”，不需要移除 EC。
 */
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
