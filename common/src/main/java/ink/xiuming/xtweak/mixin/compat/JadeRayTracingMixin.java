package ink.xiuming.xtweak.mixin.compat;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.easter.GlitchState;

/**
 * 玉（Jade）兼容：污染源玩家不再成为 Jade 的目标。
 *
 * <p>Jade 有自己的射线判定 {@code RayTracing.canBeTarget}（不走原版
 * {@code EntitySelector.CAN_BE_PICKED}），所以需要在它的入口直接拒绝。
 * 目标类/方法是 Jade 自己的命名，必须 {@code remap = false}；用 {@code @Pseudo} +
 * {@code require = 0} 保证没装 Jade 或版本改动时静默跳过，不会崩游戏。</p>
 */
@Pseudo
@Mixin(targets = "snownee.jade.overlay.RayTracing")
public abstract class JadeRayTracingMixin
{
    @Inject(method = "canBeTarget", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void xtweak$hidePollutionTarget(Entity target, Entity viewer, CallbackInfoReturnable<Boolean> cir)
    {
        if (GlitchState.shouldHideEntity(target))
        {
            cir.setReturnValue(false);
        }
    }
}