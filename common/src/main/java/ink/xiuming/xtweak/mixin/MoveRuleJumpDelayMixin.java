package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.world.entity.LivingEntity;

@Mixin(LivingEntity.class)
public abstract class MoveRuleJumpDelayMixin
{
    @Shadow
    private int noJumpDelay;

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void xtweak$moveRuleNoJumpDelay(CallbackInfo ci)
    {
        if (XTweakConfigs.Features.SPECIAL_MOVEMENT.getBooleanValue() == false
                || XTweakConfigs.Features.MOVE_RULE_NO_JUMP_DELAY.getBooleanValue() == false)
        {
            return;
        }

        if (MovementRuleOverrides.isLocalPlayer((LivingEntity) (Object) this))
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoJumpDelay",
                    "X-Tweak: 跳跃延迟移除已生效 —— aiStep 开头把 noJumpDelay 清零");

            this.noJumpDelay = MovementRuleOverrides.clearedJumpDelay();
        }
    }
}
