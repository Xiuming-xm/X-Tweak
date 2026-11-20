package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
public abstract class MoveRuleBlockFactorMixin
{
    @ModifyReturnValue(method = "getBlockSpeedFactor", at = @At("RETURN"))
    private float xtweak$moveRuleNoBlockSpeedFactor(float original)
    {
        Entity self = (Entity) (Object) this;
        float replaced = MovementRuleOverrides.overrideSpeedFactor(self, original);

        return replaced != original ? replaced : original;
    }

    @ModifyReturnValue(method = "getBlockJumpFactor", at = @At("RETURN"))
    private float xtweak$moveRuleNoBlockJumpFactor(float original)
    {
        Entity self = (Entity) (Object) this;
        float replaced = MovementRuleOverrides.overrideJumpFactor(self, original);

        return replaced != original ? replaced : original;
    }
}
