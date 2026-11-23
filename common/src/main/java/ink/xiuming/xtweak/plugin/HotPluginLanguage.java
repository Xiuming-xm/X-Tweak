package ink.xiuming.xtweak.plugin;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;

import ink.xiuming.xtweak.feature.XtweakLog;


















public final class HotPluginLanguage
{
    private static final String TAG = "插件";
    private static final String PROBE_KEY = "__xtweak_language_probe__";
    private static final Queue<Pending> PENDING = new ConcurrentLinkedQueue<>();
    private static final Set<String> MERGED = ConcurrentHashMap.newKeySet();
    private static final List<Path> KNOWN = new CopyOnWriteArrayList<>();
    
    private static final Map<String, java.util.Set<String>> KEYS_BY_JAR = new ConcurrentHashMap<>();
    private static volatile Object lastLanguage;
    private static volatile boolean storageUnavailable;
    private static volatile boolean writeFailureLogged;

    private HotPluginLanguage()
    {
    }

    
    public static void enqueue(Path jar)
    {
        if (jar == null)
        {
            return;
        }

        try
        {
            if (KNOWN.stream().noneMatch(path -> path.equals(jar)))
            {
                KNOWN.add(jar);
            }
        }
        catch (Throwable ignored)
        {
        }

        String identity = identity(jar);

        if (MERGED.contains(identity) || containsPending(identity))
        {
            return;
        }

        PENDING.add(new Pending(jar, identity));
        apply();
    }

    
    public static synchronized void tick()
    {
        Language language = currentLanguage();

        if (language != null && lastLanguage != null && lastLanguage != language)
        {
            
            MERGED.clear();

            for (Path jar : KNOWN)
            {
                String identity = identity(jar);

                if (containsPending(identity) == false)
                {
                    PENDING.add(new Pending(jar, identity));
                }
            }
        }

        apply();
    }

    private static synchronized void apply()
    {
        try
        {
            Minecraft minecraft = Minecraft.getInstance();
            Language language = currentLanguage();

            if (minecraft == null || language == null)
            {
                return;
            }

            if (PENDING.isEmpty())
            {
                lastLanguage = language;
                return;
            }

            Storage found = storageOf(language);

            if (found == null)
            {
                if (storageUnavailable == false)
                {
                    storageUnavailable = true;
                    XtweakLog.warn(TAG, "语言", "无法定位当前语言实例的翻译表，热加载插件的语言文件不会合并");
                }

                return;
            }

            Map<String, String> storage = writableStorage(language, found);

            if (storage == null)
            {
                return;
            }

            String locale = currentLocale(minecraft);
            int merged = 0;

            while (PENDING.isEmpty() == false)
            {
                Pending pending = PENDING.poll();

                if (pending == null)
                {
                    break;
                }

                merged += mergeJar(pending.jar(), locale, storage);
                MERGED.add(pending.identity());
            }

            lastLanguage = language;

            if (merged > 0)
            {
                XtweakLog.info(TAG, "语言", "已合并热加载插件的 {} 条语言条目（{}）", merged, locale);
                refreshOpenConfigGui();
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "语言", "合并热加载插件语言文件失败：{}",
                    String.valueOf(throwable));
        }
    }

    
    public static synchronized void unload(Path jar)
    {
        if (jar == null)
        {
            return;
        }

        final java.util.Set<String> keys = KEYS_BY_JAR.remove(jarKey(jar));

        
        MERGED.remove(identity(jar));
        PENDING.removeIf(pending -> pending.jar().equals(jar));

        if (keys == null || keys.isEmpty())
        {
            return;
        }

        final Language language = currentLanguage();
        final Storage found = language == null ? null : storageOf(language);

        if (found == null)
        {
            return;
        }

        final Map<String, String> storage = writableStorage(language, found);

        if (storage != null)
        {
            keys.forEach(storage::remove);
            XtweakLog.info(TAG, "语言", "已移除插件 {} 的 {} 条语言条目", jar.getFileName(), keys.size());
            refreshOpenConfigGui();
        }
    }

    
    private static void refreshOpenConfigGui()
    {
        try
        {
            final Minecraft minecraft = Minecraft.getInstance();

            if (minecraft != null && minecraft.screen instanceof ink.xiuming.xtweak.gui.XTweakConfigGui gui)
            {
                minecraft.execute(gui::refreshAfterLanguageChange);
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static String jarKey(Path jar)
    {
        return jar.toAbsolutePath().normalize().toString();
    }

    private static int mergeJar(Path jar, String locale, Map<String, String> storage)
    {
        int count = 0;
        final String key = jarKey(jar);
        final java.util.Set<String> oldKeys = KEYS_BY_JAR.remove(key);

        if (oldKeys != null)
        {
            oldKeys.forEach(storage::remove);
        }

        final java.util.Set<String> currentKeys = new HashSet<>();
        final String localeFile = locale.toLowerCase(Locale.ROOT) + ".json";
        
        final String fallbackFile = "zh_cn.json";

        try (ZipFile zip = new ZipFile(jar.toFile()))
        {
            final List<ZipEntry> preferred = new ArrayList<>();
            final List<ZipEntry> fallback = new ArrayList<>();
            Enumeration<? extends ZipEntry> entries = zip.entries();

            while (entries.hasMoreElements())
            {
                ZipEntry entry = entries.nextElement();

                if (entry.isDirectory())
                {
                    continue;
                }

                String name = entry.getName().replace('\\', '/').toLowerCase(Locale.ROOT);

                if (name.startsWith("assets/") == false || name.contains("/lang/") == false)
                {
                    continue;
                }

                String fileName = name.substring(name.lastIndexOf('/') + 1);

                if (fileName.equals(localeFile))
                {
                    preferred.add(entry);
                }
                else if (fileName.equals(fallbackFile))
                {
                    fallback.add(entry);
                }
            }

            
            for (ZipEntry entry : preferred)
            {
                count += mergeEntry(zip, entry, storage, currentKeys);
            }

            for (ZipEntry entry : fallback)
            {
                count += mergeEntry(zip, entry, storage, currentKeys);
            }

            KEYS_BY_JAR.put(key, currentKeys);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "语言", "读取 {} 的语言文件失败：{}", jar.getFileName(), String.valueOf(throwable));
        }

        return count;
    }

    private static int mergeEntry(ZipFile zip, ZipEntry entry, Map<String, String> storage,
            java.util.Set<String> currentKeys)
    {
        try (InputStream input = zip.getInputStream(entry))
        {
            String text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            JsonElement root = JsonParser.parseString(text);

            if (root == null || root.isJsonObject() == false)
            {
                return 0;
            }

            JsonObject object = root.getAsJsonObject();
            int count = 0;

            for (Map.Entry<String, JsonElement> element : object.entrySet())
            {
                if (element.getValue() == null || element.getValue().isJsonPrimitive() == false
                        || element.getValue().getAsJsonPrimitive().isString() == false)
                {
                    continue;
                }

                String key = element.getKey();

                if (key == null || key.isBlank())
                {
                    continue;
                }

                String value = element.getValue().getAsString();

                if (value == null)
                {
                    continue;
                }

                
                if (storage.putIfAbsent(key, value) == null)
                {
                    count++;
                    currentKeys.add(key);
                }
            }

            return count;
        }
        catch (Throwable throwable)
        {
            if (writeFailureLogged == false)
            {
                writeFailureLogged = true;
                XtweakLog.warn(TAG, "语言", "写入插件语言条目失败：{}", String.valueOf(throwable));
            }

            return 0;
        }
    }

    







    @SuppressWarnings("unchecked")
    private static Storage storageOf(Language language)
    {
        Class<?> type = language.getClass();
        int guard = 0;

        while (type != null && type != Object.class && guard++ < 16)
        {
            for (Field field : type.getDeclaredFields())
            {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers()))
                {
                    continue;
                }

                if (Map.class.isAssignableFrom(field.getType()) == false)
                {
                    continue;
                }

                try
                {
                    field.setAccessible(true);
                    Object value = field.get(language);

                    if (value instanceof Map<?, ?> map)
                    {
                        return new Storage((Map<String, String>) map, field);
                    }
                }
                catch (Throwable ignored)
                {
                }
            }

            type = type.getSuperclass();
        }

        return null;
    }

    




