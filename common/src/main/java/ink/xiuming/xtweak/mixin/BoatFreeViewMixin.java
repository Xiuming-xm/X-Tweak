package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;

/**
 * 解除船转向视角限制（1.21.11 分支）。
 *
 * <p>原实现（1.21.11 路径）：</p>
 * 
 *
 * <p>1.21.11 的 {@code AbstractBoat.clampRotation(Entity)} 字节码里确实只有一处
 * {@code Mth.clamp(FFF)F}（偏移 28），所以 Redirect 能精确命中。</p>
 */
@Mixin(AbstractBoat.class)
public abstract class BoatFreeViewMixin
{
    @Redirect(
            method = "clampRotation",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(FFF)F")
    )
    private float xtweak$freeBoatView(float value, float min, float max, Entity passenger)
    {
        float clamped = Mth.clamp(value, min, max);

        if (XTweakConfigs.Features.BOAT_VIEW_360.getBooleanValue() && passenger instanceof Player)
        {
            // 不让身体跟着被限制的视角走，否则松手时会猛回弹
            if (clamped != value)
            {
                passenger.setYBodyRot(passenger.getViewYRot(1.0F) - clamped);
            }

            return value;
        }

        return clamped;
    }
}
