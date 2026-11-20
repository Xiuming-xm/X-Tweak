package ink.xiuming.xtweak.plugin;

import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ink.xiuming.xtweak.api.PluginDescriptor;
import ink.xiuming.xtweak.api.PluginSource;
import ink.xiuming.xtweak.api.XtweakPlugin;
import ink.xiuming.xtweak.api.XtweakPlugins;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.plugin.mixin.HotMixinResult;
import ink.xiuming.xtweak.plugin.mixin.HotMixinSupport;

/**
 * 热加载通道（通道 B）：扫描 {@code config/xtweak/plugins/*.jar}，
 * 读取 jar 根目录的 {@code xtweak-plugin.json}，并用独立的 URLClassLoader 载入主类。
 *
 * <p>含 mixin 的 jar 会先交给 {@link HotMixinSupport} 尝试运行期注入：把 jar 挂到 Knot 类路径、
 * 注册 mixin 配置并立即 prepare。成功时插件照常加载，但只有"注入之后才首次加载"的目标类会织入；
 * 已加载的目标类会标记为"部分生效"，不会假装成功。注入失败则回退为拒绝加载并给出中文原因。</p>
 *
 * <p>类无法真正卸载：移除 jar 只会停止回调并关闭类加载器，类仍驻留到下次重启。</p>
 */
