package ink.xiuming.xtweak.feature.opt;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.ClientCommonPacketListener;
import net.minecraft.network.protocol.common.CommonPacketTypes;

/**
 * 「解码失败」时替换用的空数据包。
 *
 * <p>{@code PacketDecoder} 拿到包之后会读一次 {@link #type()}（只用于 JFR 统计）
 * 并把它交给 {@code Connection}；本类给出一个合法、无副作用的类型与空实现，
 * 让这条链路能安全走完，而不是让异常冒到 {@code exceptionCaught} 把连接踢掉。</p>
 *
 * <p>{@code handle} 什么都不做：坏包已经被丢弃，客户端没有可执行的语义。</p>
 */
public final class EmptyPacket implements Packet<ClientCommonPacketListener>
{
    public static final EmptyPacket INSTANCE = new EmptyPacket();

    private EmptyPacket()
    {
    }

    @Override
    public PacketType<? extends Packet<ClientCommonPacketListener>> type()
    {
        return CommonPacketTypes.CLIENTBOUND_CUSTOM_PAYLOAD;
    }

    @Override
    public void handle(ClientCommonPacketListener listener)
    {
        // 空包：不解码、不处理
    }
}
