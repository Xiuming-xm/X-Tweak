package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.opt.ProtocolErrorGuard;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;

@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ProtocolErrorListenerMixin
{
    @Inject(method = "onPacketError", at = @At("HEAD"), cancellable = true)
    private void xtweak$ignorePacketError(Packet<?> packet, Exception exception, CallbackInfo ci)
    {
        if (ProtocolErrorGuard.isEnabled())
        {
            ProtocolErrorGuard.onIgnored("监听器", exception);
            ci.cancel();
        }
    }
}