final class HotPluginLoader
{
    private static final String TAG = "插件";
    private static final String INVALID_ID_PREFIX = "invalid:";
    private static final String FABRIC_MOD_JSON = "fabric.mod.json";
    private static final String FABRIC_MIXINS_KEY = "mixins";
    private static final String MIXIN_CONFIG_SUFFIX = ".mixins.json";
    private static final String MIXIN_CHANNEL_ERROR =
            "该 jar 含 mixin 配置，运行期注入不可用；请把它放到 mods/ 目录作为 Fabric 插件，重启游戏后生效";
    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_-]+");

    private HotPluginLoader()
    {
    }

    /** 扫描目录，返回全部候选；描述符读不出来的 jar 也会返回一条带 error 的候选。 */
    static List<PluginCandidate> scan(Path directory)
    {
        List<PluginCandidate> candidates = new ArrayList<>();

        if (directory == null)
        {
            return candidates;
        }

        List<Path> jars = new ArrayList<>();

        try (Stream<Path> stream = Files.list(directory))
        {
            stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted(Comparator.comparing((Path path) -> path.getFileName().toString()))
                    .forEach(jars::add);
        }
        catch (Throwable throwable)
        {
            XtweakLog.error(TAG, "扫描热加载插件", "扫描插件目录 {} 失败：{}", directory, String.valueOf(throwable));
            return candidates;
        }

        for (Path jar : jars)
        {
            // 必须先确认是本 mod 的热加载插件，再碰 mixin：插件目录里可能被误放普通 mod 的 jar，
            // 那些 jar 的 mixin 配置绝不能注入到当前游戏里（配置里的目标类/父模组都不存在）。
            PluginDescriptor descriptor;

            try
            {
                descriptor = readDescriptor(jar);
            }
            catch (Throwable throwable)
            {
                candidates.add(new PluginCandidate(fallbackDescriptor(jar), PluginSource.HOT_FOLDER, jar,
                        "描述符非法：" + describe(throwable), null));
                continue;
            }

            if (containsMixinConfiguration(jar))
            {
                // 含 mixin 的 jar 不能静默丢配置，必须尝试运行期注入并明确报告结果。
                HotMixinResult mixinResult = HotMixinSupport.tryPrepare(jar);

                if (mixinResult.usable())
                {
                    String note = HotMixinSupport.statusNote(jar);

                    if (note != null)
                    {
                        XtweakLog.info(TAG, descriptor.id(), "插件 mixin 状态：{}", note);
                    }

                    candidates.add(new PluginCandidate(descriptor, PluginSource.HOT_FOLDER, jar, null, null));
                }
                else
                {
                    String reason = mixinResult.status() == HotMixinResult.Status.NOT_APPLICABLE
                            ? "该 jar 含 mixin 配置，但读不出 mixin 配置文件名，已拒绝静默加载；请把它放到 mods/ 目录重启生效"
                            : mixinResult.describe() + "；请把它放到 mods/ 目录作为 Fabric 插件，重启游戏后生效";
                    candidates.add(new PluginCandidate(descriptor, PluginSource.HOT_FOLDER, jar, reason, null));
                }

                continue;
            }

            candidates.add(new PluginCandidate(descriptor, PluginSource.HOT_FOLDER, jar, null, null));
        }

        return candidates;
    }

    static PluginDescriptor readDescriptor(Path jar) throws Exception
    {
        String text;

        try (ZipFile zip = new ZipFile(jar.toFile()))
        {
            ZipEntry entry = zip.getEntry(XtweakPlugins.DESCRIPTOR_FILE);

            if (entry == null)
            {
                throw new IllegalStateException("jar 根目录缺少 " + XtweakPlugins.DESCRIPTOR_FILE);
            }

            try (InputStream input = zip.getInputStream(entry))
            {
                text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
        }

        JsonElement root = JsonParser.parseString(text);

        if (root == null || root.isJsonObject() == false)
        {
            throw new IllegalStateException("描述符不是 JSON 对象");
        }

        JsonObject obj = root.getAsJsonObject();
        String id = string(obj, "id");

        if (id.isBlank())
        {
            throw new IllegalStateException("缺少必填字段 id");
        }

        if (ID_PATTERN.matcher(id).matches() == false)
        {
            throw new IllegalStateException("id [" + id + "] 非法（只允许小写字母 / 数字 / 下划线 / 短横线）");
        }

        String main = string(obj, "main");

        if (main.isBlank())
        {
            throw new IllegalStateException("缺少必填字段 main");
        }

        int apiVersion = apiVersion(obj, "apiVersion");

        return new PluginDescriptor(id, string(obj, "name"), string(obj, "version"),
                string(obj, "description"), strings(obj, "authors"), apiVersion, main,
                string(obj, "minXtweakVersion"), strings(obj, "requires"));
    }

    /** 热加载通道拒绝 mixin jar 时使用的统一错误文本。 */
    static String mixinChannelError()
    {
        return MIXIN_CHANNEL_ERROR;
    }

    /** 该 jar 最近一次 mixin 运行期注入结果；没尝试过 / 没有 mixin 时返回 null。 */
    static HotMixinResult mixinResult(Path jar)
    {
        return HotMixinSupport.lastResult(jar);
    }

    /** 对变化后的 jar 重新尝试运行期注入（只在上次注入失败时由热重载调用）。 */
    static boolean retryMixin(Path jar)
    {
        HotMixinResult result = HotMixinSupport.tryPrepare(jar);

        return result != null && result.usable();
    }

    /**
     * 判断 jar 是否"带 mixin 配置且当前不能热加载"：
     * <ul>
     *   <li>含 mixin 配置、但还没成功运行期注入（或注入失败）→ true，调用方应拒绝；</li>
     *   <li>含 mixin 配置、且 {@link HotMixinSupport#tryPrepare(Path)} 已成功 → false，
     *       允许按普通热加载插件加载（已加载的目标类不会织入，见 HotMixinSupport 的状态说明）；</li>
     *   <li>不含 mixin 配置 → false。</li>
     * </ul>
     *
     * <p>注意：这里刻意把"已注入"当成可热加载，因为插件管理器把它当"拒绝加载"的闸门；
     * jar 内容变化后身份（路径 + 大小 + mtime）改变，会重新变回 true，从而拒绝热重载
     * （mixin 配置无法安全替换，只能重启）。</p>
     */
    static boolean hasMixinConfiguration(Path jar)
    {
        return containsMixinConfiguration(jar) && HotMixinSupport.isPrepared(jar) == false;
    }

    /**
     * 原始检测：jar 是否携带 mixin 配置。
     * 根目录任意 {@code *.mixins.json}，或 {@code fabric.mod.json} 的 {@code mixins} 字段非空。
     * 读不出来时按"没有 mixin"返回，交给普通描述符路径报错。
     */
    private static boolean containsMixinConfiguration(Path jar)
    {
        try (ZipFile zip = new ZipFile(jar.toFile()))
        {
            Enumeration<? extends ZipEntry> entries = zip.entries();

            while (entries.hasMoreElements())
            {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName().replace('\\', '/');

                if (name.indexOf('/') < 0 && name.toLowerCase(Locale.ROOT).endsWith(MIXIN_CONFIG_SUFFIX))
                {
                    return true;
                }
            }

            ZipEntry fabricEntry = zip.getEntry(FABRIC_MOD_JSON);

            if (fabricEntry != null)
            {
                try (InputStream input = zip.getInputStream(fabricEntry))
                {
                    String text = new String(input.readAllBytes(), StandardCharsets.UTF_8);

                    return hasNonEmptyMixinsField(JsonParser.parseString(text));
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        return false;
    }

    private static boolean hasNonEmptyMixinsField(JsonElement root)
    {
        if (root == null || root.isJsonObject() == false)
        {
            return false;
        }

        JsonObject obj = root.getAsJsonObject();

        if (obj.has(FABRIC_MIXINS_KEY) == false)
        {
            return false;
        }

        JsonElement mixins = obj.get(FABRIC_MIXINS_KEY);

        if (mixins == null || mixins.isJsonNull())
        {
            return false;
        }

        if (mixins.isJsonArray())
        {
            return mixins.getAsJsonArray().size() > 0;
        }

        if (mixins.isJsonPrimitive())
        {
            return mixins.getAsJsonPrimitive().isString() && mixins.getAsString().isBlank() == false;
        }

        // 其他非空形态（对象等）也按"带 mixin"处理，不能静默丢配置。
        return true;
    }

    private static PluginDescriptor readDescriptorOrFallback(Path jar)
    {
        try
        {
            return readDescriptor(jar);
        }
        catch (Throwable ignored)
        {
            return fallbackDescriptor(jar);
        }
    }

    private static PluginDescriptor fallbackDescriptor(Path jar)
    {
        String fileName = jar.getFileName().toString();

        return new PluginDescriptor(INVALID_ID_PREFIX + fileName.toLowerCase(Locale.ROOT),
                fileName, "0.0.0", "", List.of(), 0, "", "", List.of());
    }

    static URLClassLoader createClassLoader(Path jar) throws Exception
    {
        return new URLClassLoader(new URL[] { jar.toUri().toURL() }, PluginManager.class.getClassLoader());
    }

    static XtweakPlugin instantiate(URLClassLoader loader, String mainClass) throws Exception
    {
        Class<?> type = Class.forName(mainClass, true, loader);

        if (XtweakPlugin.class.isAssignableFrom(type) == false)
        {
            throw new IllegalStateException("主类 " + mainClass + " 没有实现 " + XtweakPlugin.class.getName());
        }

        Constructor<?> constructor = type.getDeclaredConstructor();

        if (Modifier.isPublic(constructor.getModifiers()) == false)
        {
            throw new IllegalStateException("主类 " + mainClass + " 缺少 public 无参构造");
        }

        return (XtweakPlugin) constructor.newInstance();
    }

    private static String string(JsonObject obj, String key)
    {
        try
        {
            if (obj.has(key) && obj.get(key).isJsonPrimitive())
            {
                return obj.get(key).getAsString();
            }
        }
        catch (Throwable ignored)
        {
        }

        return "";
    }

    private static int apiVersion(JsonObject obj, String key) throws Exception
    {
        if (obj.has(key) == false || obj.get(key).isJsonPrimitive() == false)
        {
            throw new IllegalStateException("缺少必填字段 " + key);
        }

        try
        {
            return obj.get(key).getAsInt();
        }
        catch (Throwable throwable)
        {
            throw new IllegalStateException(key + " 不是整数");
        }
    }

    private static List<String> strings(JsonObject obj, String key)
    {
        List<String> values = new ArrayList<>();

        try
        {
            if (obj.has(key) && obj.get(key).isJsonArray())
            {
                JsonArray array = obj.getAsJsonArray(key);

                for (JsonElement element : array)
                {
                    if (element != null && element.isJsonPrimitive())
                    {
                        values.add(element.getAsString());
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        return values;
    }

    private static String describe(Throwable throwable)
    {
        if (throwable == null)
        {
            return "未知错误";
        }

        String message = XtweakLog.sanitize(throwable.getMessage());

        return (message == null || message.isBlank())
                ? throwable.getClass().getSimpleName()
                : throwable.getClass().getSimpleName() + ": " + message;
    }
}
