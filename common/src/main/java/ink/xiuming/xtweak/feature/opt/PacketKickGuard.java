package ink.xiuming.xtweak.feature.opt;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * <b>禁用数据包踢出</b>（解码失败不踢人）。
 *
 * <h2>原版行为</h2>
 *
 * <p>服务端发来客户端不认识 / 解码失败的数据包时，{@code IdDispatchCodec.decode} 抛异常，
 * {@code PacketDecoder} 把它继续往上抛，{@code Connection.exceptionCaught} 最终把连接判定为
 * 协议错误并断开。常见于：服务端装了客户端没有的模组、客户端版本与服务端协议有细微差异、
 * 或者某个模组注入的 payload 解不出来。</p>
 *
 * <h2>本实现</h2>
 *
 * <p>在 {@code IdDispatchCodec.decode} 外面包一层：解码抛异常时把这一包的剩余字节丢弃、
 * 返回一个「空包」，由连接层安静地处理掉。连接不断、不影响后续正常包。
 * 这是纯客户端的容错，不向服务端发送任何东西，也不会伪造玩家的操作。</p>
 *
 * <p>注意：只把「解不出来的包」丢掉，<b>不会</b>把正常的包也跳过；
 * 被丢掉的包数会记入一次日志，方便排查是不是某个模组在持续发坏包。</p>
 */
public final class PacketKickGuard
{
    private static int swallowed;

    private PacketKickGuard()
    {
    }

    /** 总开关（{@code disablePacketKick}）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.DISABLE_PACKET_KICK.getBooleanValue();
    }

    /** 记一次「丢弃坏包」，只在第一次与每 100 次时写日志，避免刷屏。 */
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
