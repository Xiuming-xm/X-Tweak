package ink.xiuming.xtweak.feature.seedmap;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ink.xiuming.xtweak.feature.XtweakLog;
import net.fabricmc.loader.api.FabricLoader;

public final class SeedMapStore
{
    private static final String LOG_TAG = "种子地图";

    private static final String FILE_NAME = "xtweak-seedmap.json";

    private static final int FORMAT_VERSION = 1;

    private static final String KEY_VERSION = "version";
    private static final String KEY_SEEDS = "seeds";

    private static Map<String, Long> seeds;

    private SeedMapStore()
    {
    }


    public static synchronized Long get(SeedMapWorldKey key)
    {
        if (key == null)
        {
            return null;
        }

        ensureLoaded();

        return seeds.get(key.id());
    }

    public static synchronized boolean put(SeedMapWorldKey key, long seed)
    {
        if (key == null)
        {
            return false;
        }

        ensureLoaded();

        Long previous = seeds.put(key.id(), seed);

        if (previous != null && previous.longValue() == seed)
        {
            return false;
        }

        save();

        return true;
    }

    public static synchronized boolean remove(SeedMapWorldKey key)
    {
        if (key == null)
        {
            return false;
        }

        ensureLoaded();

        if (seeds.remove(key.id()) == null)
        {
            return false;
        }

        save();

        return true;
    }

    public static synchronized int size()
    {
        ensureLoaded();

        return seeds.size();
    }


    private static void ensureLoaded()
    {
        if (seeds != null)
        {
            return;
        }

        seeds = new LinkedHashMap<>();

        Path file = file();

        if (file == null || Files.isRegularFile(file) == false)
        {
            return;
        }

        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8))
        {
            JsonElement root = JsonParser.parseReader(reader);

            if (root == null || root.isJsonObject() == false)
            {
                return;
            }

            JsonElement element = root.getAsJsonObject().get(KEY_SEEDS);

            if (element == null || element.isJsonObject() == false)
            {
                return;
            }

            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet())
            {
                try
                {
                    seeds.put(entry.getKey(), entry.getValue().getAsLong());
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_TAG, "读取种子记忆",
                    "读不了 {}（按空表处理）：{}", file, throwable.toString());
            seeds.clear();
        }
    }

    private static void save()
    {
        Path file = file();

        if (file == null)
        {
            return;
        }

        JsonObject root = new JsonObject();
        root.addProperty(KEY_VERSION, FORMAT_VERSION);

        JsonObject body = new JsonObject();

        for (Map.Entry<String, Long> entry : seeds.entrySet())
        {
            body.addProperty(entry.getKey(), entry.getValue());
        }

        root.add(KEY_SEEDS, body);

        Path temp = file.resolveSibling(file.getFileName() + ".tmp");

        try
        {
            Files.createDirectories(file.getParent());

            String json = new GsonBuilder().setPrettyPrinting().create().toJson(root);

            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8))
            {
                writer.write(json);
            }

            try
            {
                Files.move(temp, file,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (AtomicMoveNotSupportedException ignored)
            {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_TAG, "保存种子记忆",
                    "写不了 {}（本次改动只在内存里生效）：{}", file, throwable.toString());

            try
            {
                Files.deleteIfExists(temp);
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    private static Path file()
    {
        try
        {
            return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }
}
