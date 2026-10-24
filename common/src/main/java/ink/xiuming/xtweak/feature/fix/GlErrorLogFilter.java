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

/**
 * <b>OpenGL 错误日志去重</b>（修复类）—— 把「同一条 OpenGL 调试日志」的高频重复刷屏压成一条。
 *
 * <h2>它修的是什么</h2>
 *
 * <p>这就是 <b>MC-148346</b>：驱动/光影/某些模组在渲染时每秒往日志里吐上千条
 * {@code OpenGL debug message: ...}，把 {@code latest.log} 淹掉，也让游戏内日志界面刷屏。
 * 原版没有任何去重，一条驱动错误可以重复几万次。</p>
 *
 * <h2>做法（照抄 {@code MINGYUNTIANS/OpenGL-Error-log-prevent} 的思路，已读其源码）</h2>
 *
 * <p>不挂 mixin、不碰游戏类，只用 <b>log4j2 的公共 API</b>：往 Root {@code LoggerConfig}
 * 挂一个 {@link AbstractFilter}（挂载见 {@link GlErrorLogFilterInstaller}）：</p>
 *
 * <ol>
 *   <li>消息不以 {@code OpenGL debug message} 开头 ⇒ 原样放行（绝大多数日志走这条）；</li>
 *   <li>同一条消息<b>只放行第一次</b>，之后返回 {@code Result.DENY} 直接丢掉；</li>
 *   <li>去重表上限 {@link #MAX_TRACKED_MESSAGES} 种，超出后清空重来，避免内存膨胀；</li>
 *   <li>守护线程每 {@link #SUMMARY_INTERVAL_SECONDS} 秒把「抑制了多少条」汇总成一行 ——
 *       <b>信息不丢</b>，只是不再重复。</li>
 * </ol>
 *
 * <p><b>前缀不带标点</b>是刻意的：1.14 时代是 {@code OpenGL debug message, id=...}（逗号），
 * 1.21 时代是 {@code OpenGL debug message: id=...}（冒号），只匹配到 {@code message} 才能跨版本通吃。</p>
 *
 * <h2>边界</h2>
 *
 * <ul>
 *   <li>只过滤<b>日志</b>，不改渲染、不改状态、不影响游戏行为；</li>
 *   <li>开关关闭时 {@link #filter} 第一行就返回 {@code NEUTRAL}（逐字节等价于没装）；</li>
 *   <li>过滤器只认「同一条消息」的重复，不同错误码/不同内容仍然各留一条，不会掩盖新问题。</li>
 * </ul>
 */
public final class GlErrorLogFilter extends AbstractFilter
{
    /** 游戏内 OpenGL 调试日志的固定前缀（<b>不含</b>后面的标点）。 */
    public static final String MESSAGE_PREFIX = "OpenGL debug message";

    /** 汇总日志的间隔（秒）。 */
    private static final long SUMMARY_INTERVAL_SECONDS = 10L;

    /** 最多记录多少种不同消息，超出后清空重来，避免内存膨胀。 */
    private static final int MAX_TRACKED_MESSAGES = 512;

    /** 单例：过滤器要挂在 root 上，不能每次 new。 */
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
        // 开关关闭：完全不介入。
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

        // 绝大多数日志走到这里就返回了。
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
            // 该消息首次出现：原样放行。
            return Result.NEUTRAL;
        }

        this.suppressedCount.incrementAndGet();
        return Result.DENY;
    }

    /** 启动汇总线程（只会启一次）：只有真的抑制过日志才会打印汇总行。 */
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

        // 2026-10-24：汇总行也走统一日志出口 —— 它是 INFO，按新策略只写
        // <游戏目录>\xtweak\logs\xtweak.log，不再每 10 秒往 latest.log 里塞一行。
        // 本过滤器只拦「OpenGL debug message」开头的消息，这一行不会命中自己，无递归风险。
        ink.xiuming.xtweak.feature.XtweakLog.info("OpenGL 日志去重", "汇总",
                "最近 {} 秒抑制了 {} 条重复的 OpenGL 调试日志（本局共 {} 种消息，每种仅保留首条）",
                SUMMARY_INTERVAL_SECONDS, count, this.seenMessages.size());
    }
}