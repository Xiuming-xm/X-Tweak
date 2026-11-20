package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.SleepMonsterHighlight;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class SleepThreatTickMixin
{
    @Inject(method = "tick", at = @At("HEAD"))
    private void xtweak$sleepMonsterTick(CallbackInfo ci)
    {
        SleepMonsterHighlight.onClientTick();
    }
}
