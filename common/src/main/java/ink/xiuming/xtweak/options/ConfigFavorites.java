package ink.xiuming.xtweak.options;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigHandler;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.gui.IFavoritesScreen;
import net.minecraft.client.Minecraft;

public final class ConfigFavorites
{
    public static final String TOOLTIP_ADD = "xtweak.gui.button.favorite.set";

    public static final String TOOLTIP_REMOVE = "xtweak.gui.button.favorite.cancel";

    public static final String FILTER_ONLY = "xtweak.gui.button.favoritesFilter.only";
    public static final String FILTER_ALL = "xtweak.gui.button.favoritesFilter.all";

    private static volatile long revision;

    private static long refreshedRevision = -1L;

    static
    {
        ConfigLiveUpdate.addListener(ConfigFavorites::refreshOpenScreenIfFavoritesChanged);
    }

    private ConfigFavorites()
    {
    }

    public static boolean isEnabled()
    {
        try
        {
            return PersonalConfig.MalilibSmoothScroll.CONFIG_FAVORITES.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    public static boolean isOnlyFavorites()
    {
        return isEnabled() && PersonalConfig.ConfigFavorites.ONLY_FAVORITES.getBooleanValue();
    }

    public static void setOnlyFavorites(boolean onlyFavorites)
    {
        PersonalConfig.ConfigFavorites.ONLY_FAVORITES.setBooleanValue(onlyFavorites && isEnabled());

        revision++;
        ConfigLiveUpdate.markChanged();
        save();
    }

    public static boolean isFavorite(String modId, IConfigBase config)
    {
        return config != null && isFavorite(modId, config.getName());
    }

    public static boolean isFavorite(String modId, String configName)
    {
        if (modId == null || configName == null || configName.isEmpty())
        {
            return false;
        }

        for (String[] entry : readEntries())
        {
            if (modId.equals(entry[0]) && configName.equals(entry[1]))
            {
                return true;
            }
        }

        return false;
    }

    public static boolean toggle(String modId, IConfigBase config)
    {
        if (modId == null || config == null)
        {
            return false;
        }

        String configName = config.getName();
        TreeSet<String> ids = readEncodedIds();
        String key = FavoritesCodec.encode(modId, configName);

        boolean favorite;

        if (ids.remove(key))
        {
            favorite = false;

            if (config instanceof IConfigWithSettings group)
            {
                removeDescendants(ids, modId, group);
            }
        }
        else
        {
            ids.add(key);
            favorite = true;
        }

        write(ids);

        revision++;
        ConfigLiveUpdate.markChanged();
        save();

        return favorite;
    }

    public static List<String> getFavoriteIds(String modId)
    {
        TreeSet<String> names = new TreeSet<>();

        if (modId != null)
        {
            for (String[] entry : readEntries())
            {
                if (modId.equals(entry[0]))
                {
                    names.add(entry[1]);
                }
            }
        }

        return new ArrayList<>(names);
    }

    public static Map<String, Set<String>> getFavoritesByModId()
    {
        Map<String, Set<String>> map = new LinkedHashMap<>();

        for (String[] entry : readEntries())
        {
            map.computeIfAbsent(entry[0], key -> new TreeSet<>()).add(entry[1]);
        }

        return map;
    }


    private static List<String[]> readEntries()
    {
        return FavoritesCodec.decode(PersonalConfig.ConfigFavorites.FAVORITE_IDS.getStrings(), Reference.MOD_ID);
    }

    private static TreeSet<String> readEncodedIds()
    {
        return FavoritesCodec.normalize(PersonalConfig.ConfigFavorites.FAVORITE_IDS.getStrings(), Reference.MOD_ID);
    }

    private static void write(TreeSet<String> ids)
    {
        PersonalConfig.ConfigFavorites.FAVORITE_IDS.setStrings(new ArrayList<>(ids));
    }

    private static void removeDescendants(TreeSet<String> ids, String modId, IConfigWithSettings group)
    {
        for (IConfigBase child : group.getSubSettings())
        {
            if (child == null)
            {
                continue;
            }

            ids.remove(FavoritesCodec.encode(modId, child.getName()));

            if (child instanceof IConfigWithSettings nested)
            {
                removeDescendants(ids, modId, nested);
            }
        }
    }

    private static void save()
    {
        try
        {
            XTweakConfigHandler.saveNow();
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn("配置项收藏夹", "写入配置", "把收藏夹写进配置文件失败：{}", throwable.toString());
        }
    }


    private static void refreshOpenScreenIfFavoritesChanged()
    {
        if (revision == refreshedRevision)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && minecraft.screen instanceof IFavoritesScreen screen)
        {
            refreshedRevision = revision;
            screen.xtweak$refreshFavoritesList();
        }
    }
}
