package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.LocalFlightState;
import net.minecraft.client.player.LocalPlayer;

@Mixin(LocalPlayer.class)
public abstract class LocalFlightRespawnGuardMixin
{
    @Inject(method = "respawn", at = @At("TAIL"))
    private void xtweak$localFlightRespawn(CallbackInfo ci)
    {
        LocalFlightState.onLevelOrPlayerChanged();
    }
}
