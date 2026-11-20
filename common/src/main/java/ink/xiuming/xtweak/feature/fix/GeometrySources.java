package ink.xiuming.xtweak.feature.fix;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.renderer.rendertype.RenderType;

public final class GeometrySources
{
    public static final long RECENT_MILLIS = 10_000L;

    private static final Map<RenderType, Map<String, Long>> LAST_TIME = new IdentityHashMap<>();

    private static final Map<RenderType, Map<String, double[]>> LAST_POS = new IdentityHashMap<>();

    private GeometrySources()
    {
    }

    public static void mark(String feature, RenderType type)
    {
        if (feature == null || type == null)
        {
            return;
        }

        LAST_TIME.computeIfAbsent(type, key -> new LinkedHashMap<>())
                .put(feature, System.currentTimeMillis());
    }

    public static void markAt(String feature, RenderType type, double x, double y, double z)
    {
        mark(feature, type);

        if (feature == null || type == null)
        {
            return;
        }

        LAST_POS.computeIfAbsent(type, key -> new LinkedHashMap<>())
                .put(feature, new double[] { x, y, z });
    }

    public static Set<String> recentOf(RenderType type)
    {
        if (type == null)
        {
            return Set.of();
        }

        Map<String, Long> times = LAST_TIME.get(type);

        if (times == null || times.isEmpty())
        {
            return Set.of();
        }

        long now = System.currentTimeMillis();
        Set<String> out = new LinkedHashSet<>();

        for (Map.Entry<String, Long> entry : times.entrySet())
        {
            if (now - entry.getValue() <= RECENT_MILLIS)
            {
                out.add(entry.getKey());
            }
        }

        return Collections.unmodifiableSet(out);
    }

    public static String lastOf(RenderType type)
    {
        if (type == null)
        {
            return null;
        }

        Map<String, Long> times = LAST_TIME.get(type);

        if (times == null || times.isEmpty())
        {
            return null;
        }

        String best = null;
        long bestTime = Long.MIN_VALUE;

        for (Map.Entry<String, Long> entry : times.entrySet())
        {
            if (entry.getValue() >= bestTime)
            {
                bestTime = entry.getValue();
                best = entry.getKey();
            }
        }

        return best;
    }

    public static double[] lastPositionOf(RenderType type)
    {
        if (type == null)
        {
            return null;
        }

        Map<String, double[]> positions = LAST_POS.get(type);

        if (positions == null || positions.isEmpty())
        {
            return null;
        }

        String last = lastOf(type);

        if (last != null)
        {
            double[] pos = positions.get(last);

            if (pos != null)
            {
                return pos;
            }
        }

        return positions.values().iterator().next();
    }

    public static void clear()
    {
        LAST_TIME.clear();
        LAST_POS.clear();
    }
}
