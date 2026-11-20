package ink.xiuming.xtweak.agent;

import java.lang.instrument.Instrumentation;
import java.util.function.BiFunction;

/**
 * 宿主 mod 与 agent 之间唯一的通信面。
 *
 * <p>宿主用系统类加载器反射调用本类（{@code Class.forName(..., ClassLoader.getSystemClassLoader())}）。
 * 两边不共享类加载器，所以只要方法签名稳定即可。</p>
 */
public final class AgentBridge
{
    /** (内部类名 dotted, 原始字节) → 织入后的字节；返回入参本身表示"没有改动"。 */
    private static volatile BiFunction<String, byte[], byte[]> transformer;

    /** 本次 retransform 明确点名的类；转换器只处理这些类，避免干扰其它 agent 的 retransform。 */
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

    /** 宿主注册转换函数；agent 只在 retransform 时调用它。 */
    public static void setTransformer(BiFunction<String, byte[], byte[]> value)
    {
        transformer = value;
    }

    static BiFunction<String, byte[], byte[]> transformer()
    {
        return transformer;
    }

    /**
     * 重新转换已经加载的类：JVM 会把"当前字节（不含 Mixin 织入）"喂给
     * {@link AgentTransformer}，由它调用宿主注册的 Mixin 转换函数。
     *
     * @return 成功返回 null；失败抛出原始异常（宿主负责翻译成人话）
     */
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