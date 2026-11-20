package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.LivingEntity;

/** 取原版跳跃初速度（含跳跃提升、跳跃强度属性、方块跳跃系数）。 */
@Mixin(LivingEntity.class)
public interface LivingEntityJumpInvoker
{
    @Invoker("getJumpPower")
    float xtweak$getJumpPower();
}
