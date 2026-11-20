package ink.xiuming.xtweak.feature.opt;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.options.ConfigAvailability;
import ink.xiuming.xtweak.options.ModRequirements;

public final class OptAvailability
{
    private static boolean installed;

    private OptAvailability()
    {
    }

    public static void install()
    {
        if (installed)
        {
            return;
        }

        installed = true;

        ConfigAvailability.register(PersonalConfig.ItemFrameOptimization.MODE,
                () -> XTweakConfigs.Features.ITEM_FRAME_OPTIMIZATION.getBooleanValue());
        ConfigAvailability.register(PersonalConfig.ItemFrameOptimization.HIDE_FIRE,
                () -> XTweakConfigs.Features.ITEM_FRAME_OPTIMIZATION.getBooleanValue());

        ConfigAvailability.register(XTweakConfigs.Features.OPT_MINI_HUD,
                () -> ModRequirements.isLoaded("minihud"));
        ConfigAvailability.register(XTweakConfigs.Features.ASYNC_LITEMATICA_LOAD,
                () -> ModRequirements.isLoaded("litematica"));
        ConfigAvailability.register(XTweakConfigs.Features.SHULKER_EXTRACT,
                () -> ModRequirements.isLoaded("quickshulker"));
        ConfigAvailability.register(XTweakConfigs.Features.LPCTOOLS_QUICK_SHULKER,
                () -> ModRequirements.areAllLoaded("lpctools", "quickshulker"));

        OptRuntimeTicker.register();
    }
}
