package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.client.player.LocalPlayer;

@Mixin(LocalPlayer.class)
public abstract class MoveRuleUsingItemMixin
{
    @ModifyReturnValue(method = "itemUseSpeedMultiplier", at = @At("RETURN"))
    private float xtweak$moveRuleNoUsingItemSlowdown(float original)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_USING_ITEM_SLOWDOWN.getBooleanValue())
        {
            if (original != 1.0F)
            {
                MovementRuleOverrides.logFirstApply("moveRuleNoUsingItemSlowdown",
                        "禁用使用物品减速已生效 —— 已把原版移动乘数 " + original + " 改成 1.0");
            }

            return 1.0F;
        }

        return original;
    }

    @ModifyReturnValue(method = "isSlowDueToUsingItem", at = @At("RETURN"))
    private boolean xtweak$moveRuleNoUsingItemSprintLock(boolean original)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_USING_ITEM_SLOWDOWN.getBooleanValue() && original)
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoUsingItemSlowdownSprint",
                    "禁用使用物品减速已生效 —— 使用物品不再算「减速」，因此可以正常起步疾跑"
                            + "（修复“先使用物品再移动”时减速照旧的问题）");
            return false;
        }

        return original;
    }
}
