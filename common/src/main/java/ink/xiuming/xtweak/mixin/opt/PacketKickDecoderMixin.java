package ink.xiuming.xtweak.mixin.opt;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.opt.PacketKickGuard;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketDecoder;

@Mixin(PacketDecoder.class)
public abstract class PacketKickDecoderMixin
{
    @WrapMethod(method = "decode(Lio/netty/channel/ChannelHandlerContext;Lio/netty/buffer/ByteBuf;Ljava/util/List;)V")
    private void xtweak$swallowDecodeFailure(ChannelHandlerContext context, ByteBuf input, List<Object> output,
            Operation<Void> original) throws Exception
    {
        try
        {
            original.call(context, input, output);
        }
        catch (Throwable throwable)
        {
            if (!PacketKickGuard.isEnabled())
            {
                if (throwable instanceof Exception exception)
                {
                    throw exception;
                }

                if (throwable instanceof Error error)
                {
                    throw error;
                }

                throw new RuntimeException(throwable);
            }

            input.skipBytes(input.readableBytes());
            PacketKickGuard.onSwallowed(throwable);
        }
    }
}
