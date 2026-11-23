package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;


public final class QuickPack
{
    private QuickPack()
    {
    }

    public static boolean enabled()
    {
        return XTweakConfigs.Features.QUICK_PACK.getBooleanValue();
    }
}
