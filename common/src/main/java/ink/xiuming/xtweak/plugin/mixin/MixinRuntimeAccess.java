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

    
    static void select(Object processor, MixinEnvironment environment)
    {
        Method method = findMethod(processor.getClass(), "select", MixinEnvironment.class);

        if (method == null)
        {
            throw new IllegalStateException("MixinProcessor 里找不到 select(MixinEnvironment)（Mixin 版本不匹配）");
        }

        invoke(method, processor, environment);
    }

    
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
