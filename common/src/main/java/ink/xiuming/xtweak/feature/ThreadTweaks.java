package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;





public final class ThreadTweaks
{
    private ThreadTweaks()
    {
    }

    public static boolean enabled()
    {
        return XTweakConfigs.Features.THREAD_TWEAK.getBooleanValue();
    }

    public static void applyMainThreadPriority()
    {
        if (enabled() == false)
        {
            return;
        }

        try
        {
            Thread.currentThread().setPriority(PersonalConfig.ThreadTweak.MAIN_PRIORITY.getIntegerValue());
        }
        catch (RuntimeException ignored)
        {
        }
    }

    public static void applyServerThreadPriority(Thread serverThread)
    {
        if (enabled() == false || serverThread == null)
        {
            return;
        }

        try
        {
            serverThread.setPriority(PersonalConfig.ThreadTweak.SERVER_PRIORITY.getIntegerValue());
        }
        catch (RuntimeException ignored)
        {
        }
    }

    
    public static void onClientInit()
    {
        applyMainThreadPriority();
        preloadCriticalClasses();

        if (enabled() && PersonalConfig.ThreadTweak.GC_AFTER_BOOTSTRAP.getBooleanValue())
        {
            System.gc();
        }
    }

    public static void onBootstrapStart()
    {
        if (enabled() == false)
        {
            return;
        }

        try
        {
            Thread.currentThread().setPriority(PersonalConfig.ThreadTweak.BOOTSTRAP_PRIORITY.getIntegerValue());
        }
        catch (RuntimeException ignored)
        {
        }
    }

    public static void onBootstrapEnd()
    {
        if (enabled())
        {
            try
            {
                Thread.currentThread().setPriority(PersonalConfig.ThreadTweak.BOOTSTRAP_PRIORITY.getIntegerValue());
            }
            catch (RuntimeException ignored)
            {
            }

            if (PersonalConfig.ThreadTweak.GC_AFTER_BOOTSTRAP.getBooleanValue())
            {
                System.gc();
            }
        }
    }

    public static void preloadCriticalClasses()
    {
        if (enabled() == false)
        {
            return;
        }

        try
        {
            Class.forName("com.google.gson.Gson");
            Class.forName("com.mojang.brigadier.CommandDispatcher");
        }
        catch (ClassNotFoundException ignored)
        {
        }
    }
}
