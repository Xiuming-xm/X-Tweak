package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(SlimeBlock.class)
public abstract class MoveRuleSlimeMixin
{
    @Inject(method = "stepOn", at = @At("HEAD"), cancellable = true)
    private void xtweak$moveRuleNoSlimeStepSlowdown(Level level, BlockPos pos, BlockState state, Entity entity,
                                                CallbackInfo ci)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_SLIME_SLOWDOWN.getBooleanValue() == false)
        {
            return;
        }

        if (MovementRuleOverrides.isLocalPlayer(entity))
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoSlimeStepOn",
                    "X-Tweak: 禁用粘液块减速已生效 —— stepOn 里的水平减速对本机玩家被取消");
            ci.cancel();
        }
    }

    @Inject(method = "updateEntityMovementAfterFallOn", at = @At("HEAD"), cancellable = true)
    private void xtweak$moveRuleNoSlimeBounce(BlockGetter level, Entity entity, CallbackInfo ci)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_SLIME_SLOWDOWN.getBooleanValue() == false
                || PersonalConfig.MoveRuleSlime.BOUNCE.getBooleanValue() == false)
        {
            return;
        }

        if (MovementRuleOverrides.isLocalPlayer(entity))
        {
            MovementRuleOverrides.applySuppressedBounce(entity);
            ci.cancel();
        }
    }
}
