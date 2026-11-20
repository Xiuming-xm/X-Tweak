package ink.xiuming.xtweak.feature.debug;

import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ConfigGate;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;

public final class StackDeobfuscator
{
    private static final String FEATURE_ID = "stackDeobfuscator";
    private static final String LOG_TAG = "堆栈去混淆器";

    private static final Pattern CLASS_TOKEN = Pattern.compile(
            "net\\.minecraft\\.class_\\d+(?:\\$[A-Za-z0-9_]+)*");

    private static final Pattern METHOD_TOKEN = Pattern.compile(
            "(net\\.minecraft\\.class_\\d+(?:\\$[A-Za-z0-9_]+)*)\\.(method_\\d+)");

    private static final Map<String, String> CLASS_CACHE = new ConcurrentHashMap<>();

    private static final Map<String, Map<String, String>> METHOD_CACHE = new ConcurrentHashMap<>();

    private static boolean loggedActive;

    private StackDeobfuscator()
    {
    }

    public static boolean isEnabled()
    {
        // 启动早期崩溃时配置还没加载，此时如果直接返回 false，
        // 崩溃报告里的 class_xxx 就永远不会被还原。默认按开启处理，
        // 配置真正加载后再尊重用户的开关。
        if (ConfigGate.isConfigReady() == false)
        {
            return true;
        }

        return XTweakConfigs.Features.STACK_DEOBFUSCATOR.getBooleanValue();
    }

    public static String deobfuscate(String report)
    {
        if (isEnabled() == false || report == null || report.isEmpty())
        {
            return report;
        }

        MappingResolver resolver = resolver();

        if (resolver == null || "named".equals(resolver.getCurrentRuntimeNamespace()))
        {
            return report;
        }

        // 启动早期崩溃时配置/日志系统还没初始化，绝不能在这里调用 XtweakLog：
        // 那会提前触发 PersonalConfig 的静态初始化，进而访问尚未 bootstrap 的 registry。
        // 此时只做纯文本映射，不记录日志、不走 FeatureGuard。
        if (ConfigGate.isConfigReady() == false)
        {
            try
            {
                return replaceClassTokens(replaceMethodTokens(report, resolver), resolver);
            }
            catch (Throwable ignored)
            {
                return report;
            }
        }

        return FeatureGuard.call(FEATURE_ID, "还原堆栈名字", () ->
        {
            if (loggedActive == false)
            {
                loggedActive = true;
                XtweakLog.info(LOG_TAG, "生效",
                        "崩溃报告里的 class_xxx / method_xxx 将还原成可读名字");
            }

            String withMethods = replaceMethodTokens(report, resolver);
            return replaceClassTokens(withMethods, resolver);
        }, report);
    }

    private static String replaceMethodTokens(String text, MappingResolver resolver)
    {
        Matcher matcher = METHOD_TOKEN.matcher(text);

        if (matcher.find() == false)
        {
            return text;
        }

        StringBuilder out = new StringBuilder(text.length() + 64);

        do
        {
            String owner = matcher.group(1);
            String method = matcher.group(2);
            String namedOwner = mapClass(owner, resolver);
            String namedMethod = mapMethod(owner, method, resolver);

            matcher.appendReplacement(out,
                    Matcher.quoteReplacement(namedOwner + "." + namedMethod));
        }
        while (matcher.find());

        matcher.appendTail(out);
        return out.toString();
    }

    private static String replaceClassTokens(String text, MappingResolver resolver)
    {
        Matcher matcher = CLASS_TOKEN.matcher(text);

        if (matcher.find() == false)
        {
            return text;
        }

        StringBuilder out = new StringBuilder(text.length() + 64);

        do
        {
            String owner = matcher.group();
            matcher.appendReplacement(out,
                    Matcher.quoteReplacement(mapClass(owner, resolver)));
        }
        while (matcher.find());

        matcher.appendTail(out);
        return out.toString();
    }

    private static String mapClass(String owner, MappingResolver resolver)
    {
        String cached = CLASS_CACHE.get(owner);

        if (cached != null)
        {
            return cached;
        }

        String mapped;

        try
        {
            mapped = resolver.mapClassName("named", owner);
        }
        catch (Throwable ignored)
        {
            mapped = owner;
        }

        if (mapped == null || mapped.isBlank())
        {
            mapped = owner;
        }

        CLASS_CACHE.put(owner, mapped);
        return mapped;
    }

    private static String mapMethod(String owner, String method, MappingResolver resolver)
    {
        Map<String, String> methods = METHOD_CACHE.computeIfAbsent(owner,
                key -> buildMethodMap(key, resolver));

        return methods.getOrDefault(method, method);
    }

    private static Map<String, String> buildMethodMap(String owner, MappingResolver resolver)
    {
        Map<String, String> out = new ConcurrentHashMap<>();

        try
        {
            Class<?> clazz = Class.forName(owner, false, StackDeobfuscator.class.getClassLoader());

            for (Method method : clazz.getDeclaredMethods())
            {
                try
                {
                    String descriptor = MethodType.methodType(
                            method.getReturnType(), method.getParameterTypes()).descriptorString();

                    String named = resolver.mapMethodName("named", owner, method.getName(), descriptor);

                    if (named != null && named.isBlank() == false && named.equals(method.getName()) == false)
                    {
                        out.putIfAbsent(method.getName(), named);
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        return out;
    }

    private static MappingResolver resolver()
    {
        try
        {
            return FabricLoader.getInstance().getMappingResolver();
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }
}
