package ink.xiuming.xtweak.feature.debug;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class BlockHighlightTest
{
    private static final String LOG_TAG = "高亮测试";

    private static final int MAX_TARGETS_PER_DIMENSION = 4096;

    private static final Map<ResourceKey<Level>, LinkedHashSet<BlockPos>> TARGETS = new LinkedHashMap<>();

    private BlockHighlightTest()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.BLOCK_HIGHLIGHT_TEST.getBooleanValue();
    }

    public static void installHotkeyCallbacks()
    {
        PersonalConfig.BlockHighlightTest.CLEAR_ALL.getKeybind().setCallback((action, key) ->
        {
            int removed = clearAll();
            XtweakLog.info(LOG_TAG, "清空", "已清掉 {} 个高亮方块", removed);
            return true;
        });
    }

    public static boolean toggle(ResourceKey<Level> dimension, BlockPos pos)
    {
        if (isEnabled() == false || dimension == null || pos == null)
        {
            return false;
        }

        LinkedHashSet<BlockPos> targets = TARGETS.computeIfAbsent(dimension, key -> new LinkedHashSet<>());
        BlockPos immutable = pos.immutable();

        if (targets.remove(immutable))
        {
            return false;
        }

        while (targets.size() >= MAX_TARGETS_PER_DIMENSION)
        {
            targets.remove(targets.iterator().next());
        }

        targets.add(immutable);
        return true;
    }

    public static Set<BlockPos> targetsOf(ResourceKey<Level> dimension)
    {
        LinkedHashSet<BlockPos> targets = TARGETS.get(dimension);

        return targets == null ? Set.of() : targets;
    }

    public static int clearAll()
    {
        int removed = 0;

        for (LinkedHashSet<BlockPos> targets : TARGETS.values())
        {
            removed += targets.size();
        }

        TARGETS.clear();
        return removed;
    }
}
