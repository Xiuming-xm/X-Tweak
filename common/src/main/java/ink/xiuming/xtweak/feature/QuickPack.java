package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;

/** 资源包索引缓存：给 FilePackResources 建一份 zip 条目索引，替代每次 listResources/getNamespaces 的全量枚举。默认关。 */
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
