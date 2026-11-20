package ink.xiuming.xtweak.options;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import fi.dy.masa.malilib.config.IConfigBase;

public final class ConfigAvailability
{
    private static final Map<IConfigBase, BooleanSupplier> CONDITIONS = new IdentityHashMap<>();

    private static final Map<IConfigBase, Runnable> LOCK_ACTIONS = new IdentityHashMap<>();

    private ConfigAvailability()
    {
    }

    public static void register(IConfigBase config, BooleanSupplier available)
    {
        CONDITIONS.put(config, available);
    }

    public static void registerLock(IConfigBase config, Runnable lockAction)
    {
        LOCK_ACTIONS.put(config, lockAction);
    }

    public static boolean isAvailable(IConfigBase config)
    {
        if (config == null)
        {
            return true;
        }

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

    public static boolean isDisabled(IConfigBase config)
    {
        return isAvailable(config) == false;
    }

    public static void enforceLock(IConfigBase config)
    {
        if (config == null || isDisabled(config) == false)
        {
            return;
        }

        Runnable lockAction = LOCK_ACTIONS.get(config);

        if (lockAction == null)
        {
            return;
        }

        try
        {
            lockAction.run();
        }
        catch (Throwable ignored)
        {
        }
    }
}
