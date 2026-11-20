package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;

/**
 * 动态预填充阈值。
 *
 * <p>只根据背包里同种材料的实际减少速度计算，不参与任何“是否在范围内”的判断。
 * 消耗越快，阈值越高（最多 576），让一次预填充提前准备更多材料。</p>
 */
public final class PreSupplyDynamics
{
    private static final int MIN_THRESHOLD = 32;
    private static final int MAX_THRESHOLD = 576;
    private static final int BUFFER_TICKS = 70;

    private static long lastTick = -1L;
    private static int lastTotal = -1;
    private static double consumedPerTick;
    private static int threshold = MIN_THRESHOLD;

    private PreSupplyDynamics()
    {
    }

    public static int effectiveThreshold(int total)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.level == null)
        {
            return threshold;
        }

        long now = minecraft.level.getGameTime();

        if (lastTick >= 0L && now > lastTick && lastTotal >= 0)
        {
            long deltaTicks = now - lastTick;
            int consumed = lastTotal - total;

            if (consumed > 0 && consumed <= 64)
            {
                double sample = consumed / (double) deltaTicks;
                consumedPerTick = consumedPerTick * 0.8D + sample * 0.2D;
            }
            else if (consumed == 0)
            {
                consumedPerTick *= Math.exp(-deltaTicks / 100.0D);
            }
        }

        lastTick = now;
        lastTotal = total;

        int wanted = (int) Math.round(consumedPerTick * BUFFER_TICKS) + MIN_THRESHOLD;
        wanted = clamp(wanted);

        if (wanted > threshold)
        {
            threshold += Math.max(2, (wanted - threshold + 1) / 2);
        }
        else if (wanted < threshold)
        {
            threshold -= Math.max(1, (threshold - wanted + 7) / 8);
        }

        threshold = clamp(threshold);

        return threshold;
    }

    public static int currentThreshold()
    {
        return threshold;
    }

    private static int clamp(int value)
    {
        return Math.max(MIN_THRESHOLD, Math.min(MAX_THRESHOLD, value));
    }
}
