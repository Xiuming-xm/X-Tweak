package ink.xiuming.xtweak.feature.opt;

import fi.dy.masa.malilib.event.TickHandler;
import fi.dy.masa.malilib.interfaces.IClientTickHandler;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;

/**
 * <b>优化 / QoL 分组的运行期 tick 驱动</b>。
 *
 * <p>目前只服务一件事：{@link IrisDebugPipelineCompat} 需要在 Iris 初始化完成之后
 * 注册调试管线，而配置初始化（{@code Features} 的静态块）早于客户端模组全部初始化。
 * 用 malilib 的 tick 回调做「延迟到游戏 tick 里执行」：等 Iris 就绪后再装，
 * 并在光影包从关→开时重装。</p>
 *
 * <p><b>为什么在配置初始化期注册</b>：malilib 的 {@code TickHandler} 在迭代回调列表时
 * 再注册会 {@code ConcurrentModificationException}，必须在初始化阶段一次性注册
 * （与工程里 {@code PbBreaker.registerTickHandler()} 同一约定）。</p>
 *
 * <p>注册失败只影响这一项兼容修复，不影响游戏启动；会记一条 warn 日志。</p>
 */
public final class OptRuntimeTicker implements IClientTickHandler
{
    private static boolean installed;

    private OptRuntimeTicker()
    {
    }

    /** 幂等注册。 */
    public static void register()
    {
        if (installed)
        {
            return;
        }

        try
        {
            TickHandler.getInstance().registerClientTickHandler(new OptRuntimeTicker());
            installed = true;
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn("优化/QoL", "注册 tick",
                    "注册优化分组的客户端 tick 回调失败: {}", throwable.toString());
        }
    }

    @Override
    public void onClientTick(Minecraft minecraft)
    {
        // 关闭时完全无工作：只有一次 boolean 读取，不检查模组、不反射、不轮询光影包
        if (!IrisDebugPipelineCompat.isEnabled())
        {
            return;
        }

        IrisDebugPipelineCompat.tick();
    }
}
