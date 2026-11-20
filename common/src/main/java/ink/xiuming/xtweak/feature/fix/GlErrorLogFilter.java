package ink.xiuming.xtweak.feature.fix;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.message.Message;

import ink.xiuming.xtweak.config.XTweakConfigs;

public final class GlErrorLogFilter extends AbstractFilter
{
    public static final String MESSAGE_PREFIX = "OpenGL debug message";

    private static final long SUMMARY_INTERVAL_SECONDS = 10L;

    private static final int MAX_TRACKED_MESSAGES = 512;

    public static final GlErrorLogFilter INSTANCE = new GlErrorLogFilter();

    private final Map<String, Boolean> seenMessages = new ConcurrentHashMap<>();
    private final AtomicInteger suppressedCount = new AtomicInteger();

    private boolean summaryStarted;

    private GlErrorLogFilter()
    {
        super(Result.NEUTRAL, Result.NEUTRAL);
    }

    @Override
    public Result filter(LogEvent event)
    {
        if (XTweakConfigs.Features.GL_ERROR_LOG_FILTER.getBooleanValue() == false)
        {
            return Result.NEUTRAL;
        }

        Message message = event == null ? null : event.getMessage();

        if (message == null)
        {
            return Result.NEUTRAL;
        }

        String text;

        try
        {
            text = message.getFormattedMessage();
        }
        catch (Throwable ignored)
        {
            return Result.NEUTRAL;
        }

        if (text == null || text.startsWith(MESSAGE_PREFIX) == false)
        {
            return Result.NEUTRAL;
        }

        if (this.seenMessages.size() >= MAX_TRACKED_MESSAGES)
        {
            this.seenMessages.clear();
        }

        if (this.seenMessages.putIfAbsent(text, Boolean.TRUE) == null)
        {
            return Result.NEUTRAL;
        }

        this.suppressedCount.incrementAndGet();
        return Result.DENY;
    }

    public synchronized void startSummaryTask()
    {
        if (this.summaryStarted)
        {
            return;
        }

        this.summaryStarted = true;

        Executors.newSingleThreadScheduledExecutor(runnable ->
        {
            Thread thread = new Thread(runnable, "xtweak-gl-log-summary");
            thread.setDaemon(true);
            return thread;
        }).scheduleWithFixedDelay(this::logSummary, SUMMARY_INTERVAL_SECONDS,
                SUMMARY_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    private void logSummary()
    {
        int count = this.suppressedCount.getAndSet(0);

        if (count <= 0)
        {
            return;
        }

        ink.xiuming.xtweak.feature.XtweakLog.info("OpenGL 日志去重", "汇总",
                "最近 {} 秒抑制了 {} 条重复的 OpenGL 调试日志（本局共 {} 种消息，每种仅保留首条）",
                SUMMARY_INTERVAL_SECONDS, count, this.seenMessages.size());
    }
}