package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.opt.EmptyPacket;
import ink.xiuming.xtweak.feature.opt.PacketKickGuard;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.IdDispatchCodec;

/**
 * <b>禁用数据包踢出</b>（解码失败不踢人）第一层：包 ID 分发解码。
 *
 * <p>靶子：{@code IdDispatchCodec.decode(ByteBuf)}（javap 实测；泛型擦除后描述符为
 * {@code (Lio/netty/buffer/ByteBuf;)Ljava/lang/Object;}）。</p>
 *
 * <p>原版遇到未知包 ID / 解不出的 payload 会抛异常，一路冒到
 * {@code Connection.exceptionCaught} → 断开。这里把异常接管：丢弃这一包的剩余字节，
 * 返回 {@link EmptyPacket} 让链路继续。开关关闭时原样重抛，行为与原版一致。</p>
 */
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
