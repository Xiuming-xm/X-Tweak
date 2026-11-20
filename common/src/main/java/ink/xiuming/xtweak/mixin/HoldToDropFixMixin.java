package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.fix.HoldToDropFix;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class HoldToDropFixMixin
{
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void xtweak$holdToDrop(CallbackInfo ci)
    {
        HoldToDropFix.onHandleKeybinds();
    }
}
