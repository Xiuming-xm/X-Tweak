package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.PerformanceStats;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;

/**
 * 只统计「客户端自己的连接」的收发包数量，用于性能 HUD。
 */
@Mixin(Connection.class)
public abstract class NetworkStatsMixin
{
    @Inject(
            method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"))
    private void xtweak$countInbound(ChannelHandlerContext context, Packet<?> packet, CallbackInfo ci)
    {
        count(true);
    }

    @Inject(
            method = "doSendPacket(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V",
            at = @At("HEAD"))
    private void xtweak$countOutbound(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci)
    {
        count(false);
    }

    private void count(boolean inbound)
    {
        try
        {
            if (Minecraft.getInstance().getConnection() == (Object) this)
            {
                if (inbound)
                {
                    PerformanceStats.packetsIn++;
                }
                else
                {
                    PerformanceStats.packetsOut++;
                }
            }
        }
        catch (RuntimeException ignored)
        {
        }
    }
}
