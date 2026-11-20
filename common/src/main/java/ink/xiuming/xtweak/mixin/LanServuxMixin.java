package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.server.IntegratedServer;

import ink.xiuming.xtweak.feature.debug.LanServux;

@Mixin(IntegratedServer.class)
public abstract class LanServuxMixin
{
    @Inject(method = "initServer()Z", at = @At("RETURN"))
    private void xtweak$initServuxForLan(CallbackInfoReturnable<Boolean> cir)
    {
        LanServux.onIntegratedServerInit();
    }
}
