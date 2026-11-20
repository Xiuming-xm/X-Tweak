package ink.xiuming.xtweak.feature.piston;

public final class PbRegionReaders
{
    public static final String LITEMATICA_READER_CLASS =
            "ink.xiuming.xtweak.feature.piston.PbLitematicaRegionReader";

    private PbRegionReaders()
    {
    }

    public static PbRegionSource load(String className)
    {
        if (className == null)
        {
            return null;
        }

        try
        {
            Class<?> clazz = Class.forName(className, true, PbRegionReaders.class.getClassLoader());
            Object instance = clazz.getDeclaredConstructor().newInstance();

            return instance instanceof PbRegionSource source ? source : null;
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }
}
