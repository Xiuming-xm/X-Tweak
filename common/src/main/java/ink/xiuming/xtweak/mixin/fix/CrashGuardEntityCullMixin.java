package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.fix.CrashGuard;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;

/**
 * <b>「常见崩溃拦截」的「实体可见性判定」隔离</b> —— 渲染器表还没建好时不要炸。
 *
 * <h2>它拦的是哪一次真实崩溃</h2>
 *
 * <p>2026-10-23 用户实测：资源重载还没跑完就进了服务器，世界开始渲染时
 * {@code EntityRenderDispatcher.shouldRender(...)}（intermediary <b>{@code method_3950}</b>，
 * {@code (class_1297, class_4604, D, D, D)Z}）里从渲染器表取到的
 * {@code EntityRenderer} 是 <b>null</b> ⇒ {@code NullPointerException} 直接把游戏带走。</p>
 *
 * <p>这不是「某个实体自己坏了」，而是<b>客户端整体状态还没就绪</b>。
 * 但降级方式很干净：{@code shouldRender} 本来就是<b>布尔判定</b>，返回 {@code false}
 * = 这帧不画这个实体（下一帧还会再问一次，等重载完成后自然恢复）。</p>
 *
 * <h2>为什么用 {@code @WrapMethod}</h2>
 *
 * <p>异常是在<b>方法体内部</b>抛的，{@code @Inject} 拦不到；只有把整个调用包进
 * try/catch 才行（与本工程 {@code CrashGuardEntityRenderMixin} 同一套做法）。</p>
 *
 * <p>不满足「开关打开 + 可安全跳过」时原样抛出，保持原版行为，让真 bug 可见。</p>
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class CrashGuardEntityCullMixin
{
    @WrapMethod(method = "shouldRender(Lnet/minecraft/world/entity/Entity;"
            + "Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z")
    private boolean xtweak$guardShouldRender(Entity entity, Frustum frustum,
            double camX, double camY, double camZ, Operation<Boolean> original)
    {
        try
        {
            return original.call(entity, frustum, camX, camY, camZ);
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("实体可见性判定", entity, error))
            {
                // false = 这帧跳过这个实体（原版语义允许；下一帧重试）。
                return false;
            }

            throw error;
        }
    }

    /**
     * <b>「手部渲染光照」隔离</b>（2026-10-23 实测新增）。
     *
     * <p>崩溃链：{@code GameRenderer.renderHand} → 本方法 → {@code getRenderer(entity)} 返回
     * <b>null</b> ⇒ NPE，整局带走。它发生在 {@code GameRenderer.renderWorld} 里、
     * <b>{@code LevelRenderer.renderLevel} 之外</b>，所以世界渲染总闸管不到它。</p>
     *
     * <p>靶子（javap 实测）：{@code EntityRenderDispatcher.getPackedLightCoords(Entity, float) → int}
     * （intermediary {@code method_23839}）。</p>
     *
     * <p>降级：出异常时返回 {@code 0x00F000F0}（= {@code LightTexture.FULL_BRIGHT} 的原始值），
     * 也就是「这一帧手部按全亮画」。手是玩家自己的东西，全亮最多看起来亮一点，
     * <b>不会黑屏、不会崩</b>；资源加载完成后原版自然恢复正常。</p>
     */
    @WrapMethod(method = "getPackedLightCoords", remap = false, require = 0)
    private int xtweak$guardPackedLight(Entity entity, float partialTick, Operation<Integer> original)
    {
        try
        {
            return original.call(entity, partialTick);
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("手部渲染光照", entity, error))
            {
                // LightTexture.FULL_BRIGHT 的原始值：0x00F000F0
                return 0x00F000F0;
            }

            throw error;
        }
    }
}