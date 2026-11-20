package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.LocalFlightState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;

@Mixin(ClientPacketListener.class)
public abstract class LocalFlightAbilityMixin
{
    @Inject(method = "handlePlayerAbilities", at = @At("TAIL"))
    private void xtweak$localFlightAbilities(ClientboundPlayerAbilitiesPacket packet, CallbackInfo ci)
    {
        LocalPlayer player = Minecraft.getInstance().player;

        if (player == null)
        {
            return;
        }

        boolean serverMayfly = player.getAbilities().mayfly;

        if (LocalFlightState.handleServerAbilities(serverMayfly))
        {
            LocalFlightState.setDesiredMayfly(false);
        }
    }
}
