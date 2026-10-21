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

    /** 每种「包类型」的处理异常次数。 */
    private static final ConcurrentHashMap<String, Integer> PACKET_ERRORS = new ConcurrentHashMap<>();

    /** 已被屏蔽的包类型（类名 → 原因）。 */
    private static final ConcurrentHashMap<String, String> BLOCKED = new ConcurrentHashMap<>();

    /** 每种包类型的「重调度」次数（诊断用：看哪些包在大量涌入）。 */
    private static final ConcurrentHashMap<String, Integer> RESCHEDULED = new ConcurrentHashMap<>();

    /** 同一包类型出错多少次就把它屏蔽掉。 */
    public static final int BLOCK_THRESHOLD = 3;

    /** 已记录的「重调度包类型」种数（诊断日志的输出上限）。 */
    public static final int RESCHEDULE_LOG_LIMIT = 20;

    private ProtocolErrorGuard()
    {
    }

    /**
     * 这个包类型是不是已经被屏蔽了（屏蔽后直接丢弃，不再进原版处理）。
     */
    public static boolean isBlocked(String packetClass)
    {
        return BLOCKED.containsKey(packetClass);
    }

    /** 已被屏蔽的包类型（供界面显示）。 */
    public static Map<String, String> blockedPackets()
    {
        return new java.util.LinkedHashMap<>(BLOCKED);
    }

    /**
     * 记一次「这个包类型处理出错」。
     *
     * <p>同一类型连续错 {@link #BLOCK_THRESHOLD} 次 ⇒ <b>把它屏蔽掉</b>：
     * 之后这类包直接丢弃（不抛异常、不进主线程）⇒ 客户端流畅；
     * 同时连接保持不断（这是本功能存在的意义）。</p>
     */
    public static void onPacketError(String packetClass, Throwable cause)
    {
        int count = PACKET_ERRORS.merge(packetClass, 1, Integer::sum);
        onIgnored("包处理", cause);

        if (count == BLOCK_THRESHOLD && BLOCKED.putIfAbsent(packetClass,
                cause.getClass().getName()) == null)
        {
            ink.xiuming.xtweak.feature.XtweakLog.warn("禁用网络协议错误", "屏蔽",
                    "同一种包连续出错 {} 次 ⇒ 已屏蔽：{}（{}）。之后这类包会被直接丢弃，连接不断。",
                    count, packetClass, describe(packetClass));
        }
    }

    /**
     * 记一次「包在非主线程到达，被原版重新调度」。
     *
     * <p>这不是错误，只是<b>诊断</b>：能看出服务器到底在灌什么包
     * （实体移动？方块更新？区块？），量大的那些才是客户端变卡的真凶。</p>
     */
    public static void noteRescheduled(String packetClass)
    {
        int count = RESCHEDULED.merge(packetClass, 1, Integer::sum);

        if (count == 1 && RESCHEDULED.size() <= RESCHEDULE_LOG_LIMIT)
        {
            ink.xiuming.xtweak.feature.XtweakLog.info("禁用网络协议错误", "包涌入",
                    "{}（{}）开始大量在非主线程到达 ⇒ 原版会把它重新调度到主线程处理。",
                    packetClass, describe(packetClass));
        }
    }

    /** 重调度包类型的统计（供界面显示）。 */
    public static Map<String, Integer> rescheduledPackets()
    {
        return new java.util.LinkedHashMap<>(RESCHEDULED);
    }

    /**
     * 把包类名翻译成人话（用户要看的是「这些包是干什么的」）。
     */
    public static String describe(String packetClass)
    {
        String simple = packetClass;

        int dot = simple.lastIndexOf('.');

        if (dot >= 0)
        {
            simple = simple.substring(dot + 1);
        }

        String lower = simple.toLowerCase(java.util.Locale.ROOT);

        if (lower.contains("moveentity"))
        {
            return "实体移动";
        }

        if (lower.contains("teleportentity"))
        {
            return "实体传送";
        }

        if (lower.contains("setentitydata"))
        {
            return "实体数据同步（名字/装备/效果）";
        }

        if (lower.contains("removeentities"))
        {
            return "实体移除";
        }

        if (lower.contains("addentity"))
        {
            return "实体生成";
        }

        if (lower.contains("setentitymotion"))
        {
            return "实体速度";
        }

        if (lower.contains("updateattributes"))
        {
            return "实体属性更新";
        }

        if (lower.contains("entityevent"))
        {
            return "实体事件（受伤/死亡等）";
        }

        if (lower.contains("sectionblocksupdate") || lower.contains("blockupdate"))
        {
            return "方块更新";
        }

        if (lower.contains("levelchunk"))
        {
            return "区块数据";
        }

        if (lower.contains("lightupdate"))
        {
            return "光照更新";
        }

        if (lower.contains("setchunkcachecenter"))
        {
            return "视口中心";
        }

        if (lower.contains("setequipment"))
        {
            return "装备同步";
        }

        if (lower.contains("setpassengers"))
        {
            return "乘客同步";
        }

        if (lower.contains("container"))
        {
            return "容器/界面同步";
        }

        if (lower.contains("bossbar"))
        {
            return "Boss 血条";
        }

        if (lower.contains("particle"))
        {
            return "粒子效果";
        }

        if (lower.contains("sound"))
        {
            return "音效";
        }

        return "（未收录的包类型）";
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
