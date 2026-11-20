package ink.xiuming.xtweak.feature.opt;

import ink.xiuming.xtweak.config.XTweakConfigs;

public final class ForceJoinGuard
{
    private ForceJoinGuard()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.FORCE_JOIN_SERVER.getBooleanValue();
    }
}
