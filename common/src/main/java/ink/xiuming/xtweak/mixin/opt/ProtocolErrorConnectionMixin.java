package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.opt.ProtocolErrorGuard;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;

@Mixin(Connection.class)
public abstract class ProtocolErrorConnectionMixin
{
    @WrapMethod(method = "genericsFtw")
    private static void xtweak$swallowHandlerException(Packet<?> packet, PacketListener listener,
            Operation<Void> original)
    {
        String packetClass = packet == null ? "unknown" : packet.getClass().getName();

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
