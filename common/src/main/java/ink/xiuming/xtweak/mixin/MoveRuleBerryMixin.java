package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

@Mixin(SweetBerryBushBlock.class)
public abstract class MoveRuleBerryMixin
{
    @Redirect(
            require = 0,
            method = "entityInside",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;makeStuckInBlock(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/phys/Vec3;)V"
            )
    )
    private void xtweak$noBerrySlowdown(Entity entity, BlockState state, Vec3 multiplier)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_BERRY_SLOWDOWN.getBooleanValue()
                && MovementRuleOverrides.isLocalPlayer(entity))
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoBerrySlowdown",
                    "X-Tweak: 禁用浆果减速已生效 —— 跳过甜浆果丛的 makeStuckInBlock，只保留原版扎伤");
            return;
        }

        entity.makeStuckInBlock(state, multiplier);
    }
}
