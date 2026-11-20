package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.display.TeleportFade;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;

@Mixin(ClientPacketListener.class)
public abstract class TeleportFadePacketMixin
{
    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void xtweak$teleportFade(ClientboundPlayerPositionPacket packet, CallbackInfo ci)
    {
        if (TeleportFade.holdTeleport(packet))
        {
            ci.cancel();
        }
    }
}