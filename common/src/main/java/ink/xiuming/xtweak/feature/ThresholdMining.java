package ink.xiuming.xtweak.feature;

import fi.dy.masa.malilib.config.options.ConfigInteger;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.PbGameModeAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

public final class ThresholdMining
{
    private static final String LOG_TAG = "阈值挖掘";

    public static final float SERVER_STOP_THRESHOLD = 0.7F;


    public static final ConfigInteger THRESHOLD_PERCENT = new ConfigInteger(
            "thresholdMiningPercent", 70, 70, 100,
            "")
            .apply("xtweak.config");

    public static boolean isEnabled()
    {
        try
        {
            return XTweakConfigs.Features.THRESHOLD_MINING.getBooleanValue();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return false;
        }
    }

    public static float threshold()
    {
        try
        {
            int percent = Math.max(70, Math.min(100, THRESHOLD_PERCENT.getIntegerValue()));

            return percent / 100.0F;
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return SERVER_STOP_THRESHOLD;
        }
    }


    private static BlockPos trackedPos;
    private static long startTicks;
    private static float progressPerTick;
    private static long ticks;

    public static void onClientTick()
    {
        ++ticks;

        if (isEnabled() == false)
        {
            reset();

            return;
        }

        if (SelfActionGuard.isOwned())
        {
            reset();

            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        MultiPlayerGameMode gameMode = minecraft == null ? null : minecraft.gameMode;
        ClientLevel level = minecraft == null ? null : minecraft.level;

        if (player == null || gameMode == null || level == null)
        {
            reset();

            return;
        }

        if (player.isCreative())
        {
            reset();

            return;
        }

        PbGameModeAccessor access = accessOf(gameMode);

        if (access == null)
        {
            reset();

            return;
        }

        float progress;
        BlockPos destroyingPos;
        boolean destroying;

        try
        {
            progress = access.getDestroyProgress();
            destroyingPos = access.getDestroyBlockPos();
            destroying = access.isDestroyingBlock();
        }
        catch (RuntimeException | LinkageError e)
        {
            reset();

            return;
        }

        if (destroying == false || destroyingPos == null)
        {
            reset();

            return;
        }

        BlockPos pos = destroyingPos.immutable();

        if (trackedPos == null || trackedPos.equals(pos) == false)
        {
            trackedPos = pos;
            startTicks = ticks;

            progressPerTick = progress > 0.0F ? progress : 0.0F;

            return;
        }

        long elapsed = ticks - startTicks;

        if (elapsed > 0 && progress > 0.0F)
        {
            progressPerTick = progress / (float) elapsed;
        }

        float threshold = threshold();

        if (progress < threshold)
        {
            return;
        }

        if (serverProgressReady(elapsed) == false)
        {
            return;
        }

        if (progress >= 1.0F)
        {
            return;
        }

        try
        {
            access.setDestroyProgress(1.0F);

            XtweakLog.debug(LOG_TAG, "提前收尾",
                    "方块={} 客户端进度={} 阈值={} 服务端估算已就绪 ⇒ 写满收尾",
                    pos.toShortString(),
                    String.format(java.util.Locale.ROOT, "%.2f", progress),
                    String.format(java.util.Locale.ROOT, "%.2f", threshold));
        }
        catch (RuntimeException | LinkageError ignored)
        {
        }
    }

    private static boolean serverProgressReady(long elapsedTicks)
    {
        if (progressPerTick <= 0.0F)
        {
            return false;
        }

        float theoretical = progressPerTick * (elapsedTicks + 1.0F);

        return theoretical >= SERVER_STOP_THRESHOLD + 0.05F;
    }

    private static PbGameModeAccessor accessOf(MultiPlayerGameMode gameMode)
    {
        try
        {
            return (PbGameModeAccessor) (Object) gameMode;
        }
        catch (ClassCastException e)
        {
            return null;
        }
    }

    private static void reset()
    {
        trackedPos = null;
        startTicks = 0L;
        progressPerTick = 0.0F;
    }

    private ThresholdMining()
    {
    }

}
