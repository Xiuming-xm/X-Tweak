package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.LocalNoFall;
import net.minecraft.client.player.LocalPlayer;

@Mixin(LocalPlayer.class)
public abstract class LocalFlightFallGuardMixin
{
    @Inject(method = "sendPosition()V", at = @At("HEAD"))
    private void xtweak$localFlightOpenSendWindow(CallbackInfo ci)
    {
        LocalNoFall.setSendingPosition(false);
        LocalNoFall.setSendingPosition(true);
    }

    @Inject(method = "sendPosition()V", at = @At("RETURN"))
    private void xtweak$localFlightCloseSendWindow(CallbackInfo ci)
    {
        LocalNoFall.setSendingPosition(false);
    }
}
