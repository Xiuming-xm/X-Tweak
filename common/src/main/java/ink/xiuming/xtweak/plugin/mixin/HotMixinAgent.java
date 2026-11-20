package ink.xiuming.xtweak.plugin.mixin;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;

import net.fabricmc.loader.api.FabricLoader;

import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * 阶段 B：自 attach 一个极小 javaagent，拿到 {@link java.lang.instrument.Instrumentation}，
 * 从而可以对<b>已加载</b>的类做 retransform。
 *
 * <p>为什么需要子进程：HotSpot 不允许进程 attach 自己，所以用
 * {@code java -cp 本jar AttachHelper <pid> <agent-jar>} 起一个短命子进程，由它
 * {@code VirtualMachine.attach(pid).loadAgent(agentJar)}，加载完立刻退出。</p>
 *
 * <p><b>必须诚实说明的限制</b>：JVM 规范规定 retransform 不能新增/删除字段或方法。
 * Mixin 的 {@code @Inject} / {@code @Redirect} / {@code @ModifyArg} 都会给目标类新增
 * handler 方法，所以对已经加载的普通类仍然会失败（只有 JBR 的
 * {@code -XX:+AllowEnhancedClassRedefinition} 或只改方法体的注入才可能成功）。
 * 失败原因会被翻译成"需要重启"回报给插件状态，绝不假装成功。</p>
 */
public final class HotMixinAgent
{
    private static final String TAG = "插件";
    private static final String RESOURCE = "/xtweak/agent/xtweak-agent.jar";
    private static final String BRIDGE_CLASS = "ink.xiuming.xtweak.agent.AgentBridge";
    private static final String ATTACH_HELPER = "ink.xiuming.xtweak.agent.AttachHelper";
    private static final long ATTACH_TIMEOUT_MS = 25_000L;
    private static final long BRIDGE_TIMEOUT_MS = 8_000L;

    private static volatile boolean attempted;
    private static volatile boolean installed;
    private static volatile String failure = "";
    private static volatile Method setTransformerMethod;
    private static volatile Method retransformMethod;

    private HotMixinAgent()
    {
    }

    /** 安装运行期注入器（幂等）。任何失败都只记录、不抛异常。 */
    public static synchronized boolean ensure()
    {
        if (installed)
        {
            return true;
        }

        if (attempted)
        {
            return false;
        }

        attempted = true;
        String step = "读取内置注入器资源";

        try
        {
            byte[] agentBytes = readAgentJar();

            if (agentBytes == null || agentBytes.length == 0)
            {
                failure = "主 jar 里没有 " + RESOURCE + "（构建时未打包 agent 子项目）";
                XtweakLog.warn(TAG, "运行期注入器", "不可用：{}", failure);
                return false;
            }

            step = "释放注入器到 config/xtweak/agent";
            Path agentJar = writeAgentJar(agentBytes);

            // 如果已经用 -javaagent 预挂过，agentmain 已经执行、Bridge 已存在，直接复用，省掉 attach。
            Class<?> preinstalled = findBridge();

            if (preinstalled != null)
            {
                setTransformerMethod = preinstalled.getMethod("setTransformer", BiFunction.class);
                retransformMethod = preinstalled.getMethod("retransform", Class[].class);
                installed = true;
                failure = "";
                XtweakLog.info(TAG, "运行期注入器", "已通过 -javaagent 预挂就绪{}",
                        enhancedRedefinition() ? "（检测到增强重定义 JVM 参数）" : "");
                return true;
            }

            step = "启动 attach 辅助进程";
            String output = attach(agentJar);

            step = "等待 agentmain 完成";
            Class<?> bridge = findBridge();

            if (bridge == null)
            {
                failure = "agent 已 attach 但找不到 " + BRIDGE_CLASS + "（attach 输出：" + trim(output) + "）";
                XtweakLog.warn(TAG, "运行期注入器", "不可用：{}", failure);
                return false;
            }

            setTransformerMethod = bridge.getMethod("setTransformer", BiFunction.class);
            retransformMethod = bridge.getMethod("retransform", Class[].class);
            installed = true;
            failure = "";
            XtweakLog.info(TAG, "运行期注入器", "已就绪（可对已加载类做 retransform{}）",
                    enhancedRedefinition() ? "；检测到增强重定义 JVM 参数" : "；普通 JVM 不允许新增方法");
            return true;
        }
        catch (Throwable throwable)
        {
            failure = step + " 失败：" + MixinRuntimeAccess.describeThrowable(throwable);
            XtweakLog.warn(TAG, "运行期注入器", "不可用：{}", failure);
            return false;
        }
    }

    /**
     * 对一批已加载类做 retransform。
     *
     * @return 失败原因；{@code null} 表示全部成功
     */
    public static String retransform(Class<?>[] classes, BiFunction<String, byte[], byte[]> transformer)
    {
        if (classes == null || classes.length == 0)
        {
            return null;
        }

        if (ensure() == false)
        {
            return failure;
        }

        try
        {
            setTransformerMethod.invoke(null, transformer);
            Object result = retransformMethod.invoke(null, (Object) classes);

            if (result == null)
            {
                return null;
            }

            return translate((Throwable) result);
        }
        catch (Throwable throwable)
        {
            return translate(throwable);
        }
    }

    /** 注入器当前状态（日志用）。 */
    public static String status()
    {
        if (installed)
        {
            return "运行期注入器已就绪";
        }

        if (attempted)
        {
            return "运行期注入器不可用：" + failure;
        }

        return "运行期注入器尚未尝试";
    }

