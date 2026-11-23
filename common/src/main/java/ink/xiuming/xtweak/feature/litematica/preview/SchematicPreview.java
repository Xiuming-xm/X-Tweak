package ink.xiuming.xtweak.feature.litematica.preview;

import java.util.Set;

import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.feature.litematica.preview.render.PreviewsCache;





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
