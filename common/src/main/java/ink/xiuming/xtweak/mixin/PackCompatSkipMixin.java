package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.server.packs.repository.PackCompatibility;

@Mixin(PackCompatibility.class)
public abstract class PackCompatSkipMixin
{
    @Inject(method = "isCompatible", at = @At("HEAD"), cancellable = true)
    private void xtweak$skipPackCompatCheck(CallbackInfoReturnable<Boolean> cir)
    {
        if (XTweakConfigs.Features.NO_PACK_COMPAT_CHECK.getBooleanValue())
        {
            cir.setReturnValue(true);
        }
    }
}
