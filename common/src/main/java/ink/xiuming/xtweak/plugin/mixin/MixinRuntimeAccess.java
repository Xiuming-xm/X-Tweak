package ink.xiuming.xtweak.plugin.mixin;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigSource;
import org.spongepowered.asm.mixin.transformer.Config;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/**
 * Mixin 0.8.7 内部结构的反射桥（仅本包使用）。
 *
 * <p>0.8.7 的公开入口只覆盖一部分：{@link Mixins#addConfiguration(String, IMixinConfigSource)} 是 public，
 * 能把配置解析并登记进 {@code Mixins.getConfigs()}；但"立刻把新配置 select/prepare 进处理器"只有
 * {@code MixinProcessor} 的私有 {@code select(MixinEnvironment)} 能做，因此必须反射。</p>
 *
 * <p>Mixin / Fabric 的类都在无名模块（classpath），{@code setAccessible(true)} 可用；
 * 这里不依赖 {@code sun.misc.Unsafe}，也不碰 JDK 内部类。所有失败都转成带中文说明的异常，
 * 由 {@link HotMixinSupport} 统一转成 {@link HotMixinResult#failed(String, String)}。</p>
 */
final class MixinRuntimeAccess
{
    private static final String PROCESSOR_FIELD = "processor";
    private static final String CONFIGS_FIELD = "configs";
    private static final String PENDING_CONFIGS_FIELD = "pendingConfigs";

    private MixinRuntimeAccess()
    {
    }

    static MixinEnvironment currentEnvironment()
    {
        MixinEnvironment environment = MixinEnvironment.getCurrentEnvironment();

        if (environment == null)
        {
            throw new IllegalStateException("MixinEnvironment.getCurrentEnvironment() 返回 null（Mixin 环境未初始化）");
        }

        return environment;
    }

    static IMixinTransformer activeTransformer(MixinEnvironment environment)
    {
        Object transformer = environment.getActiveTransformer();

        if (transformer instanceof IMixinTransformer mixinTransformer)
        {
            return mixinTransformer;
        }

        throw new IllegalStateException("MixinEnvironment.getActiveTransformer() 不是 IMixinTransformer："
                + (transformer == null ? "null" : transformer.getClass().getName()));
    }

    static Object processor(IMixinTransformer transformer)
    {
        Field field = findField(transformer.getClass(), PROCESSOR_FIELD);

        if (field == null)
        {
            throw new IllegalStateException("MixinTransformer 里找不到 processor 字段（Mixin 版本不匹配）");
        }

        Object processor = readField(field, transformer);

        if (processor == null)
        {
            throw new IllegalStateException("MixinTransformer.processor 为 null");
        }

        return processor;
    }

    /** 处理器里已经 prepare 完成（真正生效）的配置名。 */
    static Set<String> activeConfigNames(Object processor)
    {
        Set<String> names = new LinkedHashSet<>();
        List<?> configs = readListField(processor, CONFIGS_FIELD);

        if (configs == null)
        {
            return names;
        }

        for (Object config : configs)
        {
            String name = configName(config);

            if (name != null)
            {
                names.add(name);
            }
        }

        return names;
    }

    /**
     * 用 0.8.7 的公开 API 注册配置：{@code Mixins.addConfiguration} 内部会
     * {@code Config.create} → {@code MixinConfig.create}（读取 jar 里的配置资源、解析）→
     * 登记进 {@code Mixins.getConfigs()} 这个全局集合。
     */
    static Config register(String configName, IMixinConfigSource source, MixinEnvironment environment)
    {
        Config existing = findRegisteredConfig(configName);

        if (existing != null)
        {
            return existing;
        }

        if (MixinEnvironment.getDefaultEnvironment() == environment)
        {
            Mixins.addConfiguration(configName, source);
        }
        else
        {
            // 兜底：当前环境不是默认环境时走包私有重载，避免把配置注册到错误环境。
            Method method = findMethod(Mixins.class, "addConfiguration", String.class, MixinEnvironment.class);

            if (method == null)
            {
                throw new IllegalStateException("找不到 Mixins.addConfiguration(String, MixinEnvironment)");
            }

            invoke(method, null, configName, environment);
        }

        Config created = findRegisteredConfig(configName);

        if (created == null)
        {
            throw new IllegalStateException("注册后仍找不到 mixin 配置 " + configName);
        }

        return created;
    }

