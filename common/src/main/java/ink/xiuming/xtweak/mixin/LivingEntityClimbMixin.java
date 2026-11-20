package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import ink.xiuming.xtweak.feature.ClimbAcceleration;
import ink.xiuming.xtweak.feature.ClimbableNoSlowdown;
import ink.xiuming.xtweak.feature.LadderAutoHang;
import ink.xiuming.xtweak.feature.NoDriftMomentum;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

@Mixin(LivingEntity.class)
public abstract class LivingEntityClimbMixin
{
    @Unique
    private int xtweak$climbUpTicks;

    @Unique
    private int xtweak$climbDownTicks;

    @Unique
    private Vec3 xtweak$climbInputMotion;

    @Shadow
    protected boolean jumping;

    @Inject(method = "handleOnClimbable", at = @At("HEAD"))
    private void xtweak$captureClimbInput(Vec3 motion, CallbackInfoReturnable<Vec3> cir)
    {
        this.xtweak$climbInputMotion = motion;
    }

    @ModifyReturnValue(method = "handleOnClimbable", at = @At("RETURN"))
    private Vec3 xtweak$modifyClimbableMovement(Vec3 vanilla)
    {
        LivingEntity self = (LivingEntity) (Object) this;

        if ((self instanceof LocalPlayer) == false)
        {
            return vanilla;
        }

        LocalPlayer player = (LocalPlayer) self;

        double x = vanilla.x;
        double y = vanilla.y;
        double z = vanilla.z;
        boolean changed = false;

        if (player.onClimbable())
        {
            Vec3 input = this.xtweak$climbInputMotion;

            if (input != null && ClimbableNoSlowdown.removesHorizontalClamp(player)
                    && (input.x != vanilla.x || input.z != vanilla.z))
            {
                x = input.x;
                z = input.z;
                changed = true;
            }

            // 攀爬逻辑修改：先决定「挂住 / Shift 下滑」的竖直分量（默认下滑 = 原版 0.15 格/tick）。
            boolean descending = false;
            boolean hangApplies = LadderAutoHang.appliesTo(player);

            if (hangApplies)
            {
                descending = LadderAutoHang.wantsDescend(player);

                double hangingY = descending
                        ? LadderAutoHang.descendY(y)
                        : LadderAutoHang.hangY(y);

                if (Math.abs(hangingY - y) > ClimbAcceleration.epsilon())
                {
                    y = hangingY;
                    changed = true;
                }
            }

            // 攀爬加速：上爬与下滑共用一条 3 秒加速曲线；下滑只在 Shift 下滑（自动挂住接管）时启用。
            if (ClimbAcceleration.isEnabled())
            {
                boolean climbingUp = descending == false && ClimbAcceleration.isActivelyClimbingUp(player, this.jumping);

                this.xtweak$climbUpTicks = ClimbAcceleration.advanceClimbUpTicks(this.xtweak$climbUpTicks, climbingUp);
                this.xtweak$climbDownTicks = ClimbAcceleration.advanceClimbDownTicks(this.xtweak$climbDownTicks, descending);

                double boostedUp = ClimbAcceleration.acceleratedY(player, this.xtweak$climbUpTicks, y);

                if (boostedUp > y + ClimbAcceleration.epsilon())
                {
                    y = boostedUp;
                    changed = true;
                }

                double boostedDown = ClimbAcceleration.acceleratedDownY(this.xtweak$climbDownTicks, y);

                if (boostedDown < y - ClimbAcceleration.epsilon())
                {
                    y = boostedDown;
                    changed = true;
                }
            }
            else
            {
                this.xtweak$climbUpTicks = 0;
                this.xtweak$climbDownTicks = 0;
            }
        }

        // 禁用漂移动量：排在所有攀爬功能之后（优先级最高），且发生在 move() 之前，
        // 所以松开方向键当 tick 就停住。默认 keep = 0，按子设置可以保留一部分残留。
        if (NoDriftMomentum.appliesTo(player, this.jumping) && NoDriftMomentum.hasHorizontalInput(player) == false)
        {
            double keep = NoDriftMomentum.retention();

            if (keep < 1.0D && (Math.abs(x) > NoDriftMomentum.EPSILON || Math.abs(z) > NoDriftMomentum.EPSILON))
            {
                x *= keep;
                z *= keep;
                changed = true;
            }
        }

        return changed ? new Vec3(x, y, z) : vanilla;
    }
}
