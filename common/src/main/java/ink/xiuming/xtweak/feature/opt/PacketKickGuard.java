package ink.xiuming.xtweak.feature.opt;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

public final class PacketKickGuard
{
    private static int swallowed;

    private PacketKickGuard()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.DISABLE_PACKET_KICK.getBooleanValue();
    }

    public static void onSwallowed(Throwable cause)
    {
        swallowed++;

        if (swallowed == 1 || swallowed % 100 == 0)
        {
            XtweakLog.warn("禁用数据包踢出", "解码失败",
                    "已丢弃 {} 个无法解码的数据包（连接保持，不影响后续包）", swallowed);
            XtweakLog.debug("禁用数据包踢出", "最近一次原因", "{}", String.valueOf(cause));
        }
    }
}
