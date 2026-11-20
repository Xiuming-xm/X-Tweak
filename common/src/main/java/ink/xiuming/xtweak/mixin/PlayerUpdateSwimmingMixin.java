package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ShallowSwimming;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

@Mixin(Player.class)
public abstract class PlayerUpdateSwimmingMixin
{
    @Inject(method = "updateSwimming", at = @At("TAIL"))
    private void xtweak$forceShallowSwim(CallbackInfo ci)
    {
        if ((Object) this instanceof LocalPlayer player)
        {
            ShallowSwimming.onUpdateSwimmingTail(player);
        }
    }
}
