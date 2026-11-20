package ink.xiuming.xtweak.feature.fix;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;

import ink.xiuming.xtweak.feature.XtweakLog;

public final class GlErrorLogFilterInstaller
{
    private static boolean installed;

    private GlErrorLogFilterInstaller()
    {
    }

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