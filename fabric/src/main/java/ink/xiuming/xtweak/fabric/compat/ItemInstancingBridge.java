package ink.xiuming.xtweak.fabric.compat;

import first.iteminstancing.ItemInstancing;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.DropStyleManager;
import ink.xiuming.xtweak.feature.XtweakLog;







public final class ItemInstancingBridge
{
    private static Boolean lastEnabled;

    private static boolean loggedState;

    private static boolean loggedFailure;

    private static int ticks;

    private ItemInstancingBridge()
    {
    }

    public static void onClientTick()
    {
        try
        {
            apply();
        }
        catch (Throwable throwable)
        {
            if (loggedFailure == false)
            {
                loggedFailure = true;
                XtweakLog.warn("物品实例化", "应用物品实例化开关", "失败，本次会话不再打印: {}", throwable.toString());
            }
        }
    }

    private static void apply()
    {
        final boolean feature = XTweakConfigs.Features.ITEM_INSTANCING.getBooleanValue();
        final boolean dropStyle = XTweakConfigs.Features.ITEM_ENTITY_STYLE.getBooleanValue();
        
        final boolean enabled = feature;

        if (lastEnabled == null || lastEnabled.booleanValue() != enabled)
        {
            ItemInstancing.CONFIG.enabled.set(enabled);
            lastEnabled = enabled;
            XtweakLog.info("物品实例化", "状态", "enabled={} (feature={} dropStyle={}) optimizeDroppedItems={} physicalDroppedItems={}",
                    enabled, feature, dropStyle, ItemInstancing.CONFIG.optimizeDroppedItems.get(),
                    ItemInstancing.CONFIG.physicalDroppedItems.get());
        }

        
        final boolean mergedMode = ink.xiuming.xtweak.feature.DropStyleManager.isMergedPhysicsMode();
        final boolean ownDrops = enabled && (dropStyle ? mergedMode : true);
        final boolean physicsDrops = ownDrops && mergedMode;

        ItemInstancing.CONFIG.optimizeDroppedItems.set(ownDrops);
        ItemInstancing.CONFIG.physicalDroppedItems.set(physicsDrops);
        ItemInstancing.CONFIG.skipVisibilityChecks.set(
                ink.xiuming.xtweak.config.PersonalConfig.ItemInstancingSettings.SKIP_VISIBILITY_CHECKS.getBooleanValue());
        ItemInstancing.CONFIG.cacheUpdateBudgetMs.set(
                ink.xiuming.xtweak.config.PersonalConfig.ItemInstancingSettings.CACHE_UPDATE_BUDGET_MS.getDoubleValue());
        DropStyleManager.setItemInstancingGpuPhysics(physicsDrops);

        if (loggedState == false)
        {
            loggedState = true;
            XtweakLog.info("物品实例化", "状态", "物品实例化优化为测试功能；开启掉落物形式时自动让位");
        }

        if (enabled && ++ticks % 600 == 0)
        {
            logStatistics();
        }
    }

    private static void logStatistics()
    {
        try
        {
            XtweakLog.info("物品实例化", "统计", "{} | generic: {} instances/{} draws (total {} / {})",
                    ItemInstancing.RENDERER.statistics(),
                    ItemInstancing.GENERIC.instances, ItemInstancing.GENERIC.drawCalls,
                    ItemInstancing.GENERIC.totalInstances, ItemInstancing.GENERIC.totalDraws);
        }
        catch (Throwable throwable)
        {
            XtweakLog.debug("物品实例化", "统计", "读取实例化统计失败: {}", throwable.toString());
        }
    }
}
