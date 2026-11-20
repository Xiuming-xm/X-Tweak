package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.world.entity.player.Player;

@Mixin(Player.class)
public abstract class MoveRuleFluidPushMixin
{
    @Inject(method = "isPushedByFluid", at = @At("HEAD"), cancellable = true)
    private void xtweak$moveRuleNoFluidPush(CallbackInfoReturnable<Boolean> cir)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_FLUID_PUSH.getBooleanValue() == false)
        {
            return;
        }

        Player self = (Player) (Object) this;

        if (MovementRuleOverrides.isLocalPlayer(self))
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoFluidPush",
                    "X-Tweak: 禁用流体推动已生效 —— isPushedByFluid() 对本机玩家按 false 处理");
            cir.setReturnValue(false);
        }
    }
}
