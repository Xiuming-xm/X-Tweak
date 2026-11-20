package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.display.DragonEggTeleportHighlight;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;

@Mixin(ClientPacketListener.class)
public abstract class DragonEggPacketMixin
{
    @Inject(method = "handleBlockUpdate", at = @At("HEAD"))
    private void xtweak$onBlockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo ci)
    {
        if (packet == null)
        {
            return;
        }

        DragonEggTeleportHighlight.onBlockUpdate(packet.getPos(), packet.getBlockState());
    }
}
