package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.containerfill.ContainerFillSession;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerContainerFillMixin
{
    @Inject(method = "handleOpenScreen", at = @At("TAIL"))
    private void xtweak$containerFillOpenScreen(ClientboundOpenScreenPacket packet, CallbackInfo ci)
    {
        ContainerFillSession.onOpenScreenPacket(packet.getContainerId(), packet.getType());
    }

    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void xtweak$containerFillContent(net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket packet,
            CallbackInfo ci)
    {
        ContainerFillSession.onContentPacket(packet.containerId());
    }

    @Inject(method = "handleContainerClose", at = @At("HEAD"))
    private void xtweak$containerFillClose(ClientboundContainerClosePacket packet, CallbackInfo ci)
    {
        ContainerFillSession.onClosePacket(packet.getContainerId());
    }
}
