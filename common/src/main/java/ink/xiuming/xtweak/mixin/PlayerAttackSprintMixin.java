package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.feature.AttackCanSprint;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

@Mixin(Player.class)
public abstract class PlayerAttackSprintMixin
{
    @Redirect(
            require = 0,
            method = "causeExtraKnockback(Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/Vec3;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Player;setSprinting(Z)V")
    )
    private void xtweak$keepSprintingOnAttack(Player instance, boolean sprinting)
    {
        if (instance instanceof LocalPlayer localPlayer && AttackCanSprint.shouldKeepSprinting(localPlayer, sprinting))
        {
            AttackCanSprint.resendStartSprinting(localPlayer);

            ink.xiuming.xtweak.feature.SprintController.markAttackKeptSprint();
            return;
        }

        instance.setSprinting(sprinting);
    }
}
