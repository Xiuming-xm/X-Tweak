package ink.xiuming.xtweak.feature.debug;

import ink.xiuming.xtweak.config.XTweakConfigs;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;

/**
 * Mixin 自检（调试项）：只依赖类加载器、Gson 和 Mixin 自身，不依赖 Minecraft 版本。
 *
 * <p>检查内容：
 * <ul>
 *   <li>fabric.mod.json 里登记的每个 Mixin 配置能否读到；</li>
 *   <li>配置里列出的每个 Mixin 类文件是否存在；</li>
 *   <li>配置声明的 refmap 是否存在；</li>
 *   <li>（如果当前 Mixin 版本提供 getActiveConfigs）本模组的配置是否已注册。</li>
 * </ul>
 */
public final class MixinSelfCheck
{
    private static final String[] CONFIG_FILES = {
            "xtweak.mixins.json",
            "xtweak-common.mixins.json",
            "xtweak-modmenu.mixins.json",
            "xtweak-compat.mixins.json",
            "iteminstancing.mixins.json"
    };

    private static boolean ran;

    private MixinSelfCheck()
    {
    }

    public static void clientTick(Minecraft minecraft)
    {
        final boolean enabled = XTweakConfigs.Features.MIXIN_SELF_CHECK.getBooleanValue();

        if (enabled && ran == false)
        {
            ran = true;
            run(minecraft);
        }
        else if (enabled == false)
        {
            ran = false;
        }
    }

    public static List<String> run(Minecraft minecraft)
    {
        final List<String> issues = new ArrayList<>();
        final List<String> details = new ArrayList<>();

        for (String fileName : CONFIG_FILES)
        {
            final String text = readResource("/" + fileName);

            if (text == null)
            {
                issues.add("读不到 Mixin 配置 " + fileName);
                continue;
            }

            try
            {
                final JsonObject root = JsonParser.parseString(text).getAsJsonObject();
                final String pkg = root.has("package") ? root.get("package").getAsString() : "";
                int total = 0;

                for (String section : new String[]{"mixins", "client", "server"})
                {
                    if (root.has(section) == false || root.get(section).isJsonArray() == false)
                    {
                        continue;
                    }

                    final JsonArray entries = root.getAsJsonArray(section);

                    for (JsonElement element : entries)
                    {
                        final String entry = element.getAsString();
                        total++;
                        final String resource = "/" + (pkg + "." + entry).replace('.', '/') + ".class";

                        if (readResource(resource) == null)
                        {
                            issues.add(fileName + " -> " + entry + "：类文件缺失 " + resource);
                        }
                    }
                }

                final String refmap = root.has("refmap") ? root.get("refmap").getAsString() : null;

                if (refmap != null && readResource("/" + refmap) == null)
                {
                    issues.add(fileName + "：refmap 缺失 " + refmap);
                }

                details.add(fileName + "：" + total + " 个 Mixin"
                        + (refmap == null ? "（无 refmap）" : "，refmap=" + refmap));
            }
            catch (Throwable throwable)
            {
                issues.add(fileName + " 解析失败：" + throwable);
            }
        }

        final String active = activeConfigs();

        if (active != null)
        {
            details.add("Mixin 已注册配置：" + active);
        }

        if (issues.isEmpty())
        {
            XtweakLog.info("Mixin 自检", "通过", "{}", String.join(" | ", details));
        }
        else
        {
            XtweakLog.warn("Mixin 自检", "发现问题", "{}", String.join(" | ", issues));
        }

        return issues;
    }

    private static String activeConfigs()
    {
        try
        {
            final Class<?> envClass = Class.forName("org.spongepowered.asm.mixin.MixinEnvironment");
            final Object environment = envClass.getMethod("getCurrentEnvironment").invoke(null);

            for (Method method : envClass.getMethods())
            {
                if (method.getName().equals("getActiveConfigs") && method.getParameterCount() == 0)
                {
                    final Object value = method.invoke(environment);

                    if (value instanceof Collection<?> collection)
                    {
                        final List<String> names = new ArrayList<>();

                        for (Object entry : collection)
                        {
                            names.add(String.valueOf(entry));
                        }

                        return String.join(", ", names);
                    }

                    return String.valueOf(value);
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        return null;
    }

    private static String readResource(String path)
    {
        try (InputStream stream = MixinSelfCheck.class.getResourceAsStream(path))
        {
            if (stream == null)
            {
                return null;
            }

            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }
}
