package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.fix.CrashGuard;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

/**
 * <b>「常见崩溃拦截」的实体渲染隔离</b> —— 单个实体渲染炸了，跳过它，游戏继续。
 *
 * <h2>靶子</h2>
 *
 * <p>{@code EntityRenderDispatcher.extractEntity(Entity, float)}（javap 实测
 * intermediary {@code method_72977}）负责构建实体的渲染状态，是<b>每个可见实体每帧都走一遍</b>
 * 的入口。任何一个实体在这里抛异常，整帧渲染就中断 ⇒ 游戏崩溃。</p>
 *
 * <p>用户实测的那次崩溃正是这条链：
 * {@code ItemFrameEntityRenderer → MapRenderer.draw → RenderLayers.text → NPE}。</p>
 *
 * <h2>为什么必须用 {@code @WrapMethod} 而不是 {@code @Inject}</h2>
 *
 * <p>{@code @Inject} 只能插在方法<b>前后</b>，拦不到方法<b>内部</b>抛出的异常 ——
 * 那正是我们要拦的东西。{@code @WrapMethod}（MixinExtras）能把整个原方法调用包进
 * 我们的 try/catch 里，这才是正确工具。</p>
 *
 * <h2>降级语义与版原一致</h2>
 *
 * <p>{@code extractEntity} 的返回值本来就是<b>可空</b>的（原版在部分条件下也返回 null
 * 表示「这帧不用画它」）。所以「渲染失败 ⇒ 返回 null ⇒ 跳过这个实体」是原版
 * 本来就支持的降级方式，不是硬造非法状态。下一帧它会再试一次。</p>
 *
 * <h2>只在这两个前提下才拦</h2>
 *
 * <ol>
 *   <li>功能开关「常见崩溃拦截」打开；</li>
 *   <li>{@link CrashGuard#shouldCatch} 判定该异常属于「可安全跳过」的类别，
 *       且<b>不是</b> {@code VirtualMachineError}（OOM / 栈溢出）——
 *       那种情况下 JVM 已不可信，继续跑只会更糟，必须让它崩。</li>
 * </ol>
 *
 * <p>不满足就<b>原样抛出</b>，保持原版行为，让真正的 bug 能被看见。</p>
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class CrashGuardEntityRenderMixin
{
    /**
     * 包住实体渲染状态抽取；失败且可安全跳过时返回 null（= 这帧不画这个实体）。
     *
     * @param entity      正在渲染的实体（日志里要写明是哪个）
     * @param partialTick 帧插值
     * @param original    原方法
     */
    @WrapMethod(method = "extractEntity")
    private EntityRenderState xtweak$guardEntityExtract(Entity entity, float partialTick,
            Operation<EntityRenderState> original)
    {
        try
        {
            return original.call(entity, partialTick);
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("实体渲染", entity, error))
            {
                // 返回 null = 这个实体这帧不画，原版照常继续处理其它实体。
                return null;
            }

            // 不可安全跳过：原样抛出，保持原版行为。
            throw error;
        }
    }
}
