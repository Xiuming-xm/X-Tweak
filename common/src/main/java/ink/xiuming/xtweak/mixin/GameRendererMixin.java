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

/**
 * 夜视平滑淡出（参考 half 的 {@code mixin/夜视淡出.java}）。
 *
 * <pre>
 * &#64;Inject(method = "getNightVisionScale", at = &#64;At("HEAD"), cancellable = true)
 * private static void half$fadeNightVision(LivingEntity entity, float partialTick,
 *         CallbackInfoReturnable&lt;Float&gt; cir) {
 *     MobEffectInstance effect = entity.getEffect(MobEffects.NIGHT_VISION);
 *     if (effect == null || !Configs.NIGHT_VISION_FADE.getBooleanValue()) return;
 *
 *     int fadeTicks = Configs.NIGHT_VISION_FADE_SECONDS.getIntegerValue() * 20;
 *     if (fadeTicks &lt;= 0 || !effect.endsWithin(fadeTicks)) {
 *         cir.setReturnValue(1.0F);
 *         return;
 *     }
 *
 *     float remainingTicks = Math.max(0.0F, effect.getDuration() - partialTick);
 *     cir.setReturnValue(Mth.clamp(remainingTicks / fadeTicks, 0.0F, 1.0F));
 * }
 * </pre>
 *
 * <p>1.21.11 的方法名确认过是 {@code public static float GameRenderer.getNightVisionScale(LivingEntity, float)}。</p>
 */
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
