package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.WingTrail;
import net.minecraft.world.entity.player.Player;

@Mixin(Player.class)
public abstract class WingTrailPlayerTickMixin
{
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void xtweak$wingTrailTick(CallbackInfo ci)
    {
        WingTrail.onPlayerTick((Player) (Object) this);
    }
}
