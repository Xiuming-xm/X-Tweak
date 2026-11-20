package ink.xiuming.xtweak.feature.litematica;

import ink.xiuming.xtweak.config.XTweakConfigs;

public final class SurvivalToolModes
{
    private SurvivalToolModes()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.SURVIVAL_TOOL_MODES.getBooleanValue();
    }
}
