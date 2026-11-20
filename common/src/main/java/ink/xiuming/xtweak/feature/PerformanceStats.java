package ink.xiuming.xtweak.feature;

import java.lang.reflect.Field;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * 性能 HUD 的采样中心：帧时间、实体/粒子数量、网络包速率、物品实例数。
 * 全部为低成本采样：帧时间每帧一次，其它每 20 tick 一次。
 */
public final class PerformanceStats
{
    private static final int FRAME_SAMPLES = 120;

    private static final double[] FRAME_MS = new double[FRAME_SAMPLES];

    private static int frameCursor;

    private static int frameCount;

    private static long lastFrameNanos;

    public static volatile long packetsIn;

    public static volatile long packetsOut;

    private static long lastPacketsIn;

    private static long lastPacketsOut;

    private static double packetsInPerSecond;

    private static double packetsOutPerSecond;

    private static int entityCount;

    private static int itemCount;

    private static int particleCount;

    private static int iteminstancingInstances;

    private static int iteminstancingDraws;

    private static int sampleTicks;

    private static Field iteminstancingInstancesField;

    private static Field iteminstancingDrawsField;

    private static Object iteminstancingGeneric;

    private PerformanceStats()
    {
    }

    public static void onFrame()
    {
        final long now = System.nanoTime();

        if (lastFrameNanos != 0L)
        {
            final double millis = (now - lastFrameNanos) / 1_000_000.0D;
            FRAME_MS[frameCursor] = millis;
            frameCursor = (frameCursor + 1) % FRAME_SAMPLES;
            frameCount = Math.min(FRAME_SAMPLES, frameCount + 1);
        }

        lastFrameNanos = now;
    }

    public static void onClientTick()
    {
        if (++sampleTicks < 20)
        {
            return;
        }

        sampleTicks = 0;

        final long nowIn = packetsIn;
        final long nowOut = packetsOut;
        packetsInPerSecond = (nowIn - lastPacketsIn) / 1.0D;
        packetsOutPerSecond = (nowOut - lastPacketsOut) / 1.0D;
        lastPacketsIn = nowIn;
        lastPacketsOut = nowOut;

        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;

        if (level != null)
        {
            int entities = 0;
            int items = 0;

            for (final Entity entity : level.entitiesForRendering())
            {
                entities++;

                if (entity instanceof ItemEntity)
                {
                    items++;
                }
            }

            entityCount = entities;
            itemCount = items;
        }
        else
        {
            entityCount = 0;
            itemCount = 0;
        }

        try
        {
            particleCount = Integer.parseInt(minecraft.particleEngine.countParticles());
        }
        catch (RuntimeException ignored)
        {
            particleCount = 0;
        }

        readItemInstancingStatistics();
    }

    private static void readItemInstancingStatistics()
    {
        try
        {
            if (iteminstancingGeneric == null)
            {
                final Class<?> iteminstancing = Class.forName("first.iteminstancing.ItemInstancing");
                iteminstancingGeneric = iteminstancing.getField("GENERIC").get(null);
                iteminstancingInstancesField = iteminstancingGeneric.getClass().getField("instances");
                iteminstancingDrawsField = iteminstancingGeneric.getClass().getField("drawCalls");
            }

            iteminstancingInstances = iteminstancingInstancesField.getInt(iteminstancingGeneric);
            iteminstancingDraws = iteminstancingDrawsField.getInt(iteminstancingGeneric);
        }
        catch (ReflectiveOperationException | RuntimeException ignored)
        {
            iteminstancingInstances = 0;
            iteminstancingDraws = 0;
        }
    }

    public static double averageFrameMillis()
    {
        if (frameCount == 0)
        {
            return 0.0D;
        }

        double sum = 0.0D;

        for (int i = 0; i < frameCount; i++)
        {
            sum += FRAME_MS[i];
        }

        return sum / frameCount;
    }

    public static double p95FrameMillis()
    {
        if (frameCount == 0)
        {
            return 0.0D;
        }

        final double[] copy = new double[frameCount];
        System.arraycopy(FRAME_MS, 0, copy, 0, frameCount);
        java.util.Arrays.sort(copy);
        final int index = Math.min(copy.length - 1, (int) Math.ceil(copy.length * 0.95D) - 1);
        return copy[Math.max(0, index)];
    }

    public static int fps()
    {
        final double average = averageFrameMillis();
        return average > 0.0D ? (int) Math.round(1000.0D / average) : 0;
    }

    public static int entityCount()
    {
        return entityCount;
    }

    public static int itemCount()
    {
        return itemCount;
    }

    public static int particleCount()
    {
        return particleCount;
    }

    public static double packetsInPerSecond()
    {
        return packetsInPerSecond;
    }

    public static double packetsOutPerSecond()
    {
        return packetsOutPerSecond;
    }

    public static int iteminstancingInstances()
    {
        return iteminstancingInstances;
    }

    public static int iteminstancingDraws()
    {
        return iteminstancingDraws;
    }
}
