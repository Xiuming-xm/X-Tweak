package ink.xiuming.xtweak.mixin.opt;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.opt.PacketKickGuard;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketDecoder;

/**
 * <b>禁用数据包踢出</b>第二层：{@code PacketDecoder.decode} 的兜底。
 *
 * <p>靶子：{@code PacketDecoder.decode(ChannelHandlerContext, ByteBuf, List)}
 * （javap 实测；{@code ByteToMessageDecoder} 的回调）。</p>
 *
 * <p>第一层在包 ID 分发处已经接管了大多数解码失败；这里再兜一层，
 * 覆盖「包类型能识别、但包体解码失败」的情况：丢弃剩余字节、本包不产出，
 * 连接继续。开关关闭时异常原样上抛（原版会在 {@code exceptionCaught} 里断开）。</p>
 */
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
                // 关闭时完全原版：保留原异常类型（decode 声明 throws Exception，不能把 IOException 包成 RuntimeException）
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
