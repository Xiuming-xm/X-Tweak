package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.opt.ForceJoinGuard;

@Mixin(targets = "net.fabricmc.fabric.impl.client.registry.sync.ClientRegistrySyncHandler", remap = false)
public abstract class ForceJoinMixin
{
    @Inject(method = "apply", at = @At("HEAD"), cancellable = true)
    private static void xtweak$skipRegistrySync(CallbackInfo ci)
    {
        if (ForceJoinGuard.isEnabled())
        {
            ci.cancel();
        }
    }
}
