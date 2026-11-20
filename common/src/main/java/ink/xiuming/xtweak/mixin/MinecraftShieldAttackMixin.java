package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.fix.ShieldInteractionFix;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class MinecraftShieldAttackMixin
{
    @Inject(method = "handleKeybinds()V", at = @At("HEAD"))
    private void xtweak$attackWhileBlocking(CallbackInfo ci)
    {
        ShieldInteractionFix.onHandleKeybinds((Minecraft) (Object) this);
    }
}
