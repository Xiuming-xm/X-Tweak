package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.opt.EmptyPacket;
import ink.xiuming.xtweak.feature.opt.PacketKickGuard;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.IdDispatchCodec;

@Mixin(IdDispatchCodec.class)
public abstract class PacketKickCodecMixin
{
    @WrapMethod(method = "decode(Lio/netty/buffer/ByteBuf;)Ljava/lang/Object;")
    private Object xtweak$swallowUndecodablePacket(ByteBuf input, Operation<Object> original)
    {
        try
        {
            return original.call(input);
        }
        catch (Throwable throwable)
        {
            if (!PacketKickGuard.isEnabled())
            {
                throw rethrow(throwable);
            }

            input.skipBytes(input.readableBytes());
            PacketKickGuard.onSwallowed(throwable);

            return EmptyPacket.INSTANCE;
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
