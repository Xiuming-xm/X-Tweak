package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.SelfActionGuard;
import ink.xiuming.xtweak.feature.piston.PbBreaker;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class PbAttackGuardMixin
{
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void pb$guardStartAttack(CallbackInfoReturnable<Boolean> cir)
    {
        if (SelfActionGuard.isOwned())
        {
            return;
        }

        if (PbBreaker.shouldBlockPlayerAttack())
        {
            cir.setReturnValue(Boolean.FALSE);
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void pb$guardContinueAttack(boolean down, CallbackInfo ci)
    {
        if (SelfActionGuard.isOwned())
        {
            return;
        }

        if (PbBreaker.shouldBlockPlayerAttack())
        {
            ci.cancel();
        }
    }
}
