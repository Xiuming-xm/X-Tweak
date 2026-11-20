package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ForceCrit;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

@Mixin(MultiPlayerGameMode.class)
public abstract class ForceCritMixin
{
    @Inject(method = "attack(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"))
    private void xtweak$forceCritPrologue(Player player, Entity target, CallbackInfo ci)
    {
        if (XTweakConfigs.Features.FORCE_CRIT.getBooleanValue() == false)
        {
            return;
        }

        if (player instanceof LocalPlayer localPlayer)
        {
            ForceCrit.begin(localPlayer, target);
        }
    }

    @Inject(method = "attack(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("RETURN"))
    private void xtweak$forceCritEpilogue(Player player, Entity target, CallbackInfo ci)
    {
        if (ForceCrit.hasPending() == false)
        {
            return;
        }

        if (player instanceof LocalPlayer localPlayer)
        {
            ForceCrit.restore(localPlayer);
        }
    }
}