    /** 当前 JVM 是否开了增强重定义（JBR）：决定"已加载类"能否补织入。 */
    public static boolean enhancedRedefinition()
    {
        try
        {
            for (String argument : ManagementFactory.getRuntimeMXBean().getInputArguments())
            {
                if (argument != null && (argument.contains("AllowEnhancedClassRedefinition")
                        || argument.contains("AllowRedefinitionToAddDeleteMethods")))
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

    /** 把 JVM/Mixin 的英文报错翻译成插件状态里能给玩家看的中文。 */
    static String translate(Throwable throwable)
    {
        String message = MixinRuntimeAccess.describeThrowable(throwable);

        if (message.contains("attempted to add a method") || message.contains("attempted to add method"))
        {
            return "JVM 拒绝重新定义（不能新增方法/字段）——这是普通 HotSpot 的硬限制，需重启游戏；"
                    + "可尝试加 -XX:+UnlockDiagnosticVMOptions -XX:+AllowRedefinitionToAddDeleteMethods"
                    + "（只放开方法增删），JBR 可用 -XX:+AllowEnhancedClassRedefinition";
        }

        if (message.contains("UnsupportedOperationException") || message.contains("unsupported class file"))
        {
            return "当前 JVM 不支持这种类重定义（需重启游戏）";
        }

        return message;
    }

    private static byte[] readAgentJar() throws Exception
    {
        try (InputStream input = HotMixinAgent.class.getResourceAsStream(RESOURCE))
        {
            if (input == null)
            {
                return null;
            }

            ByteArrayOutputStream buffer = new ByteArrayOutputStream(64 * 1024);
            byte[] chunk = new byte[8192];
            int read;

            while ((read = input.read(chunk)) >= 0)
            {
                buffer.write(chunk, 0, read);
            }

            return buffer.toByteArray();
        }
    }

    private static Path writeAgentJar(byte[] bytes) throws Exception
    {
        Path directory = FabricLoader.getInstance().getConfigDir().resolve("xtweak").resolve("agent");
        Files.createDirectories(directory);
        Path target = directory.resolve("xtweak-agent.jar");

        if (Files.isRegularFile(target) && Files.size(target) == bytes.length
                && java.util.Arrays.equals(Files.readAllBytes(target), bytes))
        {
            return target;
        }

        Path temp = directory.resolve("xtweak-agent.jar.tmp");
        Files.write(temp, bytes);
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    private static String attach(Path agentJar) throws Exception
    {
        String javaHome = System.getProperty("java.home", "");

        if (javaHome.isBlank())
        {
            throw new IllegalStateException("读不到 java.home，无法启动 attach 辅助进程");
        }

        // Windows 优先用 javaw，避免 attach 辅助进程闪一下控制台窗口；
        // 它同样支持 stdout/stderr 管道，失败信息不会丢。
        String[] candidates = isWindows()
                ? new String[] { "javaw.exe", "java.exe" }
                : new String[] { "java" };
        String executable = null;

        for (String candidate : candidates)
        {
            Path path = Path.of(javaHome, "bin", candidate);

            if (Files.isRegularFile(path))
            {
                executable = path.toString();
                break;
            }
        }

        if (executable == null)
        {
            throw new IllegalStateException("找不到 java 可执行文件：" + javaHome + "/bin/java");
        }

        long pid = ProcessHandle.current().pid();
        ProcessBuilder builder = new ProcessBuilder(executable, "-cp", agentJar.toString(), ATTACH_HELPER,
                Long.toString(pid), agentJar.toString());
        builder.redirectErrorStream(true);
        builder.environment().remove("JAVA_TOOL_OPTIONS");
        builder.environment().remove("_JAVA_OPTIONS");
        Process process = builder.start();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Thread reader = new Thread(() ->
        {
            try (InputStream input = process.getInputStream())
            {
                byte[] chunk = new byte[4096];
                int read;

                while ((read = input.read(chunk)) >= 0)
                {
                    output.write(chunk, 0, read);
                }
            }
            catch (Throwable ignored)
            {
            }
        }, "xtweak-agent-attach-reader");
        reader.setDaemon(true);
        reader.start();

        if (process.waitFor(ATTACH_TIMEOUT_MS, TimeUnit.MILLISECONDS) == false)
        {
            process.destroyForcibly();
            throw new IllegalStateException("attach 辅助进程超时（" + ATTACH_TIMEOUT_MS + "ms）");
        }

        reader.join(1000);
        String text = output.toString(StandardCharsets.UTF_8);

        if (process.exitValue() != 0)
        {
            throw new IllegalStateException("attach 辅助进程退出码 " + process.exitValue()
                    + "：" + trim(text));
        }

        return text;
    }

    private static Class<?> findBridge()
    {
        long deadline = System.currentTimeMillis() + BRIDGE_TIMEOUT_MS;

        while (System.currentTimeMillis() < deadline)
        {
            try
            {
                return Class.forName(BRIDGE_CLASS, true, ClassLoader.getSystemClassLoader());
            }
            catch (ClassNotFoundException ignored)
            {
            }
            catch (Throwable throwable)
            {
                return null;
            }

            try
            {
                Thread.sleep(100L);
            }
            catch (InterruptedException interrupted)
            {
                Thread.currentThread().interrupt();
                return null;
            }
        }

        return null;
    }

    private static boolean isWindows()
    {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    private static String trim(String text)
    {
        if (text == null)
        {
            return "";
        }

        String value = text.trim();
        return value.length() > 400 ? value.substring(0, 400) + "…" : value;
    }
}
