package ink.xiuming.xtweak.mixin.opt;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReceiver;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import ink.xiuming.xtweak.feature.opt.MiniHudOptimization;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Minecraft;
import fi.dy.masa.minihud.event.RenderHandler;

/**
 * <b>MiniHUD 掉帧优化</b>（软依赖）：把 {@code updateLines()} 挪到后台线程。
 *
 * <h2>靶子（javap -p -c，MiniHUD 0.38.16）</h2>
 *
 * <pre>
 * private void updateLines()                       // 每帧重建 HUD 行
 *   → lineWrappers.clear(); ... lineWrappers.add(...)   // 第一组 List.clear/add
 *   → lines.clear();        ... lines.add(...)          // 第二组（本 mixin 重定向的是这一组）
 * public void onRenderGameOverlayPostAdvanced(GuiContext, float, DeltaTracker)
 *   → updateLines()                                  // 本 mixin 在这里改成后台执行
 * </pre>
 *
 * <h2>为什么要重定向 List 写入</h2>
 *
 * <p>如果直接让后台线程跑 {@code updateLines}，它会写 MiniHUD 自己的 {@code lines}，
 * 渲染线程同一时间在读它 → {@code ConcurrentModificationException}。
 * 所以把 {@code updateLines} 内部对 {@code lines} 的 {@code clear/add} 重定向到本类的私有缓冲，
 * 后台只写缓冲；算完后由渲染线程一次性把缓冲复制回 {@code lines}。</p>
 *
 * <h2>并发与失败处理</h2>
 *
 * <ul>
 *   <li>同一时刻只允许一个后台任务（{@link MiniHudOptimization#tryStart()}），
 *       上一帧没算完就沿用上一帧的行，渲染线程不等；</li>
 *   <li>后台任务抛异常时记一条日志并结束本次任务，不影响游戏；</li>
 *   <li>开关关闭时完全走原版同步路径。</li>
 * </ul>
 *
 * <p><b>软依赖</b>：本 mixin 只在装 MiniHUD 时由 {@code OptMixinPlugin} 放行。</p>
 */
@Mixin(value = RenderHandler.class, remap = false, priority = 1500)
public abstract class MiniHudRenderHandlerMixin
{
    @Shadow
    @Final
    private List<String> lines;

    @Unique
    private final List<String> xtweak$lineBuffer = new ObjectArrayList<>(32);

    /** 重定向 {@code updateLines} 里对 {@code lines.add} 的调用（第二处 List.add）。 */
    @ModifyReceiver(
            method = "updateLines",
            at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 1),
            remap = false)
    private List<String> xtweak$redirectAdd(List<String> original, Object element)
    {
        return MiniHudOptimization.isEnabled() ? this.xtweak$lineBuffer : original;
    }

    /** 重定向 {@code updateLines} 里对 {@code lines.clear} 的调用（第二处 List.clear）。 */
    @ModifyReceiver(
            method = "updateLines",
            at = @At(value = "INVOKE", target = "Ljava/util/List;clear()V", ordinal = 1),
            remap = false)
    private List<String> xtweak$redirectClear(List<String> original)
    {
        return MiniHudOptimization.isEnabled() ? this.xtweak$lineBuffer : original;
    }

    /** 把渲染钩子里的 {@code updateLines()} 改成后台执行，算完后回渲染线程复制。 */
    @WrapOperation(
            method = "onRenderGameOverlayPostAdvanced",
            at = @At(value = "INVOKE",
                    target = "Lfi/dy/masa/minihud/event/RenderHandler;updateLines()V"),
            remap = false)
    private void xtweak$asyncUpdateLines(RenderHandler instance, Operation<Void> original)
    {
        if (!MiniHudOptimization.isEnabled())
        {
            original.call(instance);
            return;
        }

        if (!MiniHudOptimization.tryStart())
        {
            return;
        }

        final List<String> buffer = this.xtweak$lineBuffer;

        MiniHudOptimization.submit(() ->
        {
            try
            {
                original.call(instance);
            }
            catch (Throwable throwable)
            {
                ink.xiuming.xtweak.feature.XtweakLog.warn("MiniHUD 掉帧优化", "后台重建 HUD 行",
                        "重建失败，本帧沿用上一帧内容", throwable);
            }
            finally
            {
                Minecraft minecraft = Minecraft.getInstance();

                if (minecraft == null)
                {
                    MiniHudOptimization.finish();
                    return;
                }

                minecraft.execute(() ->
                {
                    try
                    {
                        MiniHudOptimization.copyInto(this.lines, buffer);
                    }
                    finally
                    {
                        MiniHudOptimization.finish();
                    }
                });
            }
        });
    }

}
