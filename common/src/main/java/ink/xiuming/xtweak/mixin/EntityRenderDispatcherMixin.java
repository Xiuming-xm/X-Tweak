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

/**
 * 堆叠实体渲染 —— 让被堆叠掉的实体在渲染阶段<b>彻底出局</b>。
 *
 * <p>裁剪点与「实体渲染聚合」那类做法用的是同一个可见性边界的，
 * 也就是在提交前的 {@code shouldRender} 上直接排除：</p>
 *
 * <pre>
 * &#64;Inject(method = "shouldRender", at = &#64;At("HEAD"), cancellable = true)
 * private void half_skipAggregatedEntity(Entity entity, Frustum frustum,
 *         double cameraX, double cameraY, double cameraZ, CallbackInfoReturnable&lt;Boolean&gt; cir) {
 *     if (EntityRenderAggregation.getInstance().shouldHide(entity)) cir.setReturnValue(false);
 * }
 * </pre>
 *
 * <p>{@code shouldRender} 返回 false 之后，{@code LevelRenderer} 连
 * {@code extractEntity} 都不会调用，实体既不会进渲染状态队列也不会被提交 ——
 * 比之前“把 {@code isInvisible} 置位”彻底得多（那个只会画成半透明）。
 * 碰撞箱由 {@link EntityHitboxDebugRendererMixin} 单独拦掉。</p>
 *
 * <p>代表实体的头顶标签沿用 half 的写法：名字 + {@code " * "} + 数量。</p>
 */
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
            // 原版名标签的挂点是 bbHeight + 0.5，这里压低一些（用户反馈“有点高”）
            state.nameTagAttachment = new Vec3(0.0D, entity.getBbHeight() + 0.2D, 0.0D);
        }
    }
}
