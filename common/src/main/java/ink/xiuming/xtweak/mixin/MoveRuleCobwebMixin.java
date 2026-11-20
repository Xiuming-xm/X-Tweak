package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(WebBlock.class)
public abstract class MoveRuleCobwebMixin
{
    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void xtweak$moveRuleNoCobwebSlowdown(BlockState state, Level level, BlockPos pos, Entity entity,
                                             InsideBlockEffectApplier applier, boolean bl, CallbackInfo ci)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_COBWEB_SLOWDOWN.getBooleanValue() == false)
        {
            return;
        }

        if (MovementRuleOverrides.isLocalPlayerOrIntegratedServerSelf(entity))
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoCobwebSlowdown",
                    "禁用蛛网减速已生效 —— WebBlock.entityInside 里的 makeStuckInBlock 对本机玩家被取消"
                            + "（客户端与集成服务端同一 UUID，两边的减速一起取消，因此不会被服务端拉回）");
            ci.cancel();
        }
    }
}
