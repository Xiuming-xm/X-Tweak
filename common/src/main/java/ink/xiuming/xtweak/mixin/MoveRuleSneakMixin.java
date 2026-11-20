package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;

@Mixin(LocalPlayer.class)
public abstract class MoveRuleSneakMixin
{
    @ModifyReturnValue(method = "isMovingSlowly", at = @At("RETURN"))
    private boolean xtweak$moveRuleNoSneakSlowdown(boolean original)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_SNEAK_SLOWDOWN.getBooleanValue() == false
                || original == false)
        {
            return original;
        }

        LivingEntity self = (LivingEntity) (Object) this;

        if (MovementRuleOverrides.keepCrawlingSlowdownOnly(self) == false)
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoSneakSlowdown",
                    "X-Tweak: 禁用潜行减速已生效 —— isMovingSlowly() 不再被潜行姿态点亮（爬行仍按原版减速）");
            return false;
        }

        return original;
    }
}
