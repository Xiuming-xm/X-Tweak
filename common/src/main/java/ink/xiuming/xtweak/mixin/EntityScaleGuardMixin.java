package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.EntityScaleGuard;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;

/**
 * <b>「实体体积崩溃防护」的靶点</b>：{@code EntityRenderDispatcher.shouldRender}。
 *
 * <h2>为什么是这里</h2>
 *
 * <p>它是<b>每个可见实体每帧都要经过</b>的总闸门（返回 false = 这一帧不画它）。
 * 超大尺寸实体（MC-305468：{@code Size}/对{@code scale} 被设成天文数字）的崩溃发生在
 * 渲染阶段 —— 尺寸被乘进顶点/阴影/轮廓几何 ⇒ GL 挂起甚至崩溃，且<b>不抛异常</b>，
 * 所以 {@code crashGuard} 那套"catch 异常"拦不住。⇒ 必须在这里<b>前置跳过</b>。</p>
 *
 * <h2>与已有注入的关系</h2>
 *
 * <p>{@code fix.CrashGuardEntityCullMixin} 也用 {@code @WrapMethod} 包了这个方法
 * （那是"渲染器表还没建好 ⇒ null"的兜底）。两个 mixin 作用在同一方法上，
 * 本类用 {@code @Inject(HEAD, cancellable)}、对方用 {@code @WrapMethod}，互不冲突
 * （一个在方法头短路，一个在方法外层包异常）。</p>
 *
 * <p>开关关闭 / 实体是本地玩家 / 尺寸正常 ⇒ 原样返回原版结果。</p>
 */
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
            // 这一帧不画它：绕过渲染层的超大尺寸乘法，避免 GL 挂起/崩溃。
            cir.setReturnValue(Boolean.FALSE);
        }
    }
}