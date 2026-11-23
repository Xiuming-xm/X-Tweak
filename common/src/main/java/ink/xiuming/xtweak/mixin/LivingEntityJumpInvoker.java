package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.LivingEntity;


@Mixin(LivingEntity.class)
public interface LivingEntityJumpInvoker
{
    @Invoker("getJumpPower")
    float xtweak$getJumpPower();
}
