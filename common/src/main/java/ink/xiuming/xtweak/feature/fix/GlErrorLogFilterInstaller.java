package ink.xiuming.xtweak.feature.fix;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;

import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * <b>把 {@link GlErrorLogFilter} 挂到 log4j2 的 Root {@code LoggerConfig} 上</b>。
 *
 * <p>这是整个功能唯一有「风险」的一步（碰日志框架），所以逐层 try/catch：
 * 任何一步失败都只记一条 WARN，<b>绝不让它影响游戏启动</b>。Minecraft 自带 log4j2，
 * 所以 {@code org.apache.logging.log4j.core.*} 在运行期必然存在（本工程也有编译期依赖）。</p>
 *
 * <p>挂了就永久生效 —— 过滤器内部每次都会自己查开关（{@code GL_ERROR_LOG_FILTER}），
 * 所以「运行中关掉」不需要摘掉过滤器。</p>
 */
public final class GlErrorLogFilterInstaller
{
    private static boolean installed;

    private GlErrorLogFilterInstaller()
    {
    }

    /** 幂等：重复调用只挂一次。 */
    public static void install()
    {
        if (installed)
        {
            return;
        }

        installed = true;

        try
        {
            LoggerContext context = (LoggerContext) LogManager.getContext(false);
            Configuration configuration = context.getConfiguration();
            LoggerConfig rootLogger = configuration.getRootLogger();

            // 先摘再挂，避免万一被别的代码重复挂上导致每条日志被过滤两次
            //（AbstractFilter 的 filter(LogEvent) 是幂等的，但摘一下更干净）。
            rootLogger.removeFilter(GlErrorLogFilter.INSTANCE);
            rootLogger.addFilter(GlErrorLogFilter.INSTANCE);
            context.updateLoggers();

            GlErrorLogFilter.INSTANCE.startSummaryTask();

            XtweakLog.info("OpenGL 日志去重", "已挂载",
                    "同一条 OpenGL 调试日志只打印首条，被抑制的重复项每 10 秒汇总一次");
        }
        catch (Throwable error)
        {
            XtweakLog.warn("OpenGL 日志去重", "挂载失败",
                    "无法把过滤器挂到 log4j2 root（功能停用，其余照常）", error);
        }
    }
}