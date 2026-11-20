package ink.xiuming.xtweak.options;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;

public final class ModRequirements
{
    private static final java.util.Map<String, String> KNOWN_NAMES = java.util.Map.ofEntries(
            java.util.Map.entry("modmenu", "Mod Menu"),
            java.util.Map.entry("litematica", "Litematica"),
            java.util.Map.entry("malilib", "MaLiLib"),
            java.util.Map.entry("minihud", "MiniHUD"),
            java.util.Map.entry("itemscroller", "Item Scroller"),
            java.util.Map.entry("tweakeroo", "Tweakeroo"),
            java.util.Map.entry("sodium", "Sodium"),
            java.util.Map.entry("iris", "Iris Shaders"),
            java.util.Map.entry("fabric-api", "Fabric API"),
            java.util.Map.entry("servux", "Servux"),
            java.util.Map.entry("syncmatica", "Syncmatica"),
            java.util.Map.entry("xaeroworldmap", "Xaero's World Map"),
            java.util.Map.entry("xaerominimap", "Xaero's Minimap"),
            java.util.Map.entry("lpctools", "LPCTools"),
            java.util.Map.entry("quickshulker", "快捷潜影盒 QuickShulker"),
            java.util.Map.entry("litematica-printer", "投影打印机 Litematica Printer"),
            java.util.Map.entry("better-shulker-hud", "Better Shulker HUD"));

    private ModRequirements()
    {
    }

    public static boolean isLoaded(String modId)
    {
        try
        {
            return FabricLoader.getInstance().isModLoaded(modId);
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    public static boolean areAllLoaded(String... modIds)
    {
        if (modIds == null)
        {
            return true;
        }

        for (String modId : modIds)
        {
            if (isLoaded(modId) == false)
            {
                return false;
            }
        }

        return true;
    }

    public static boolean areAnyLoaded(String... modIds)
    {
        if (modIds == null)
        {
            return false;
        }

        for (String modId : modIds)
        {
            if (isLoaded(modId))
            {
                return true;
            }
        }

        return false;
    }

    public static java.util.List<String> getLoadedMods(String... modIds)
    {
        java.util.List<String> loaded = new ArrayList<>();

        if (modIds != null)
        {
            for (String modId : modIds)
            {
                if (isLoaded(modId))
                {
                    loaded.add(getDisplayName(modId));
                }
            }
        }

        return loaded;
    }

    public static String getDisplayName(String modId)
    {
        try
        {
            String name = FabricLoader.getInstance().getModContainer(modId)
                    .map(ModContainer::getMetadata)
                    .map(metadata -> metadata.getName())
                    .orElse(null);

            if (name != null && name.isEmpty() == false)
            {
                return name;
            }
        }
        catch (Throwable ignored)
        {
        }

        return KNOWN_NAMES.getOrDefault(modId, modId);
    }

    /** 读取模组声明的版本号；模组不存在或读取失败时返回 null。 */
    public static String getVersion(String modId)
    {
        try
        {
            return FabricLoader.getInstance().getModContainer(modId)
                    .map(ModContainer::getMetadata)
                    .map(metadata -> metadata.getVersion().getFriendlyString())
                    .orElse(null);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    /**
     * 判断模组版本是否至少达到要求。版本字符串按 Fabric Loader 的版本语义比较，
     * 例如 {@code 0.5.4}、{@code 1.3-beta.3+260517} 都可以直接写。
     */
    public static boolean isVersionAtLeast(String modId, String minVersion)
    {
        if (modId == null || minVersion == null || minVersion.isEmpty())
        {
            return true;
        }

        String current = getVersion(modId);

        if (current == null)
        {
            return false;
        }

        try
        {
            Version actualVersion = Version.parse(current);
            Version requiredVersion = Version.parse(minVersion);

            return actualVersion.compareTo(requiredVersion) >= 0;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    public static List<String> getMissingMods(String... modIds)
    {
        List<String> missing = new ArrayList<>();

        if (modIds != null)
        {
            for (String modId : modIds)
            {
                if (isLoaded(modId) == false)
                {
                    missing.add(getDisplayName(modId));
                }
            }
        }

        return missing;
    }

    public static String joinMissing(String... modIds)
    {
        return String.join("、", getMissingMods(modIds));
    }
}
