package ink.xiuming.xtweak.feature.opt;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

public final class MiniHudOptimization
{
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

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.OPT_MINI_HUD.getBooleanValue();
    }

    public static boolean tryStart()
    {
        return BUSY.compareAndSet(false, true);
    }

    public static void finish()
    {
        BUSY.set(false);
    }

    public static void submit(Runnable task)
    {
        WORKER.execute(task);
    }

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
