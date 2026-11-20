package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.LocalFlightState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

@Mixin(Minecraft.class)
public abstract class LocalFlightLevelGuardMixin
{
    @Inject(method = "setLevel", at = @At("TAIL"))
    private void xtweak$localFlightLevelChanged(ClientLevel level, CallbackInfo ci)
    {
        if (level == null)
        {
            return;
        }

        LocalFlightState.onLevelOrPlayerChanged();
    }
}
