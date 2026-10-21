package ink.xiuming.xtweak.feature.opt;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * <b>多线程 / 异步投影加载</b>（Litematica 软依赖）。
 *
 * <h2>为什么要做</h2>
 *
 * <p>Litematica 的 {@code DataManager.load()} 在客户端线程上读配置、反序列化投影放置数据。
 * 投影很大或硬盘慢时，这一步会卡住渲染线程（进入世界/切换维度时最明显）。
 * 把它挪到后台线程，可以让加载期间画面继续响应。</p>
 *
 * <h2>本实现</h2>
 *
 * <p>只把 {@code DataManager.load()} 整个方法放到单独的后台线程执行；
 * {@code DataManager.fromJson(...)} 上加 {@code synchronized}，
 * 保证后台写数据与客户端线程读数据不会同时发生。</p>
 *
 * <p><b>为什么默认关闭</b>：Litematica 的数据结构并非为跨线程设计，
 * 加载期间如果有别的模组（或玩家操作）去读它，仍可能出现竞态。
 * 本功能只适合「明确知道自己在做什么」的玩家；默认关闭，打开后如遇异常，
 * 关掉即可回到原版同步加载。</p>
 *
 * <p><b>软依赖</b>：Litematica 没装时本类与对应 mixin 都不会被加载。</p>
 */
public final class LitematicaAsyncLoad
{
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable ->
    {
        Thread thread = new Thread(runnable, "XTweak-Litematica-Load");
        thread.setDaemon(true);
        return thread;
    });

    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    private LitematicaAsyncLoad()
    {
    }

    /** 总开关（{@code asyncLitematicaLoad}，需要 Litematica 前置，默认关闭）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ASYNC_LITEMATICA_LOAD.getBooleanValue();
    }

    /** 在后台执行一次加载；已有加载在跑时退回同步执行，避免两份数据同时写。 */
    public static void loadAsync(Runnable load)
    {
        if (load == null)
        {
            return;
        }

        if (!RUNNING.compareAndSet(false, true))
        {
            XtweakLog.warn("多线程投影加载", "重复加载",
                    "上一次异步加载尚未结束，本次改为同步加载（不会并发写同一份数据）");
            load.run();
            return;
        }

        try
        {
            WORKER.execute(() ->
            {
                long start = System.nanoTime();

                try
                {
                    load.run();
                }
                catch (Throwable throwable)
                {
                    XtweakLog.error("多线程投影加载", "后台加载",
                            "异步加载投影数据失败（Litematica 的数据结构不支持跨线程时请关闭本功能）",
                            throwable);
                }
                finally
                {
                    RUNNING.set(false);
                    long costMs = (System.nanoTime() - start) / 1_000_000L;
                    XtweakLog.debug("多线程投影加载", "完成", "后台加载耗时 {} ms", costMs);
                }
            });
        }
        catch (Throwable throwable)
        {
            RUNNING.set(false);
            load.run();
        }
    }
}
