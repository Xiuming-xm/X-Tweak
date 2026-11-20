package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.player.LocalPlayer;

import ink.xiuming.xtweak.feature.SprintController;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerSprintMixin
{
    @Inject(method = "aiStep()V", at = @At("TAIL"))
    private void xtweak$forceSprintTail(CallbackInfo ci)
    {
        SprintController.onAiStepTail((LocalPlayer) (Object) this);
    }
}
