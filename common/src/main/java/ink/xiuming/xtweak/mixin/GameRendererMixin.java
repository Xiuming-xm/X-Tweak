package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin
{
    @Inject(method = "getNightVisionScale", at = @At("HEAD"), cancellable = true)
    private static void xtweak$fadeNightVision(LivingEntity entity, float partialTick,
            CallbackInfoReturnable<Float> cir)
    {
        MobEffectInstance effect = entity.getEffect(MobEffects.NIGHT_VISION);

        if (effect == null || XTweakConfigs.Features.NIGHT_VISION_FADE.getBooleanValue() == false)
        {
            return;
        }

        int fadeTicks = PersonalConfig.NightVisionFade.FADE_SECONDS.getIntegerValue() * 20;

        if (fadeTicks <= 0 || effect.endsWithin(fadeTicks) == false)
        {
            cir.setReturnValue(1.0F);
            return;
        }

        float remaining = Math.max(0.0F, effect.getDuration() - partialTick);
        cir.setReturnValue(Mth.clamp(remaining / fadeTicks, 0.0F, 1.0F));
    }
}
