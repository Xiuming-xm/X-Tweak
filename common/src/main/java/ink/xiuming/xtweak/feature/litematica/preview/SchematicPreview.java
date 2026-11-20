package ink.xiuming.xtweak.feature.litematica.preview;

import java.util.Set;

import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.feature.litematica.preview.render.PreviewsCache;

/**
 * 投影预览入口（移植自 SchematicPreview 0.0.17, DimasKama）。
 * 与原模组的区别只有：平台事件改由 fabric 侧（XTweakFabric）转发，配置挂到 X-Tweak 的投影增强组里。
 */
public final class SchematicPreview
{
    public static final String MOD_ID = "schematicpreview";
    public static final Logger LOGGER = LoggerFactory.getLogger("X-Tweak/SchematicPreview");
    public static final PreviewsCache PREVIEWS_CACHE = new PreviewsCache();

    private static final Set<Runnable> tickables = new ObjectArraySet<>();
    private static boolean installed;

    private SchematicPreview()
    {
    }

    public static void init()
    {
        if (installed)
        {
            return;
        }

        installed = true;

        try
        {
            SchematicPreviewCache.loadOrCreate();
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn("投影预览", "初始化", "初始化失败，本次会话跳过: {}", throwable.toString());
        }
    }

    /** 由 fabric 侧的 ClientTickEvents 每 tick 调用。 */
    public static void onClientTick()
    {
        if (!installed)
        {
            return;
        }

        PREVIEWS_CACHE.tickClose();

        if (!tickables.isEmpty())
        {
            for (Runnable tick : tickables)
            {
                tick.run();
            }
        }
    }

    /** 由 fabric 侧的 ClientLifecycleEvents.CLIENT_STOPPING 调用。 */
    public static void onStopping()
    {
        if (installed)
        {
            SchematicPreviewCache.save();
        }
    }

    public static void addTickable(Runnable tickAction)
    {
        tickables.add(tickAction);
    }

    public static void removeTickable(Runnable tickAction)
    {
        tickables.remove(tickAction);
    }

    public static Identifier id(String path)
    {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
