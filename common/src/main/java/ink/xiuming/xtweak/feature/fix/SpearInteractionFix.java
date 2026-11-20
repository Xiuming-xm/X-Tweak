package ink.xiuming.xtweak.feature.fix;

import ink.xiuming.xtweak.config.XTweakConfigs;

public final class SpearInteractionFix
{
    private SpearInteractionFix()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.SPEAR_INTERACTION_FIX.getBooleanValue();
    }
}