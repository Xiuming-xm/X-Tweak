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

/**
 * 热加载插件的语言文件合并。
 *
 * <p>Fabric 模组插件的语言文件由资源包在启动时加载；热加载插件是运行期才出现的 jar，
 * 资源包扫描早已结束，所以它的 {@code assets/<命名空间>/lang/*.json} 不会自动生效，
 * 界面里会直接显示原始键名。这里把插件 jar 里的语言条目补进当前
 * {@link net.minecraft.client.resources.language.ClientLanguage} 的 {@code storage} 表，
 * 让 {@code Component.translatable} 能查到。</p>
 *
 * <p>资源重载会重建 {@code Language} 实例（之前的注入会丢），所以这里记住注入过的 jar，
 * 检测到实例变化后自动重新合并。</p>
 *
 * <p><b>为什么以前一条合并日志都没有：</b>原版的语言表是 {@code Map.copyOf()} 生成的
 * <b>不可变</b>表，{@code putIfAbsent} 会抛 {@code UnsupportedOperationException}，而那个异常
 * 被逐条的 {@code catch (Throwable)} 吞掉了，于是 merged 恒为 0，连日志都不会打。
 * 现在先探测可写性，不可写就把 {@code Language} 里那个 Map 字段替换成可变副本再合并。</p>
 */
public final class HotPluginLanguage
{
    private static final String TAG = "插件";
    private static final String PROBE_KEY = "__xtweak_language_probe__";
    private static final Queue<Pending> PENDING = new ConcurrentLinkedQueue<>();
    private static final Set<String> MERGED = ConcurrentHashMap.newKeySet();
    private static final List<Path> KNOWN = new CopyOnWriteArrayList<>();
    /** 每个插件 jar 上次合并进来的键：jar 热更新时先摘掉旧键，保证改名/改文案能立刻生效。 */
    private static final Map<String, java.util.Set<String>> KEYS_BY_JAR = new ConcurrentHashMap<>();
    private static volatile Object lastLanguage;
    private static volatile boolean storageUnavailable;
    private static volatile boolean writeFailureLogged;

    private HotPluginLanguage()
    {
    }

    /** 插件加载成功后调用：把 jar 排进"待合并语言文件"队列。 */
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

    /** 主线程 tick：语言实例准备好 / 资源重载后补合并。 */
    public static synchronized void tick()
    {
        Language language = currentLanguage();

        if (language != null && lastLanguage != null && lastLanguage != language)
        {
            // 资源重载换了 Language 实例，旧注入丢失：全部重新合并一次。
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

    /** 插件卸载 / jar 被删时调用：把该 jar 提供过的翻译键从当前语言表摘掉。 */
    public static synchronized void unload(Path jar)
    {
        if (jar == null)
        {
            return;
        }

        final java.util.Set<String> keys = KEYS_BY_JAR.remove(jarKey(jar));

        // 卸载后重新启用时必须允许再合并一次，否则 MERGED 里还留着记录，插件文本会退回显示英文键。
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

    /** 语言热更新后让已打开的配置界面重读名字 / 重建列表。 */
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
        // 插件里的中文是作者原文：当前语言没有对应文件时用中文兜底，避免退化成键名。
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

            // 当前语言优先；putIfAbsent 保证先到的键不会被兜底文件覆盖。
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

                // 已存在的键优先：插件不覆盖主模组 / 其它插件已经提供的翻译。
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

    /**
     * 找到当前 {@code Language} 实例里真正存翻译的 {@code Map} 字段。
     *
     * <p><b>不能按字段名找</b>：生产环境里 Minecraft 类被 remap 成 intermediary，
     * `storage` 这个字段在运行时叫 `field_xxxx`，反射按名字取必然失败（这就是上一版
     * "无法访问 ClientLanguage.storage" 的原因）。这里改成按类型找：取该类层级里
     * 唯一的非静态 {@code Map} 字段。</p>
     */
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

    /**
     * 拿到可写的语言表。原版用 {@code Map.copyOf()} 建表（不可变），这里检测到写不进去
     * 就换成 {@link LinkedHashMap} 副本并写回 {@code Language} 的字段（{@code Language}
     * 的查询方法每次读的都是该字段，所以替换后对整条翻译链路生效）。
     */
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
            // 预期：不可变表，走下面的副本替换。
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
