package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;

/** 游泳加速：水中疾跑时对移动速度做一次性倍率（不逐 tick 叠乘，避免越游越快）。 */
@Mixin(LivingEntity.class)
public abstract class SwimSpeedMixin
{
    @Inject(method = "getSpeed", at = @At("RETURN"), cancellable = true)
    private void xtweak$swimSpeed(CallbackInfoReturnable<Float> cir)
    {
        if ((Object) this instanceof LocalPlayer player
                && XTweakConfigs.Features.SPECIAL_MOVEMENT.getBooleanValue()
                && PersonalConfig.SpecialMovement.SWIM_BOOST.getBooleanValue()
                && player.isInWater() && player.isSprinting())
        {
            cir.setReturnValue(cir.getReturnValueF() * (float) PersonalConfig.SpecialMovement.SWIM_MULTIPLIER.getDoubleValue());
        }
    }
}