    private static Map<String, String> writableStorage(Language language, Storage storage)
    {
        final Map<String, String> map = storage.map();

        try
        {
            map.put(PROBE_KEY, "1");
            map.remove(PROBE_KEY);
            return map;
        }
        catch (UnsupportedOperationException ignored)
        {
            
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "语言", "语言表可写性探测失败：{}", String.valueOf(throwable));
            return null;
        }

        final Map<String, String> copy = new LinkedHashMap<>(map);

        try
        {
            final Field field = storage.field();
            field.setAccessible(true);
            field.set(language, copy);
            XtweakLog.info(TAG, "语言", "原版语言表不可变，已替换为可变副本（{} 条）", copy.size());
            return copy;
        }
        catch (Throwable throwable)
        {
            if (storageUnavailable == false)
            {
                storageUnavailable = true;
                XtweakLog.warn(TAG, "语言", "无法替换原版语言表，插件语言文件不会生效：{}",
                        String.valueOf(throwable));
            }

            return null;
        }
    }

    private static Language currentLanguage()
    {
        try
        {
            return Language.getInstance();
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static String currentLocale(Minecraft minecraft)
    {
        try
        {
            String selected = minecraft.getLanguageManager().getSelected();

            if (selected != null && selected.isBlank() == false)
            {
                return selected;
            }
        }
        catch (Throwable ignored)
        {
        }

        return "en_us";
    }

    private static boolean containsPending(String identity)
    {
        for (Pending pending : PENDING)
        {
            if (pending.identity().equals(identity))
            {
                return true;
            }
        }

        return false;
    }

    private static String identity(Path jar)
    {
        try
        {
            Path normalized = jar.toAbsolutePath().normalize();
            return normalized + "|" + Files.size(jar) + "|" + Files.getLastModifiedTime(jar).toMillis();
        }
        catch (Throwable ignored)
        {
            return jar.toAbsolutePath().normalize().toString();
        }
    }

    private record Pending(Path jar, String identity)
    {
    }

    private record Storage(Map<String, String> map, Field field)
    {
    }
}
