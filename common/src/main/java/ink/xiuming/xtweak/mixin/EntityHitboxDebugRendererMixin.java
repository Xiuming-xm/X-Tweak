package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.EntityStackManager;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 实体碰撞箱调试渲染器的两处改动：
 *
 * <ol>
 *   
 *   <li><b>堆叠实体渲染</b>：被堆叠掉的实体连碰撞箱都不画（在 {@code showHitboxes} 头部取消）。</li>
 * </ol>
 */
@Mixin(EntityHitboxDebugRenderer.class)
public abstract class EntityHitboxDebugRendererMixin
{
    @Inject(method = "showHitboxes", at = @At("HEAD"), cancellable = true)
    private void xtweak$hideStackedHitbox(Entity entity, float partialTick, boolean isServerEntity, CallbackInfo ci)
    {
        if (EntityStackManager.isSuppressed(entity))
        {
            ci.cancel();
        }
    }

    @Redirect(
            method = "showHitboxes",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/gizmos/Gizmos;arrow(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;I)Lnet/minecraft/gizmos/GizmoProperties;",
                    ordinal = 0)
    )
    private GizmoProperties xtweak$eyeLineNoArrow0(Vec3 from, Vec3 to, int color)
    {
        if (XTweakConfigs.Features.ENTITY_EYE_LINE.getBooleanValue())
        {
            return Gizmos.line(from, to, color);
        }

        return Gizmos.arrow(from, to, color);
    }

    @Redirect(
            method = "showHitboxes",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/gizmos/Gizmos;arrow(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;I)Lnet/minecraft/gizmos/GizmoProperties;",
                    ordinal = 1)
    )
    private GizmoProperties xtweak$eyeLineNoArrow1(Vec3 from, Vec3 to, int color)
    {
        if (XTweakConfigs.Features.ENTITY_EYE_LINE.getBooleanValue())
        {
            return Gizmos.line(from, to, color);
        }

        return Gizmos.arrow(from, to, color);
    }
}
