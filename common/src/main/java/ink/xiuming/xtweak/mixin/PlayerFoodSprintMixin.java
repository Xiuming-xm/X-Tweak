package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.world.entity.player.Player;

import ink.xiuming.xtweak.feature.SprintController;

@Mixin(Player.class)
public abstract class PlayerFoodSprintMixin
{
    @ModifyReturnValue(require = 0, method = "hasEnoughFoodToDoExhaustiveManoeuvres()Z", at = @At("RETURN"))
    private boolean xtweak$bypassHungerLimit(boolean original)
    {
        return SprintController.shouldBypassHungerLimit() ? true : original;
    }
}
