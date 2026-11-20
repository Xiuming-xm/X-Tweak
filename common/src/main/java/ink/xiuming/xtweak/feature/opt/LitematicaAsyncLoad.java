package ink.xiuming.xtweak.feature.opt;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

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

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ASYNC_LITEMATICA_LOAD.getBooleanValue();
    }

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
