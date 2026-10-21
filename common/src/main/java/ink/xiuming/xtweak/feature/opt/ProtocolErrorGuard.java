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

    /** 记一次「忽略协议错误」，首次与每 100 次写日志。 */
    public static void onIgnored(String where, Throwable cause)
    {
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
