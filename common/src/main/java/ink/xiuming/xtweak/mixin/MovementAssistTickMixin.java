package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.FreestyleSwim;
import ink.xiuming.xtweak.feature.ShallowSwimming;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class MovementAssistTickMixin
{
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void xtweak$climbSwimTick(CallbackInfo ci)
    {
        ShallowSwimming.onClientTick();
        FreestyleSwim.onClientTick();
    }
}
