package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ArmorSlotSwap;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin
{
    @Inject(method = "verifyCommand", at = @At("RETURN"), cancellable = true)
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void xtweak$noCommandConfirm(String command, CallbackInfoReturnable<Enum<?>> cir)
    {
        if (XTweakConfigs.Features.NO_COMMAND_CONFIRM.getBooleanValue() == false)
        {
            return;
        }

        Enum<?> result = cir.getReturnValue();

        if (result == null)
        {
            return;
        }

        String name = result.name();

        if ("SIGNATURE_REQUIRED".equals(name) || "NO_ISSUES".equals(name))
        {
            return;
        }

        cir.setReturnValue(Enum.valueOf((Class) result.getDeclaringClass(), "NO_ISSUES"));
    }


    @Inject(method = "handleContainerContent", at = @At("HEAD"))
    private void xtweak$probeContainerContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci)
    {
        ArmorSlotSwap.onServerContentPacket(packet.containerId(), packet.stateId(), packet.items());
    }

    @Inject(method = "handleContainerSetSlot", at = @At("HEAD"))
    private void xtweak$probeContainerSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci)
    {
        ArmorSlotSwap.onServerSlotPacket(packet.getContainerId(), packet.getStateId(),
                packet.getSlot(), packet.getItem());
    }
}
