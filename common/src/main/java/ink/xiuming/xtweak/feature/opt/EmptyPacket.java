package ink.xiuming.xtweak.feature.opt;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.ClientCommonPacketListener;
import net.minecraft.network.protocol.common.CommonPacketTypes;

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
    }
}
