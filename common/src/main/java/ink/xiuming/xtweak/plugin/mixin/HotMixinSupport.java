package ink.xiuming.xtweak.plugin.mixin;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.loader.impl.launch.FabricLauncher;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigSource;
import org.spongepowered.asm.mixin.transformer.Config;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.service.IClassTracker;
import org.spongepowered.asm.service.IMixinService;
import org.spongepowered.asm.service.MixinService;

import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * 热加载插件（{@code config/xtweak/plugins/*.jar}）的运行期 mixin 注入——阶段 A：无 javaagent。
 *
 * <p>做法：把插件 jar 挂到 Knot 的类路径上（{@link FabricLauncher#addToClassPath(Path, String...)}，
 * 失败时回退反射 {@code KnotClassLoader.addUrlFwd(URL)}），让 Mixin 能看到 jar 里的
 * {@code *.mixins.json} 与 mixin 类；再用 Mixin 0.8.7 的公开入口
 * {@code Mixins.addConfiguration(name, source)} 注册配置；最后反射调用
 * {@code MixinProcessor.select(MixinEnvironment)} 让它立刻解析并准备（prepare）这份新配置。
 * 之后"首次加载"的目标类会正常织入。</p>
 *
 * <p><b>阶段 B</b>：对于"配置注册前就已经加载"的目标类，会尝试自 attach 一个内置的
 * 极小 javaagent（{@link HotMixinAgent}）拿到 {@code Instrumentation} 做 retransform。
 * 必须诚实说明 JVM 的硬限制：retransform 不允许新增/删除字段或方法，而 Mixin 的
 * {@code @Inject}/{@code @Redirect} 一般都要新增 handler 方法，因此普通 HotSpot 上这类
 * 补织入会失败（JBR 的 {@code -XX:+AllowEnhancedClassRedefinition} 才放开部分限制）。
 * 失败的类会以 {@link HotMixinResult.Status#PARTIAL} + "重启后生效" 明确报告，绝不假装成功。</p>
 */
public final class HotMixinSupport
{
    private static final String TAG = "插件";
    private static final String FABRIC_MOD_JSON = "fabric.mod.json";
    private static final String FABRIC_MIXINS_KEY = "mixins";
    private static final String MIXIN_CONFIG_SUFFIX = ".mixins.json";

    /** 同一 jar（路径 + 大小 + mtime）一次会话内只尝试注入一次，避免重复注册配置。 */
    private static final Map<String, HotMixinResult> PREPARED = new ConcurrentHashMap<>();

    private HotMixinSupport()
    {
    }

    /**
     * 尝试为一个热加载 jar 做运行期 mixin 注入。线程安全、幂等，任何异常都转成
     * {@link HotMixinResult.Status#FAILED}，绝不向上抛。
     */
    public static synchronized HotMixinResult tryPrepare(Path jar)
    {
        if (jar == null)
        {
            return HotMixinResult.failed("读取插件 jar", "jar 路径为 null");
        }

        if (Files.isRegularFile(jar) == false)
        {
            return HotMixinResult.failed("读取插件 jar", "不是普通文件：" + jar);
        }

        String identity = identity(jar);
        HotMixinResult cached = PREPARED.get(identity);

        if (cached != null)
        {
            return cached;
        }

        List<String> configNames = mixinConfigNames(jar);
        HotMixinResult result;

        if (configNames.isEmpty())
        {
            result = HotMixinResult.notApplicable();
        }
        else
        {
            try
            {
                result = doPrepare(jar, configNames);
            }
            catch (Throwable throwable)
            {
                result = HotMixinResult.failed("未预期异常", describe(throwable));
            }
        }

        PREPARED.put(identity, result);
        logResult(jar, result);
        return result;
    }

    /** 该 jar 是否已经在本次会话成功注入 mixin（含"部分生效"）。 */
    public static boolean isPrepared(Path jar)
    {
        HotMixinResult result = lastResult(jar);
        return result != null && result.usable();
    }

    /** 该 jar 最近一次注入结果；没尝试过返回 null。 */
    public static HotMixinResult lastResult(Path jar)
    {
        if (jar == null)
        {
            return null;
        }

        return PREPARED.get(identity(jar));
    }

    /** 插件管理器显示用的中文状态说明；不需要说明时返回 null。 */
    public static String statusNote(Path jar)
    {
        HotMixinResult result = lastResult(jar);

        if (result == null || result.status() == HotMixinResult.Status.NOT_APPLICABLE)
        {
            return null;
        }

        return result.describe();
    }

    /**
     * 扫描 jar 里的 mixin 配置文件名：
     * jar 根目录的任意 {@code *.mixins.json}，加上 {@code fabric.mod.json} 的 {@code mixins} 字段中
     * 确实存在于 jar 内的配置（允许子目录）。读不出来返回空列表。
     */
    public static List<String> mixinConfigNames(Path jar)
    {
        Set<String> names = new LinkedHashSet<>();

        if (jar == null || Files.isRegularFile(jar) == false)
        {
            return List.of();
        }

        try (ZipFile zip = new ZipFile(jar.toFile()))
        {
            Enumeration<? extends ZipEntry> entries = zip.entries();

            while (entries.hasMoreElements())
            {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName().replace('\\', '/');

                if (entry.isDirectory() == false && name.indexOf('/') < 0
                        && name.toLowerCase(Locale.ROOT).endsWith(MIXIN_CONFIG_SUFFIX))
                {
                    names.add(name);
                }
            }

            ZipEntry fabricEntry = zip.getEntry(FABRIC_MOD_JSON);

            if (fabricEntry != null)
            {
                String text;

                try (InputStream input = zip.getInputStream(fabricEntry))
                {
                    text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                }

                JsonElement root = JsonParser.parseString(text);

                if (root != null && root.isJsonObject())
                {
                    JsonElement mixins = root.getAsJsonObject().get(FABRIC_MIXINS_KEY);

                    if (mixins != null && mixins.isJsonArray())
                    {
                        for (JsonElement element : mixins.getAsJsonArray())
                        {
                            if (element == null || element.isJsonPrimitive() == false
                                    || element.getAsJsonPrimitive().isString() == false)
                            {
                                continue;
                            }

                            String candidate = element.getAsString().replace('\\', '/');

                            if (candidate.isBlank() == false && zip.getEntry(candidate) != null)
                            {
                                names.add(candidate);
                            }
                        }
                    }
                }
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "热点插件", "读取 {} 的 mixin 配置清单失败（按无 mixin 处理）：{}",
                    jar.getFileName(), describe(throwable));
            return List.of();
        }

        List<String> sorted = new ArrayList<>(names);
        Collections.sort(sorted);
        return sorted;
    }

    private static HotMixinResult doPrepare(Path jar, List<String> configNames)
    {
        MixinEnvironment environment;
        Object processor;
        IMixinTransformer transformer;

        try
        {
            environment = MixinRuntimeAccess.currentEnvironment();
            transformer = MixinRuntimeAccess.activeTransformer(environment);
            processor = MixinRuntimeAccess.processor(transformer);
        }
        catch (Throwable throwable)
        {
            return HotMixinResult.failed("检查 Mixin 运行期", describe(throwable));
        }

        // 已经生效过（重复扫描 / 同一配置换了文件名）：直接复用状态，绝不重复注册导致重复织入。
        Map<String, Set<String>> activeTargets = MixinRuntimeAccess.activeConfigTargets(processor);

        if (configNames.stream().allMatch(activeTargets::containsKey))
        {
            Set<String> targets = new LinkedHashSet<>();

            for (String configName : configNames)
            {
                targets.addAll(MixinRuntimeAccess.applicableTargets(processor, configName));
            }

            List<String> alreadyLoaded = loadedTargets(targets);
            List<String> alreadyRecovered = recoverLoadedTargets(alreadyLoaded, environment, transformer);
            alreadyLoaded.removeAll(alreadyRecovered);

            if (alreadyLoaded.isEmpty())
            {
                return new HotMixinResult(HotMixinResult.Status.ALREADY_APPLIED, configNames,
                        new ArrayList<>(targets), List.of(), null, "");
            }

            return new HotMixinResult(HotMixinResult.Status.PARTIAL, configNames,
                    new ArrayList<>(targets), alreadyLoaded, null,
                    "mixin 已在本次会话注入过，但仍有 " + alreadyLoaded.size()
                            + " 个目标类已加载且无法补织入（重启游戏后生效）：" + alreadyLoaded);
        }

        String step = "注入 Knot 类路径";

        try
        {
            injectClasspath(jar);
            step = "校验 mixin 配置资源可见性";
            verifyConfigResources(configNames);
            step = "校验 mixin 类可见性";
            verifyMixinClasses(jar, configNames);
        }
        catch (Throwable throwable)
        {
            return HotMixinResult.failed(step, describe(throwable));
        }

        step = "注册并逐个注入 mixin 配置";
        IMixinConfigSource source = source(jar);
        List<String> applied = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        List<String> skipReasons = new ArrayList<>();

        for (String configName : configNames)
        {
            if (activeTargets.containsKey(configName))
            {
                applied.add(configName);
                continue;
            }

            try
            {
                MixinRuntimeAccess.register(configName, source, environment);

                // MixinProcessor.applyMixins 是 synchronized(this)，同步 processor 可避开类转换线程的竞态。
                synchronized (processor)
                {
                    MixinRuntimeAccess.select(processor, environment);
                }

                if (MixinRuntimeAccess.activeConfigTargets(processor).containsKey(configName) == false)
                {
                    throw new IllegalStateException("配置未被 Mixin 选中（selector / 环境不匹配，或 required 前置未满足）");
                }

                // 注意：required=false 的配置在目标类"加载过早"时，Mixin 只记一条 error 就继续，
                // 配置照样算生效，但目标类上没有任何 mixin。必须用 hasMixinsFor 逐个目标核实。
                if (MixinRuntimeAccess.applicableTargets(processor, configName).isEmpty())
                {
                    throw new IllegalStateException("配置已注册，但没有任何可织入的 mixin"
                            + "（常见原因：目标类已加载、mixin 类加载失败、目标类名不匹配、父模组缺失）");
                }

                applied.add(configName);
            }
            catch (Throwable throwable)
            {
                // 单个配置失败（最常见：目标类在本会话已经加载）不能拖垮整个插件。
                String reason = describeConfigFailure(throwable);
                boolean recovered = false;

                if (isTargetAlreadyLoaded(throwable))
                {
                    // required=true 的配置会因"目标类已加载"整份被拒。先改成宽松模式重新 prepare：
                    // 未加载的目标照常织入，已加载的目标稍后由阶段 B 尝试 retransform。
                    Config config = MixinRuntimeAccess.findRegisteredConfig(configName);

                    if (config != null)
                    {
                        Boolean previous = MixinRuntimeAccess.forceOptional(config);

                        if (previous != null)
                        {
                            try
                            {
                                synchronized (processor)
                                {
                                    MixinRuntimeAccess.select(processor, environment);
                                }

                                recovered = MixinRuntimeAccess.activeConfigTargets(processor).containsKey(configName)
                                        && MixinRuntimeAccess.applicableTargets(processor, configName).isEmpty() == false;
                            }
                            catch (Throwable ignored)
                            {
                            }
                            finally
                            {
                                MixinRuntimeAccess.restoreRequired(config, previous);
                            }
                        }
                    }
                }

                if (recovered)
                {
                    applied.add(configName);
                    XtweakLog.info(TAG, jar.getFileName().toString(),
                            "mixin 配置 {} 有目标类已加载：已按宽松模式注册（其余目标照常织入，已加载目标见下方状态）", configName);
                }
                else
                {
                    // 只回滚这一份配置，继续尝试下一个配置。
                    MixinRuntimeAccess.rollback(processor, environment, List.of(configName));
                    skipped.add(configName);
                    skipReasons.add(reason);
                    XtweakLog.warn(TAG, jar.getFileName().toString(), "mixin 配置 {} 未生效：{}", configName, reason);
                }
            }
        }

        if (applied.isEmpty())
        {
            return HotMixinResult.failed(step,
                    "没有任何 mixin 配置能生效：" + joinConfigReasons(skipped, skipReasons));
        }

        Set<String> targets = new LinkedHashSet<>();

        for (String configName : applied)
        {
            targets.addAll(MixinRuntimeAccess.applicableTargets(processor, configName));
        }

        List<String> loaded = loadedTargets(targets);
        List<String> recovered = recoverLoadedTargets(loaded, environment, transformer);
        List<String> stillLoaded = new ArrayList<>(loaded);
        stillLoaded.removeAll(recovered);

        if (skipped.isEmpty() == false || stillLoaded.isEmpty() == false)
        {
            StringBuilder message = new StringBuilder();

            if (skipped.isEmpty() == false)
            {
                message.append("部分配置本次会话不生效（目标类已加载，重启游戏后自动补上）：")
                        .append(joinConfigReasons(skipped, skipReasons));
            }

            if (stillLoaded.isEmpty() == false)
            {
                if (message.length() > 0)
                {
                    message.append("；");
                }

                message.append(stillLoaded.size())
                        .append(" 个目标类已加载且无法在本会话补织入（重启游戏后生效）：")
                        .append(stillLoaded);
            }

            return new HotMixinResult(HotMixinResult.Status.PARTIAL, applied,
                    new ArrayList<>(targets), stillLoaded, null, message.toString());
        }

        XtweakLog.info(TAG, jar.getFileName().toString(), "mixin 配置已准备：{} 个配置 / {} 个目标类{}",
                applied.size(), targets.size(),
                recovered.isEmpty() ? "" : "，其中 " + recovered.size() + " 个已加载类已由运行期注入器补织入");
        return new HotMixinResult(HotMixinResult.Status.READY, applied,
                new ArrayList<>(targets), List.of(), null, "");
    }

    private static final Set<String> AGENT_APPLIED = ConcurrentHashMap.newKeySet();

    /**
     * 阶段 B：对已经加载的目标类做一次 retransform 补织入。
     *
     * <p>成功率取决于 JVM：普通 HotSpot 不允许 retransform 新增方法，Mixin 的
     * {@code @Inject} 这类注入一定失败；JBR + {@code -XX:+AllowEnhancedClassRedefinition}
     * 或"只改方法体"的注入才可能成功。失败原因会写入日志并由调用方转成 PARTIAL。</p>
     */
    private static List<String> recoverLoadedTargets(List<String> loaded, MixinEnvironment environment,
            IMixinTransformer transformer)
    {
        List<String> recovered = new ArrayList<>();

        if (loaded == null || loaded.isEmpty())
        {
            return recovered;
        }

        if (HotMixinAgent.ensure() == false)
        {
            XtweakLog.warn(TAG, "运行期注入器", "已加载的目标类无法补织入（{}）：{}",
                    HotMixinAgent.status(), loaded);
            return recovered;
        }

        for (String target : loaded)
        {
            String dotted = target.replace('/', '.');

            if (AGENT_APPLIED.contains(dotted))
            {
                recovered.add(target);
                continue;
            }

            Class<?> targetClass;

            try
            {
                targetClass = Class.forName(dotted, false, HotMixinSupport.class.getClassLoader());
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(TAG, "运行期注入器", "找不到已加载的目标类 {}：{}", dotted, describe(throwable));
                continue;
            }

            Set<String> changed = ConcurrentHashMap.newKeySet();
            String failure = HotMixinAgent.retransform(new Class<?>[] { targetClass }, (name, bytes) ->
            {
                byte[] result = transformLoaded(environment, transformer, name, bytes);

                if (result != null && result != bytes)
                {
                    changed.add(name.replace('/', '.'));
                }

                return result;
            });

            if (failure == null && changed.contains(dotted) == false)
            {
                failure = "Mixin 没有为这个类产出改动（配置未覆盖它，或该注入类型必须重启）";
            }

            if (failure == null)
            {
                AGENT_APPLIED.add(dotted);
                recovered.add(target);
                XtweakLog.info(TAG, "运行期注入器", "已加载类 {} 已补织入 mixin", dotted);
            }
            else
            {
                XtweakLog.warn(TAG, "运行期注入器", "已加载类 {} 补织入失败：{}", dotted, failure);
            }
        }

        return recovered;
    }

    private static byte[] transformLoaded(MixinEnvironment environment, IMixinTransformer transformer,
            String name, byte[] bytes)
    {
        byte[] result = transformer.transformClass(environment, name, bytes);
        return result == null ? bytes : result;
    }

    private static boolean isTargetAlreadyLoaded(Throwable throwable)
    {
        String message = describe(throwable);
        return message.contains("MixinTargetAlreadyLoadedException") || message.contains("loaded too early");
    }

    /** 把"目标类已加载"这种预期内的失败翻译成人话，其它失败保留原始原因便于排查。 */
    private static String describeConfigFailure(Throwable throwable)
    {
        String message = describe(throwable);

        if (message.contains("MixinTargetAlreadyLoadedException") || message.contains("loaded too early"))
        {
            return "目标类已加载（本次会话无法补上，重启游戏后生效）";
        }

        return message;
    }

    private static String joinConfigReasons(List<String> configs, List<String> reasons)
    {
        StringBuilder builder = new StringBuilder();

        for (int i = 0; i < configs.size(); i++)
        {
            if (i > 0)
            {
                builder.append("；");
            }

            builder.append(configs.get(i)).append(" → ")
                    .append(i < reasons.size() ? reasons.get(i) : "未知原因");
        }

        return builder.toString();
    }

    private static void injectClasspath(Path jar) throws Exception
    {
        Path target = jar.toAbsolutePath().normalize();
        FabricLauncher launcher = launcherOrNull();
        Throwable launcherFailure = null;

        if (launcher != null)
        {
            try
            {
                for (Path path : launcher.getClassPath())
                {
                    if (path != null && path.toAbsolutePath().normalize().equals(target))
                    {
                        return;
                    }
                }

                launcher.addToClassPath(target);
                return;
            }
            catch (Throwable throwable)
            {
                launcherFailure = throwable;
            }
        }

        // 回退：KnotClassLoader 是 package-private，反射 addUrlFwd(URL)。
        ClassLoader loader = HotMixinSupport.class.getClassLoader();

        if (loader == null)
        {
            throw new IllegalStateException("拿不到 Knot 类加载器（classloader 为 null）", launcherFailure);
        }

        try
        {
            Method addUrlFwd = loader.getClass().getDeclaredMethod("addUrlFwd", URL.class);
            addUrlFwd.setAccessible(true);
            addUrlFwd.invoke(loader, target.toUri().toURL());
        }
        catch (Throwable throwable)
        {
            Throwable cause = launcherFailure != null ? launcherFailure : throwable;
            throw new IllegalStateException("Knot 未暴露可用的 addToClassPath / addUrlFwd（类加载器 "
                    + loader.getClass().getName() + "）：" + describe(cause), cause);
        }
    }

    private static void verifyConfigResources(List<String> configNames) throws Exception
    {
        IMixinService service = MixinService.getService();

        if (service == null)
        {
            throw new IllegalStateException("MixinService.getService() 返回 null");
        }

        for (String configName : configNames)
        {
            InputStream stream = null;

            try
            {
                stream = service.getResourceAsStream(configName);
            }
            catch (Throwable ignored)
            {
            }

            if (stream == null)
            {
                throw new IllegalStateException("mixin 配置 " + configName
                        + " 对 Mixin 不可见（Knot 类路径注入未生效）");
            }

            try
            {
                stream.close();
            }
            catch (Exception ignored)
            {
            }
        }
    }

    private static void verifyMixinClasses(Path jar, List<String> configNames) throws Exception
    {
        IMixinService service = MixinService.getService();

        if (service == null)
        {
            throw new IllegalStateException("MixinService.getService() 返回 null");
        }

        for (String configName : configNames)
        {
            for (String className : mixinClassesIn(jar, configName))
            {
                try
                {
                    service.getBytecodeProvider().getClassNode(className, false);
                }
                catch (Throwable throwable)
                {
                    throw new IllegalStateException("mixin 类 " + className + " 对 Mixin 不可见（"
                            + describe(throwable) + "）", throwable);
                }
            }
        }
    }

    private static List<String> mixinClassesIn(Path jar, String configName)
    {
        List<String> result = new ArrayList<>();

        try (ZipFile zip = new ZipFile(jar.toFile()))
        {
            ZipEntry entry = zip.getEntry(configName);

            if (entry == null)
            {
                return result;
            }

            String text;

            try (InputStream input = zip.getInputStream(entry))
            {
                text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }

            JsonElement root = JsonParser.parseString(text);

            if (root == null || root.isJsonObject() == false)
            {
                return result;
            }

            JsonObject object = root.getAsJsonObject();
            String packageName = "";

            if (object.has("package") && object.get("package") != null
                    && object.get("package").isJsonPrimitive())
            {
                packageName = object.get("package").getAsString();
            }

            addMixinClasses(result, packageName, object.get("mixins"));
            addMixinClasses(result, packageName, object.get("client"));
            addMixinClasses(result, packageName, object.get("server"));
        }
        catch (Throwable ignored)
        {
        }

        return result;
    }

    private static void addMixinClasses(List<String> result, String packageName, JsonElement element)
    {
        if (element == null || element.isJsonArray() == false)
        {
            return;
        }

        for (JsonElement item : element.getAsJsonArray())
        {
            if (item == null || item.isJsonPrimitive() == false
                    || item.getAsJsonPrimitive().isString() == false)
            {
                continue;
            }

            String entry = item.getAsString().replace('/', '.');

            if (entry.isBlank())
            {
                continue;
            }

            String className = (packageName == null || packageName.isBlank()) ? entry : packageName + "." + entry;

            if (result.contains(className) == false)
            {
                result.add(className);
            }
        }
    }

    private static IMixinConfigSource source(Path jar)
    {
        String fileName = jar.getFileName() == null ? jar.toString() : jar.getFileName().toString();

        return new IMixinConfigSource()
        {
            @Override
            public String getId()
            {
                return "xtweak-hot:" + fileName;
            }

            @Override
            public String getDescription()
            {
                return "X-Tweak 热加载插件 " + fileName;
            }
        };
    }

    private static Set<String> union(Map<String, Set<String>> map, List<String> keys)
    {
        Set<String> result = new LinkedHashSet<>();

        for (String key : keys)
        {
            Set<String> value = map.get(key);

            if (value != null)
            {
                result.addAll(value);
            }
        }

        return result;
    }

    private static List<String> loadedTargets(Set<String> targets)
    {
        List<String> loaded = new ArrayList<>();

        for (String target : targets)
        {
            if (isClassLoaded(target))
            {
                loaded.add(target);
            }
        }

        return loaded;
    }

    private static boolean isClassLoaded(String className)
    {
        if (className == null || className.isBlank())
        {
            return false;
        }

        String dotted = className.replace('/', '.');

        try
        {
            IMixinService service = MixinService.getService();

            if (service != null)
            {
                IClassTracker tracker = service.getClassTracker();

                if (tracker != null && tracker.isClassLoaded(dotted))
                {
                    return true;
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        try
        {
            FabricLauncher launcher = launcherOrNull();

            if (launcher != null)
            {
                if (launcher.isClassLoaded(dotted))
                {
                    return true;
                }

                if (dotted.equals(className) == false && launcher.isClassLoaded(className))
                {
                    return true;
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        return false;
    }

    private static FabricLauncher launcherOrNull()
    {
        try
        {
            return FabricLauncherBase.getLauncher();
        }
        catch (Throwable ignored)
        {
            return null;
        }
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

    private static String describe(Throwable throwable)
    {
        return MixinRuntimeAccess.describeThrowable(throwable);
    }

    private static void logResult(Path jar, HotMixinResult result)
    {
        String name = jar.getFileName() == null ? jar.toString() : jar.getFileName().toString();

        switch (result.status())
        {
            case READY:
                XtweakLog.info(TAG, name, "热加载插件 mixin 运行期注入成功：{}", result.describe());
                break;
            case PARTIAL:
                XtweakLog.warn(TAG, name, "热加载插件 mixin 部分生效：{}", result.describe());
                break;
            case ALREADY_APPLIED:
                XtweakLog.info(TAG, name, "热加载插件 mixin 已在本次会话注入过：{}", result.describe());
                break;
            case FAILED:
                XtweakLog.warn(TAG, name, "热加载插件 mixin 注入失败（将拒绝加载）：{}", result.describe());
                break;
            case NOT_APPLICABLE:
            default:
                break;
        }
    }
}
