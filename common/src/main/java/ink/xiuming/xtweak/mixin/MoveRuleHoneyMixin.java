package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.HoneyBlock;

@Mixin(HoneyBlock.class)
public abstract class MoveRuleHoneyMixin
{
    @Inject(method = "isSlidingDown", at = @At("HEAD"), cancellable = true)
    private void xtweak$moveRuleNoHoneyStick(BlockPos pos, Entity entity, CallbackInfoReturnable<Boolean> cir)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_HONEY_SLOWDOWN.getBooleanValue() == false
                || PersonalConfig.MoveRuleHoney.STICK.getBooleanValue() == false)
        {
            return;
        }

        if (MovementRuleOverrides.isLocalPlayer(entity))
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoHoneyStick",
                    "X-Tweak: 禁用蜂蜜块黏着已生效 —— isSlidingDown() 对本机玩家按 false 处理"
                            + "（不再沿墙下滑，同时也不再有下滑自带的摔落距离清零）");
            cir.setReturnValue(false);
        }
    }
}
