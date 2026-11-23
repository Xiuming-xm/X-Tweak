package ink.xiuming.xtweak.agent;

import java.lang.instrument.Instrumentation;
import java.util.function.BiFunction;







public final class AgentBridge
{
    
    private static volatile BiFunction<String, byte[], byte[]> transformer;

    
    private static final java.util.Set<String> REQUESTED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static boolean isRequested(String name)
    {
        return name != null && REQUESTED.contains(name);
    }

    private static volatile Instrumentation instrumentation;

    private AgentBridge()
    {
    }

    static void install(Instrumentation value)
    {
        instrumentation = value;
    }

    public static boolean isAvailable()
    {
        return instrumentation != null;
    }

    public static boolean isRetransformSupported()
    {
        Instrumentation value = instrumentation;
        return value != null && value.isRetransformClassesSupported();
    }

    
    public static void setTransformer(BiFunction<String, byte[], byte[]> value)
    {
        transformer = value;
    }

    static BiFunction<String, byte[], byte[]> transformer()
    {
        return transformer;
    }

    





    public static Throwable retransform(Class<?>[] classes)
    {
        Instrumentation value = instrumentation;

        if (value == null)
        {
            return new IllegalStateException("运行期注入器未安装");
        }

        try
        {
            for (Class<?> type : classes)
            {
                if (type != null)
                {
                    REQUESTED.add(type.getName());
                }
            }

            value.retransformClasses(classes);
            return null;
        }
        catch (Throwable throwable)
        {
            return throwable;
        }
        finally
        {
            REQUESTED.clear();
        }
    }
}