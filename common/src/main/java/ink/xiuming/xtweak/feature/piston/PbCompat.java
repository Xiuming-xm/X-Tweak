package ink.xiuming.xtweak.feature.piston;

import net.fabricmc.loader.api.FabricLoader;

public final class PbCompat
{
    public static final String LITEMATICA_MOD_ID = "litematica";

    private static final String LITEMATICA_PROBE_CLASS = "fi.dy.masa.litematica.data.DataManager";

    private static Boolean litematicaPresent;

    private PbCompat()
    {
    }

    public static boolean hasLitematica()
    {
        if (litematicaPresent == null)
        {
            litematicaPresent = isModLoaded(LITEMATICA_MOD_ID) && canLoad(LITEMATICA_PROBE_CLASS);
        }

        return litematicaPresent;
    }

    private static boolean isModLoaded(String modId)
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

    private static boolean canLoad(String className)
    {
        try
        {
            Class.forName(className, false, PbCompat.class.getClassLoader());

            return true;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }
}
