package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.FarmAutomationController;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class FarmAutomationTickMixin
{
    @Inject(method = "tick", at = @At("TAIL"))
    private void xtweak$farmAutomationTick(CallbackInfo ci)
    {
        FarmAutomationController.onClientTick();
    }
}
