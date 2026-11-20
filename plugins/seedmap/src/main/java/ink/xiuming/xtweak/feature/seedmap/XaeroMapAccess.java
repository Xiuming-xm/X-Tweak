package ink.xiuming.xtweak.feature.seedmap;

import java.lang.reflect.Field;

import net.minecraft.client.Minecraft;

import ink.xiuming.xtweak.feature.XtweakLog;

public final class XaeroMapAccess
{
    private static final String LOG_TAG = SeedMapFeature.LOG_TAG;

    private static boolean resolved;

    private static Field cameraXField;
    private static Field cameraZField;
    private static Field scaleField;

    private static Field screenScaleField;

    private XaeroMapAccess()
    {
    }

    public record View(double cameraX, double cameraZ, double scale, double screenScale)
    {
        public double guiScalePerBlock()
        {
            if (this.screenScale > 0 && Double.isFinite(this.screenScale))
            {
                return this.scale / this.screenScale;
            }

            return this.scale;
        }
    }

    public static View view(Object map)
    {
        if (map == null)
        {
            return null;
        }

        if (resolved == false)
        {
            resolve(map.getClass());
        }

        if (cameraXField == null || cameraZField == null || scaleField == null)
        {
            return null;
        }

        try
        {
            return new View(
                    cameraXField.getDouble(map),
                    cameraZField.getDouble(map),
                    scaleField.getDouble(map),
                    screenScale(map));
        }
        catch (Throwable throwable)
        {
            return null;
        }
    }

    private static double screenScale(Object map)
    {
        if (screenScaleField != null)
        {
            try
            {
                double value = screenScaleField.getDouble(map);

                if (value > 0 && Double.isFinite(value))
                {
                    return value;
                }
            }
            catch (Throwable ignored)
            {
            }
        }

        try
        {
            Minecraft client = Minecraft.getInstance();

            if (client != null && client.getWindow() != null)
            {
                return Math.max(1, client.getWindow().getGuiScale());
            }
        }
        catch (Throwable ignored)
        {
        }

        return 1.0D;
    }

    private static synchronized void resolve(Class<?> type)
    {
        if (resolved)
        {
            return;
        }

        resolved = true;

        cameraXField = find(type, "cameraX");
        cameraZField = find(type, "cameraZ");
        scaleField = find(type, "scale");
        screenScaleField = find(type, "screenScale");

        if (cameraXField == null || cameraZField == null || scaleField == null)
        {
            XtweakLog.warn(LOG_TAG, "读取地图",
                    "读不到 Xaero 地图的镜头字段（cameraX={} cameraZ={} scale={}）—— "
                            + "Xaero 世界地图可能换了版本，种子地图叠加层将不显示",
                    cameraXField != null, cameraZField != null, scaleField != null);
        }
        else if (screenScaleField == null)
        {
            XtweakLog.warn(LOG_TAG, "读取地图",
                    "读不到 Xaero 地图的 screenScale 字段，改用窗口的 GUI 缩放顶替 —— "
                            + "如果叠加层和地图有轻微错位，原因就在这里");
        }
    }

    private static Field find(Class<?> type, String name)
    {
        for (Class<?> current = type; current != null; current = current.getSuperclass())
        {
            try
            {
                Field field = current.getDeclaredField(name);

                if (field.getType() != double.class)
                {
                    return null;
                }

                field.setAccessible(true);

                return field;
            }
            catch (NoSuchFieldException ignored)
            {
            }
            catch (Throwable ignored)
            {
                return null;
            }
        }

        return null;
    }
}
