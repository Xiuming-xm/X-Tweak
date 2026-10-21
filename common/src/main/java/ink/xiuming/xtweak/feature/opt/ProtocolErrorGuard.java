package ink.xiuming.xtweak.feature.opt;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>禁用网络协议错误</b>（客户端不因单包处理失败而断开）。
 *
 * <h2>原版行为</h2>
 *
 * <p>数据包解码成功、但在客户端 {@code handle(...)} 里处理失败时，
 * {@code Connection.channelRead0} 会记录错误并进入断线流程；
 * 另一处 {@code ClientCommonPacketListenerImpl.onPacketError} 也会把「本包处理出错」
 * 升级成断开。两者对玩家来说都是「一个包出问题 → 整局掉线」。</p>
 *
 * <h2>本实现</h2>
 *
 * <p>两个出口都改成：开关打开时只记录（第一次写日志），不触发断开。
 * 与「禁用数据包踢出」互补 —— 那个管<b>解码</b>失败，这个管<b>处理</b>失败。
 * 纯客户端容错，不向服务端发送任何数据。</p>
 */
public final class ProtocolErrorGuard
{
    private static int ignored;
    private static final ConcurrentHashMap<String, Integer> EXCEPTION_COUNTS = new ConcurrentHashMap<>();

    private ProtocolErrorGuard()
    {
    }

    /** 总开关（{@code disableNetworkProtocolError}）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.DISABLE_NETWORK_PROTOCOL_ERROR.getBooleanValue();
    }

    /**
     * <b>原版「包在非主线程到达」的正常信号</b>，<b>不是</b>协议错误。
     *
     * <p>原版 {@code Connection.channelRead0} 捕获
     * {@code RunningOnDifferentThreadException}，把包 <b>重新调度到主线程</b>再处理。
     * 跑图时包里量大，这是正常机制。</p>
     *
     * <h2>⚠ 2026-10-22 修：之前把它当协议错误吞了 ⇒ 两个后果</h2>
     * <ol>
     *   <li><b>静默丢包</b>：包永远不会被重新调度，也就不会被处理；</li>
     *   <li><b>内存压力</b>：每个包都要 new 一个带完整堆栈的异常。
     *       实测一次跑图会话吞了 <b>24 万个</b>这类异常（几百 MB 垃圾分配），
     *       是客户端内存吃紧的重要来源。</li>
     * </ol>
     *
     * <p>用字符串判类名，是因为开发环境（intermediary）与正式产物（官方名）里
     * 它叫不同的名字。</p>
     */
    public static boolean isRescheduleSignal(Throwable throwable)
    {
        for (Throwable current = throwable; current != null; current = current.getCause())
        {
            String name = current.getClass().getName();

            if (name.endsWith("RunningOnDifferentThreadException")
                    || name.equals("net.minecraft.class_2987"))
            {
                return true;
            }
        }

        return false;
    }

    /** 记一次「忽略协议错误」，首次与每 100 次写日志。 */
    public static void onIgnored(String where, Throwable cause)
    {
        if (isRescheduleSignal(cause))
        {
            // 原版要靠它把包重新调度到主线程，不能吞，也不该计数。
            return;
        }

        ignored++;
        EXCEPTION_COUNTS.merge(cause.getClass().getName(), 1, Integer::sum);

        if (ignored == 1 || ignored % 100 == 0)
        {
            String distribution = EXCEPTION_COUNTS.entrySet().stream()
                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                    .map(e -> e.getValue() + "x " + e.getKey())
                    .collect(Collectors.joining(", "));
            ink.xiuming.xtweak.feature.XtweakLog.warn("禁用网络协议错误", where,
                    "已忽略 {} 个数据包处理异常（连接保持，不影响后续包）: {}", ignored, distribution);
            ink.xiuming.xtweak.feature.XtweakLog.debug("禁用网络协议错误", "最近一次原因", "{}", String.valueOf(cause));
        }
    }
}
