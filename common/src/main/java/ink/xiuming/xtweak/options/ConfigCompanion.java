package ink.xiuming.xtweak.options;

import java.util.IdentityHashMap;
import java.util.Map;

import fi.dy.masa.malilib.config.IConfigBase;

public final class ConfigCompanion
{
    private static final Map<IConfigBase, IConfigBase> MODE_TO_VALUE = new IdentityHashMap<>();

    private static final Map<IConfigBase, IConfigBase> VALUE_TO_MODE = new IdentityHashMap<>();

    private ConfigCompanion()
    {
    }

    public static void register(IConfigBase mode, IConfigBase value)
    {
        if (mode == null || value == null || mode == value)
        {
            return;
        }

        MODE_TO_VALUE.put(mode, value);
        VALUE_TO_MODE.put(value, mode);
    }

    public static IConfigBase valueOf(IConfigBase mode)
    {
        return mode == null ? null : MODE_TO_VALUE.get(mode);
    }

    public static boolean isCompanion(IConfigBase config)
    {
        return config != null && VALUE_TO_MODE.containsKey(config);
    }
}
