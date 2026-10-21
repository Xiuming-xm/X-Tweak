package ink.xiuming.xtweak.feature.opt;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * <b>MiniHUD 掉帧优化</b>（对 MiniHUD 本身，不是对 X-Tweak 的 HUD）。
 *
 * <h2>为什么要做</h2>
 *
 * <p>MiniHUD 的 {@code RenderHandler.updateLines()} 每帧都会把启用的信息行重新拼一遍
 * （字符串拼接、格式化、排序、换行）。信息行很多时，这部分 CPU 时间直接占在渲染线程上，
 * 表现为「开了 MiniHUD 就掉帧」。它跟选区/联动框选无关，是 MiniHUD 自身的开销。</p>
 *
 * <h2>本实现（软依赖）</h2>
 *
 * <p>把 {@code updateLines()} 挪到一个单独的守护线程执行，结果写进私有缓冲；
 * 渲染线程在下一帧开始前把缓冲复制回 MiniHUD 自己的 {@code lines} 列表。
 * 这样渲染线程只做一次 {@code clear + addAll}，不再承担拼字符串的开销。</p>
 *
 * <p><b>必须软依赖</b>：MiniHUD 没装时本类不会被加载（由 compat mixin 配置的插件拦截），
 * 配置项显示为红色不可开启；装了才生效。</p>
 *
 * <p><b>并发边界</b>：同一时刻只允许一个后台任务（{@link #tryStart()}），
 * 结果只在渲染线程写回；MiniHUD 自己的数据（DataStorage/HudDataManager）仍然只被后台读，
 * 若并行访问抛异常会被捕获并回退到「这一帧不更新」，不影响游戏。</p>
 */
public final class MiniHudOptimization
{
    /** 单线程即可：多个 HUD 行集合同时重建没有意义，还会争 MiniHUD 的内部数据。 */
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable ->
    {
        Thread thread = new Thread(runnable, "XTweak-MiniHUD-Lines");
        thread.setDaemon(true);
        return thread;
    });

    private static final AtomicBoolean BUSY = new AtomicBoolean(false);

    private MiniHudOptimization()
    {
    }

    /** 总开关（{@code optMiniHud}，需要 MiniHUD 前置）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.OPT_MINI_HUD.getBooleanValue();
    }

    /** 尝试占用后台任务名额；已有任务在跑时返回 false（本帧沿用上一次的行，不阻塞渲染线程）。 */
    public static boolean tryStart()
    {
        return BUSY.compareAndSet(false, true);
    }

    /** 后台任务结束（包括异常路径）后必须调用。 */
    public static void finish()
    {
        BUSY.set(false);
    }

    /** 提交后台任务；执行器是守护线程，不会阻止游戏退出。 */
    public static void submit(Runnable task)
    {
        WORKER.execute(task);
    }

    /** 把后台算好的行复制进 MiniHUD 的列表（只在渲染线程调用）。 */
    public static void copyInto(List<String> target, List<String> buffer)
    {
        try
        {
            target.clear();
            target.addAll(buffer);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn("MiniHUD 掉帧优化", "写回 HUD 行",
                    "复制后台结果失败，本次保留上一帧内容", throwable);
        }
    }
}
