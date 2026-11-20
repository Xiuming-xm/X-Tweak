package ink.xiuming.xtweak.feature.piston;

import java.util.List;

import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import ink.xiuming.xtweak.gui.list.ListConfigBase;
import ink.xiuming.xtweak.gui.list.ListEntryKind;

public final class PbSharedConfig
{
    public static final int DEFAULT_INSTANT_MINE_TICKS = 8;

    public static final int DEFAULT_CLEANUP_THRESHOLD = 70;

    public static final int DEFAULT_MINE_THRESHOLD = 70;
    public static final ListConfigBase WHITELIST = new ListConfigBase(
            "pistonForceBreakWhitelist",
            "白名单 —— 可破方块的 id 列表[默认：基岩、末地传送门框架、强化深板岩]；手动与自动共用同一份",
            ListEntryKind.BLOCK, ListConfigBase.ValueFormat.COMMA_STRING,
            List.of("minecraft:bedrock", "minecraft:end_portal_frame", "minecraft:reinforced_deepslate"))
            .apply("xtweak.config");

    public static final ConfigInteger THROTTLE_TICKS = new ConfigInteger(
            "pistonForceBreakThrottleTicks", 2, 2, 10,
            "")
            .apply("xtweak.config");

    public static final ConfigOptionList SIGNAL_SOURCE = new ConfigOptionList(
            "pistonForceBreakSignalSource", PbSignalSource.LEVER,
            "")
            .apply("xtweak.config");

    public static final ConfigInteger TORCH_MAX_MINE_TICKS = new ConfigInteger(
            "pistonForceBreakTorchMaxMineTicks", DEFAULT_INSTANT_MINE_TICKS, 2, 20,
            "")
            .apply("xtweak.config");

    public static final ConfigInteger MAX_RETRIES = new ConfigInteger(
            "pistonForceBreakMaxRetries", 3, 0, 10,
            "")
            .apply("xtweak.config");

    public static final ConfigBoolean FAST_SUPPORT = new ConfigBoolean(
            "pistonForceBreakFastSupport", false,
            "")
            .apply("xtweak.config");

    public static final ListConfigBase SUPPORT_BLOCKS = new ListConfigBase(
            "pistonForceBreakSupportBlocks",
            "附着方块白名单 —— 加速模式下按顺序挑第一个「背包有货且当前最好工具能秒破」的方块当拉杆支撑[默认粘液块]",
            ListEntryKind.BLOCK, ListConfigBase.ValueFormat.JSON_ARRAY,
            List.of("minecraft:slime_block"))
            .apply("xtweak.config");

    public static final ConfigBoolean CLEANUP_ACCELERATION = new ConfigBoolean(
            "pistonForceBreakCleanupAcceleration", true,
            "")
            .apply("xtweak.config");

    public static final ConfigInteger MINE_PROGRESS_THRESHOLD = new ConfigInteger(
            "pistonForceBreakMineProgressThreshold", 70, 70, 100,
            "")
            .apply("xtweak.config");

    public static final ConfigBoolean HIGHLIGHT = new ConfigBoolean(
            "pistonForceBreakHighlight", true,
            "")
            .apply("xtweak.config");

    public static int throttleTicks()
    {
        return Math.max(2, Math.min(10, THROTTLE_TICKS.getIntegerValue()));
    }

    public static float mineProgressThreshold()
    {
        if (CLEANUP_ACCELERATION.getBooleanValue() == false)
        {
            return 1.0F;
        }

        int percent;

        try
        {
            percent = Math.max(70, Math.min(100, MINE_PROGRESS_THRESHOLD.getIntegerValue()));
        }
        catch (RuntimeException | LinkageError ignored)
        {
            percent = DEFAULT_MINE_THRESHOLD;
        }

        return percent / 100.0F;
    }

    public static float cleanupProgressThreshold()
    {
        return mineProgressThreshold();
    }

    public static final float SERVER_STOP_THRESHOLD = 0.7F;

    private PbSharedConfig()
    {
    }
}
