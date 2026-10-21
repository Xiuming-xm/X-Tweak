package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.opt.ProtocolErrorGuard;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;

/**
 * <b>禁用网络协议错误</b>第一层：包处理异常不再断开。
 *
 * <p>靶子：{@code Connection.genericsFtw(Packet, PacketListener)}（javap 实测，private static）。
 * {@code channelRead0} 在这里调用 {@code packet.handle(listener)}；处理抛异常时，
 * 原版会走断开分支。本 mixin 把异常接住：开关打开时只记日志、连接继续。</p>
 *
 * <p>开关关闭时原样重抛，行为与原版一致。</p>
 */
@Mixin(Connection.class)
public abstract class ProtocolErrorConnectionMixin
{
    @WrapMethod(method = "genericsFtw")
    private static void xtweak$swallowHandlerException(Packet<?> packet, PacketListener listener,
            Operation<Void> original)
    {
        String packetClass = packet == null ? "unknown" : packet.getClass().getName();

        // 已被屏蔽的包类型 ⇒ 直接丢弃：客户端流畅、连接不断、也不再刷异常。
        if (ProtocolErrorGuard.isEnabled() && ProtocolErrorGuard.isBlocked(packetClass))
        {
            return;
        }

        try
        {
            original.call(packet, listener);
        }
        catch (Throwable throwable)
        {
            if (ProtocolErrorGuard.isRescheduleSignal(throwable))
            {
                // 原版「包在非主线程到达 ⇒ 重新调度到主线程」的正常信号。
                // 必须原样抛出（吞掉 = 静默丢包），顺便记一下是哪种包在大量涌入。
                ProtocolErrorGuard.noteRescheduled(packetClass);
                throw rethrow(throwable);
            }

            if (!ProtocolErrorGuard.isEnabled())
            {
                throw rethrow(throwable);
            }

            ProtocolErrorGuard.onPacketError(packetClass, throwable);
        }
    }

    private static RuntimeException rethrow(Throwable throwable)
    {
        if (throwable instanceof RuntimeException runtime)
        {
            return runtime;
        }

        if (throwable instanceof Error error)
        {
            throw error;
        }

        return new RuntimeException(throwable);
    }
}
