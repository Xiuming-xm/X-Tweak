package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class CrossbowInstantLoadMixin
{
    @Inject(method = "method_1583", at = @At("HEAD"), remap = false, require = 0)
    private void xtweak$preloadBeforeUse(CallbackInfo ci)
    {
        CrossbowNoCooldown.preloadHeldCrossbow((Minecraft) (Object) this);
    }
}