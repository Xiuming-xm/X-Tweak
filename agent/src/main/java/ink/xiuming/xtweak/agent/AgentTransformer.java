package ink.xiuming.xtweak.agent;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.IllegalClassFormatException;
import java.security.ProtectionDomain;
import java.util.function.BiFunction;


public final class AgentTransformer implements ClassFileTransformer
{
    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
            ProtectionDomain protectionDomain, byte[] classfileBuffer) throws IllegalClassFormatException
    {
        if (classBeingRedefined == null || classfileBuffer == null)
        {
            return null;
        }

        BiFunction<String, byte[], byte[]> function = AgentBridge.transformer();

        if (function == null)
        {
            return null;
        }

        String name = className != null
                ? className.replace('/', '.')
                : classBeingRedefined.getName();

        if (AgentBridge.isRequested(name) == false)
        {
            return null;
        }

        try
        {
            byte[] result = function.apply(name, classfileBuffer);
            return (result == null || result == classfileBuffer) ? null : result;
        }
        catch (Throwable throwable)
        {
            
            System.err.println("[X-Tweak] 运行期织入 " + name + " 失败：" + throwable);
            return null;
        }
    }
}