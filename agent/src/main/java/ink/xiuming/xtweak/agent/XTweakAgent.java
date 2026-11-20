package ink.xiuming.xtweak.agent;

import java.lang.instrument.Instrumentation;

/**
 * X-Tweak 运行期注入器（javaagent）。
 *
 * <p>只做三件事：
 * <ol>
 *   <li>拿到 {@link Instrumentation} 并交给 {@link AgentBridge}；</li>
 *   <li>注册 {@link AgentTransformer}（只处理 retransform，且只处理被点名的类）；</li>
 *   <li>把 "可以 retransform" 这个事实告诉宿主 mod。</li>
 * </ol>
 *
 * <p><b>能力边界（JVM 规范）</b>：retransform 不能新增/删除字段或方法、不能改签名。
 * Mixin 的 {@code @Inject}/{@code @Redirect} 会往目标类里加 handler 方法，因此对
 * 普通 HotSpot 上的"已加载类"仍然会失败；只有 JBR 的
 * {@code -XX:+AllowEnhancedClassRedefinition} 这类增强重定义、或者只改方法体的注入
 * 才能成功。失败必须如实上报，绝不静默。</p>
 */
public final class XTweakAgent
{
    private XTweakAgent()
    {
    }

    public static void premain(String args, Instrumentation instrumentation)
    {
        install(instrumentation);
    }

    public static void agentmain(String args, Instrumentation instrumentation)
    {
        install(instrumentation);
    }

    private static synchronized void install(Instrumentation instrumentation)
    {
        if (instrumentation == null)
        {
            return;
        }

        if (AgentBridge.isAvailable())
        {
            return;
        }

        AgentBridge.install(instrumentation);
        instrumentation.addTransformer(new AgentTransformer(), true);
        System.out.println("[X-Tweak] 运行期注入器（javaagent）已就绪，可 retransform "
                + (instrumentation.isRetransformClassesSupported() ? "支持" : "不支持"));
    }
}
