package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundCooldownPacket;

@Mixin(ClientPacketListener.class)
public abstract class CrossbowCooldownNotifyMixin
{
    @Inject(method = "handleItemCooldown", at = @At("HEAD"), require = 0)
    private void xtweak$onServerCooldown(ClientboundCooldownPacket packet, CallbackInfo ci)
    {
        if (packet == null)
        {
            return;
        }

        try
        {
            CrossbowNoCooldown.onServerCooldown(packet.cooldownGroup(), packet.duration());
        }
        catch (Throwable ignored)
        {
        }
    }
}