package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.AttackCanSprint;
import net.minecraft.client.player.LocalPlayer;

@Mixin(LocalPlayer.class)
public abstract class SpearDashSprintMixin
{
    @Inject(method = "aiStep", at = @At("TAIL"))
    private void xtweak$keepSprintingWhileDashing(CallbackInfo ci)
    {
        LocalPlayer self = (LocalPlayer) (Object) this;

        if (AttackCanSprint.shouldKeepSprintingWhileUsing(self) == false)
        {
            return;
        }

        self.setSprinting(true);
        AttackCanSprint.resendStartSprinting(self);
    }
}