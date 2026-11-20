package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ExtraClimbable;
import ink.xiuming.xtweak.feature.StepHeightAssist;
import net.minecraft.client.player.LocalPlayer;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerTickMixin
{
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void xtweak$movementAssistTick(CallbackInfo ci)
    {
        StepHeightAssist.onClientTick();
        ExtraClimbable.onClientTick();
    }
}
