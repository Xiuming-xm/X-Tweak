package ink.xiuming.xtweak.agent;

import java.lang.instrument.Instrumentation;

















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
