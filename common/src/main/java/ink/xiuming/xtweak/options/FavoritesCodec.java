package ink.xiuming.xtweak.options;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

public final class FavoritesCodec
{
    public static final char SEPARATOR = '=';

    private FavoritesCodec()
    {
    }

    public static String encode(String modId, String configName)
    {
        return modId + SEPARATOR + configName;
    }

    public static List<String[]> decode(Iterable<String> raw, String legacyModId)
    {
        List<String[]> entries = new ArrayList<>();

        if (raw == null)
        {
            return entries;
        }

        for (String entry : raw)
        {
            if (entry == null)
            {
                continue;
            }

            String value = entry.trim();

            if (value.isEmpty())
            {
                continue;
            }

            int index = value.indexOf(SEPARATOR);
            String modId = index < 0 ? legacyModId : value.substring(0, index);
            String configName = index < 0 ? value : value.substring(index + 1);

            if (modId == null || modId.isEmpty() || configName.isEmpty())
            {
                continue;
            }

            entries.add(new String[] { modId, configName });
        }

        return entries;
    }

    public static TreeSet<String> normalize(Iterable<String> raw, String legacyModId)
    {
        TreeSet<String> ids = new TreeSet<>();

        for (String[] entry : decode(raw, legacyModId))
        {
            ids.add(encode(entry[0], entry[1]));
        }

        return ids;
    }
}
