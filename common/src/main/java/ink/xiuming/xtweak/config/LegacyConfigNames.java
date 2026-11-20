package ink.xiuming.xtweak.config;

import java.util.Map;

/** 旧版本配置键名到新键名的映射；读取旧 xtweak.json 时自动迁移。 */
public final class LegacyConfigNames
{
    private static final Map<String, String> RENAMES = Map.ofEntries(
            Map.entry("malilibSmoothScroll", "malilibTweaks"),
            Map.entry("cameraDistance", "cameraTweaks"),
            Map.entry("ladderAutoHang", "climbTweaks"),
            Map.entry("optionsKeepUnknown", "optionsMemory"),
            Map.entry("quickPack", "packIndexCache"),
            Map.entry("lazyDfu", "startupOptimization"),
            Map.entry("axolotlVariants", "axolotlBucketFix"),
            Map.entry("survivalToolModes", "survivalProjectionTools"),
            Map.entry("centeredCrosshair", "crosshairPixelFix"));

    private LegacyConfigNames()
    {
    }

    public static String resolve(String name)
    {
        if (name == null)
        {
            return null;
        }

        return RENAMES.getOrDefault(name, name);
    }

    public static boolean isRenamed(String name)
    {
        return name != null && RENAMES.containsKey(name);
    }
}
