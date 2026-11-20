package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.noclip.CreativeNoBlockCollision;
import net.minecraft.client.player.LocalPlayer;

@Mixin(LocalPlayer.class)
public abstract class CreativeNoBlockCollisionMixin
{
    @Inject(method = "aiStep()V", at = @At("HEAD"))
    private void xtweak$creativeNoBlockCollision(CallbackInfo ci)
    {
        CreativeNoBlockCollision.tickLocalPlayer((LocalPlayer) (Object) this);
    }
}
