package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;

/** 全局取物设置：统一控制主背包 / 潜影盒两个取物来源。 */
public final class SupplySettings
{
    private SupplySettings()
    {
    }

    public static boolean globalEnabled()
    {
        return XTweakConfigs.Features.GLOBAL_SUPPLY.getBooleanValue();
    }

    public static boolean backpackEnabled()
    {
        return globalEnabled() && XTweakConfigs.Features.SEARCH_BACKPACK.getBooleanValue();
    }

    public static boolean shulkerEnabled()
    {
        return globalEnabled() && XTweakConfigs.Features.SHULKER_EXTRACT.getBooleanValue();
    }

    public static int shulkerPreSupplyThreshold()
    {
        return Math.max(1, Math.min(576, XTweakConfigs.Features.SHULKER_PRE_SUPPLY_THRESHOLD.getIntegerValue()));
    }

    public static boolean shulkerPreSupplyDynamic()
    {
        return XTweakConfigs.Features.SHULKER_PRE_SUPPLY_MODE.getOptionListValue()
                == ink.xiuming.xtweak.config.ConfigEnums.PreSupplyThresholdMode.DYNAMIC;
    }

    public static int effectiveShulkerPreSupplyThreshold(int total)
    {
        return shulkerPreSupplyDynamic()
                ? PreSupplyDynamics.effectiveThreshold(total)
                : shulkerPreSupplyThreshold();
    }

    public static boolean lpctoolsQuickShulkerEnabled()
    {
        return XTweakConfigs.Features.LPCTOOLS_QUICK_SHULKER.getBooleanValue()
                && shulkerEnabled()
                && ink.xiuming.xtweak.options.ModRequirements.areAllLoaded("lpctools", "quickshulker");
    }
}
