package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.world.entity.LivingEntity;

@Mixin(LivingEntity.class)
public abstract class MoveRuleFrictionMixin
{
    @ModifyVariable(method = "travelInAir", at = @At("STORE"), ordinal = 0)
    private float xtweak$moveRuleGroundFriction(float friction)
    {
        return MovementRuleOverrides.overrideGroundFriction((LivingEntity) (Object) this, friction);
    }
}
