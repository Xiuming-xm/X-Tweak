package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import ink.xiuming.xtweak.feature.easter.GlitchState;

/**
 * 污染源玩家隐藏 nametag。
 *
 * <p>注意：玩家名牌子真正走的是 {@link LivingEntityRenderer#shouldShowName} 对
 * {@code EntityRenderer.shouldShowName} 的覆盖（虚分派），只注入父类不会生效。</p>
 */
@Mixin(LivingEntityRenderer.class)
public abstract class EntityNameTagHideMixin
{
    @Inject(
            method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z",
            at = @At("HEAD"), cancellable = true)
    private void xtweak$hidePollutionNameTag(LivingEntity entity, double distance, CallbackInfoReturnable<Boolean> cir)
    {
        if (entity instanceof Player && GlitchState.shouldHideEntity(entity))
        {
            cir.setReturnValue(false);
        }
    }
}