package ink.xiuming.xtweak.options;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import fi.dy.masa.malilib.config.IConfigBase;

public final class ConfigVisibility
{
    private static final Map<IConfigBase, BooleanSupplier> CONDITIONS = new IdentityHashMap<>();

    private ConfigVisibility()
    {
    }

    public static void register(IConfigBase config, BooleanSupplier visible)
    {
        CONDITIONS.put(config, visible);
    }

    public static boolean isVisible(IConfigBase config)
    {
        BooleanSupplier condition = CONDITIONS.get(config);

        if (condition == null)
        {
            return true;
        }

        try
        {
            return condition.getAsBoolean();
        }
        catch (Throwable ignored)
        {
            return true;
        }
    }
}
