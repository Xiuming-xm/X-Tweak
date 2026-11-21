package ink.xiuming.xtweak.feature.piston;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class PbRegionReaders
{
    public static final String LITEMATICA_READER_CLASS =
            "ink.xiuming.xtweak.feature.piston.PbLitematicaRegionReader";

    /** 读取器只依赖无状态构造；缓存实例，避免每次取选区都 Class.forName + newInstance。 */
    private static final Map<String, PbRegionSource> CACHE = new ConcurrentHashMap<>();

    private PbRegionReaders()
    {
    }

    public static PbRegionSource load(String className)
    {
        if (className == null)
        {
            return null;
        }

        PbRegionSource cached = CACHE.get(className);

        if (cached != null)
        {
            return cached;
        }

        PbRegionSource created = create(className);

        if (created != null)
        {
            CACHE.putIfAbsent(className, created);
        }

        return created;
    }

    private static PbRegionSource create(String className)
    {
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