    static Config findRegisteredConfig(String configName)
    {
        try
        {
            for (Config config : Mixins.getConfigs())
            {
                if (configName.equals(config.getName()))
                {
                    return config;
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        return null;
    }

    /** 反射调用 {@code MixinProcessor.select(MixinEnvironment)}（private，Mixin 0.8.7）。 */
    static void select(Object processor, MixinEnvironment environment)
    {
        Method method = findMethod(processor.getClass(), "select", MixinEnvironment.class);

        if (method == null)
        {
            throw new IllegalStateException("MixinProcessor 里找不到 select(MixinEnvironment)（Mixin 版本不匹配）");
        }

        invoke(method, processor, environment);
    }

    /** 从 {@code Config} 里取出 mixin 声明的目标类（dotted 名）。 */
    static Set<String> targets(Config config)
    {
        if (config == null)
        {
            return new LinkedHashSet<>();
        }

        Method get = findMethod(config.getClass(), "get");

        if (get == null)
        {
            return new LinkedHashSet<>();
        }

        return targetsOf(invoke(get, config));
    }

    /** 处理器里已生效的配置 → 目标类映射（用于重复注入检测与状态报告）。 */
    static Map<String, Set<String>> activeConfigTargets(Object processor)
    {
        Map<String, Set<String>> result = new LinkedHashMap<>();
        List<?> configs = readListField(processor, CONFIGS_FIELD);

        if (configs == null)
        {
            return result;
        }

        for (Object config : configs)
        {
            String name = configName(config);

            if (name == null)
            {
                continue;
            }

            Set<String> targets = result.computeIfAbsent(name, ignored -> new LinkedHashSet<>());

            try
            {
                targets.addAll(targetsOf(config));
            }
            catch (Throwable ignored)
            {
            }
        }

        return result;
    }

    /**
     * 配置里"真正准备好了 mixin 类"的目标类（dotted 名）。
     *
     * <p>只看 {@code getTargets()} 不够：mixin 类加载失败时 Mixin 对非 required 配置
     * 只记一条 error 就继续，配置仍然"生效"，但目标类上不会有任何 mixin。
     * 这里用 {@code MixinConfig.hasMixinsFor(target)} 过滤，能区分"已注册"和"真的能织入"。</p>
     */
    static Set<String> applicableTargets(Object processor, String configName)
    {
        Set<String> result = new LinkedHashSet<>();
        List<?> configs = readListField(processor, CONFIGS_FIELD);

        if (configs == null)
        {
            return result;
        }

        for (Object config : configs)
        {
            if (configName.equals(configName(config)) == false)
            {
                continue;
            }

            Method hasMixinsFor = findMethod(config.getClass(), "hasMixinsFor", String.class);

            if (hasMixinsFor == null)
            {
                return result;
            }

            for (String target : targetsOf(config))
            {
                try
                {
                    if (Boolean.TRUE.equals(invoke(hasMixinsFor, config, target)))
                    {
                        result.add(target);
                    }
                }
                catch (Throwable ignored)
                {
                }
            }

            return result;
        }

        return result;
    }

    private static Set<String> targetsOf(Object mixinConfig)
    {
        Set<String> result = new LinkedHashSet<>();

        if (mixinConfig == null)
        {
            return result;
        }

        Method getTargets = findMethod(mixinConfig.getClass(), "getTargets");

        if (getTargets == null)
        {
            return result;
        }

        Object value = invoke(getTargets, mixinConfig);

        if (value instanceof Collection<?> collection)
        {
            for (Object item : collection)
            {
                if (item != null)
                {
                    result.add(String.valueOf(item));
                }
            }
        }

        return result;
    }

    /**
     * 注入失败后的回滚：把刚登记/待准备的配置从环境、处理器与全局集合里摘掉，
     * 并清掉可能被置位的 {@code errorState}，避免后续类转换或下一次 select 被坏配置拖死。
     */
    static void rollback(Object processor, MixinEnvironment environment, Collection<String> configNames)
    {
        removeFromListField(processor, PENDING_CONFIGS_FIELD, configNames);
        removeFromListField(processor, CONFIGS_FIELD, configNames);

        try
        {
            environment.getMixinConfigs().removeIf(configNames::contains);
        }
        catch (Throwable ignored)
        {
        }

        try
        {
            Mixins.getConfigs().removeIf(config -> configNames.contains(config.getName()));
        }
        catch (Throwable ignored)
        {
        }

        try
        {
            Field errorState = findField(processor.getClass(), "errorState");

            if (errorState != null)
            {
                Object value = readField(errorState, processor);

                if (Boolean.TRUE.equals(value))
                {
                    setField(errorState, processor, Boolean.FALSE);
                }
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    /**
     * 临时把配置的 {@code required} 改成 false。
     *
     * <p>Mixin 0.8.7 在 {@code MixinInfo.readDeclaredTargets} 里对"目标类已加载"的处理是：
     * required=true 抛 {@code MixinTargetAlreadyLoadedException}（整份配置被拒），
     * required=false 只记一条 error 然后继续准备。这里利用后者：先把配置按宽松模式
     * 准备出来（其余目标照常织入），再交给阶段 B 对已加载目标尝试 retransform。</p>
     *
     * @return 原值；无法修改时返回 null
     */
    static Boolean forceOptional(Config config)
    {
        try
        {
            Object handle = invoke(findMethod(config.getClass(), "getConfig"), config);
            Field field = findField(handle.getClass(), "required");

            if (field == null)
            {
                return null;
            }

            field.setAccessible(true);
            boolean previous = field.getBoolean(handle);
            field.setBoolean(handle, false);
            return previous;
        }
        catch (Throwable throwable)
        {
            return null;
        }
    }

    static void restoreRequired(Config config, boolean previous)
    {
        try
        {
            Object handle = invoke(findMethod(config.getClass(), "getConfig"), config);
            Field field = findField(handle.getClass(), "required");

            if (field != null)
            {
                field.setAccessible(true);
                field.setBoolean(handle, previous);
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    static String configName(Object config)
    {
        if (config == null)
        {
            return null;
        }

        Method method = findMethod(config.getClass(), "getName");

        if (method == null)
        {
            return null;
        }

        Object name = invoke(method, config);

        return name == null ? null : String.valueOf(name);
    }

    static String describeThrowable(Throwable throwable)
    {
        Throwable current = throwable;
        int guard = 0;

        while (current != null && current.getCause() != null && current.getCause() != current && guard++ < 8)
        {
            current = current.getCause();
        }

        if (current == null)
        {
            return "未知错误";
        }

        String message = current.getMessage();

        return (message == null || message.isBlank())
                ? current.getClass().getSimpleName()
                : current.getClass().getSimpleName() + ": " + message;
    }

    private static List<?> readListField(Object owner, String fieldName)
    {
        Field field = findField(owner.getClass(), fieldName);

        if (field == null)
        {
            throw new IllegalStateException(owner.getClass().getName() + " 里找不到字段 " + fieldName);
        }

        Object value = readField(field, owner);

        return value instanceof List<?> list ? list : null;
    }

    @SuppressWarnings("unchecked")
    private static void removeFromListField(Object owner, String fieldName, Collection<String> configNames)
    {
        try
        {
            Field field = findField(owner.getClass(), fieldName);

            if (field == null)
            {
                return;
            }

            Object value = readField(field, owner);

            if (value instanceof List<?> list)
            {
                ((List<Object>) list).removeIf(config -> configNames.contains(configName(config)));
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static Field findField(Class<?> type, String fieldName)
    {
        Class<?> current = type;
        int guard = 0;

        while (current != null && guard++ < 16)
        {
            try
            {
                return current.getDeclaredField(fieldName);
            }
            catch (NoSuchFieldException ignored)
            {
                current = current.getSuperclass();
            }
        }

        return null;
    }

    private static Method findMethod(Class<?> type, String methodName, Class<?>... parameterTypes)
    {
        Class<?> current = type;
        int guard = 0;

        while (current != null && guard++ < 16)
        {
            try
            {
                Method method = current.getDeclaredMethod(methodName, parameterTypes);
                method.setAccessible(true);
                return method;
            }
            catch (NoSuchMethodException ignored)
            {
                current = current.getSuperclass();
            }
        }

        return null;
    }

    private static Object readField(Field field, Object owner)
    {
        try
        {
            field.setAccessible(true);
            return field.get(owner);
        }
        catch (ReflectiveOperationException e)
        {
            throw new IllegalStateException("读取字段 " + field.getName() + " 失败：" + describeThrowable(e), e);
        }
    }

    private static void setField(Field field, Object owner, Object value)
    {
        try
        {
            field.setAccessible(true);
            field.set(owner, value);
        }
        catch (ReflectiveOperationException e)
        {
            throw new IllegalStateException("写入字段 " + field.getName() + " 失败：" + describeThrowable(e), e);
        }
    }

    private static Object invoke(Method method, Object target, Object... arguments)
    {
        try
        {
            method.setAccessible(true);
            return method.invoke(target, arguments);
        }
        catch (InvocationTargetException e)
        {
            Throwable cause = e.getCause() == null ? e : e.getCause();

            if (cause instanceof RuntimeException runtimeException)
            {
                throw runtimeException;
            }

            if (cause instanceof Error error)
            {
                throw error;
            }

            throw new IllegalStateException(describeThrowable(cause), cause);
        }
        catch (ReflectiveOperationException e)
        {
            throw new IllegalStateException("反射调用 " + method.getName() + " 失败：" + describeThrowable(e), e);
        }
    }
}
