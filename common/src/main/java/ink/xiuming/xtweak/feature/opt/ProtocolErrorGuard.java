package ink.xiuming.xtweak.feature.opt;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import ink.xiuming.xtweak.config.XTweakConfigs;

public final class ProtocolErrorGuard
{
    private static int ignored;
    private static final ConcurrentHashMap<String, Integer> EXCEPTION_COUNTS = new ConcurrentHashMap<>();

    private static final ConcurrentHashMap<String, Integer> PACKET_ERRORS = new ConcurrentHashMap<>();

    private static final ConcurrentHashMap<String, String> BLOCKED = new ConcurrentHashMap<>();

    private static final ConcurrentHashMap<String, Integer> RESCHEDULED = new ConcurrentHashMap<>();

    public static final int BLOCK_THRESHOLD = 3;

    public static final int RESCHEDULE_LOG_LIMIT = 20;

    private ProtocolErrorGuard()
    {
    }

    public static boolean isBlocked(String packetClass)
    {
        return BLOCKED.containsKey(packetClass);
    }

    public static Map<String, String> blockedPackets()
    {
        return new java.util.LinkedHashMap<>(BLOCKED);
    }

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

    public static void noteRescheduled(String packetClass)
    {
        int count = RESCHEDULED.merge(packetClass, 1, Integer::sum);

        if (count == 1 && RESCHEDULED.size() <= RESCHEDULE_LOG_LIMIT)
        {
            ink.xiuming.xtweak.feature.XtweakLog.debug("禁用网络协议错误", "包涌入",
                    "{}（{}）首次在非主线程到达 ⇒ 原版会把它重新调度到主线程处理。",
                    packetClass, describe(packetClass));
        }
    }

    public static Map<String, Integer> rescheduledPackets()
    {
        return new java.util.LinkedHashMap<>(RESCHEDULED);
    }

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

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.DISABLE_NETWORK_PROTOCOL_ERROR.getBooleanValue();
    }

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

    public static void onIgnored(String where, Throwable cause)
    {
        if (isRescheduleSignal(cause))
        {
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
