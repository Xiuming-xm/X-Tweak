package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleRenderType;

/**
 * 异步粒子（第一版）：
 * 粒子数超过阈值时，按渲染类型把 {@link ParticleGroup#tickParticles()} 分到工作线程并行执行，
 * 主线程等待全部完成后再继续。粒子组之间互相独立，粒子生成/查询由粒子引擎自己的同步逻辑兜底。
 * 出现任何异常自动关闭本功能并退回原版同步逻辑。
 */
public final class AsyncParticles
{
    public static final Object ENGINE_LOCK = new Object();

    private static final AtomicBoolean FAILED = new AtomicBoolean();

    private static final AtomicBoolean RUNNING = new AtomicBoolean();

    private static ForkJoinPool pool;

    private static int poolThreads;

    /** 每 tick 的 Future 列表复用，避免每个 tick 新建集合。 */
    private static final List<Future<?>> FUTURES = new ArrayList<>();

    private AsyncParticles()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ASYNC_PARTICLES.getBooleanValue() && FAILED.get() == false;
    }

    /** 粒子引擎的 add / createParticle 在工作线程里被调用时，用这把锁串行化。 */
    public static boolean isRunning()
    {
        return RUNNING.get();
    }

    public static void tickGroups(Map<ParticleRenderType, ParticleGroup<?>> groups,
            BiConsumer<ParticleRenderType, ParticleGroup<?>> action)
    {
        if (isEnabled() == false || groups.size() < 2 || totalParticles(groups) < PersonalConfig.AsyncParticles.MIN_PARTICLES.getIntegerValue())
        {
            groups.forEach(action);
            return;
        }

        final ForkJoinPool executor = pool();

        try
        {
            RUNNING.set(true);
            final List<Future<?>> futures = FUTURES;
            futures.clear();

            for (Map.Entry<ParticleRenderType, ParticleGroup<?>> entry : groups.entrySet())
            {
                final ParticleRenderType type = entry.getKey();
                final ParticleGroup<?> group = entry.getValue();
                futures.add(executor.submit(() -> action.accept(type, group)));
            }

            for (Future<?> future : futures)
            {
                future.get(5L, TimeUnit.SECONDS);
            }
        }
        catch (Throwable throwable)
        {
            fail(throwable);
        }
        finally
        {
            RUNNING.set(false);
        }
    }

    private static int totalParticles(Map<ParticleRenderType, ParticleGroup<?>> groups)
    {
        int total = 0;

        for (ParticleGroup<?> group : groups.values())
        {
            total += group.size();
        }

        return total;
    }

    private static ForkJoinPool pool()
    {
        final int threads = Math.max(1, PersonalConfig.AsyncParticles.THREADS.getIntegerValue());

        if (pool == null || poolThreads != threads)
        {
            final ForkJoinPool previous = pool;

            pool = new ForkJoinPool(threads);
            poolThreads = threads;

            // 换池时回收旧工作线程，避免改线程数时泄漏一批线程。
            if (previous != null)
            {
                previous.shutdownNow();
            }
        }

        return pool;
    }

    private static void fail(Throwable throwable)
    {
        if (FAILED.compareAndSet(false, true))
        {
            XtweakLog.warn("异步粒子", "运行失败，已自动关闭", "{}", throwable.toString());
            XTweakConfigs.Features.ASYNC_PARTICLES.setBooleanValue(false);
            ink.xiuming.xtweak.options.ConfigLiveUpdate.markPassiveChanged();
        }
    }
}
