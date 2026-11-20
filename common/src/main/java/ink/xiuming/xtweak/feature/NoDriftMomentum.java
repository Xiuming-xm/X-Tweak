package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * 禁用漂移动量 —— 在「飞行 / 挂梯 / 空中稳定」状态下松开方向键时，把水平残留速度压到设定比例，
 * 默认 0 = 立刻停住。
 *
 * <p>漂移的来源不是某个功能「加」出来的，而是原版一直如此：每 tick 输入速度被累加进
 * deltaMovement，松开键后这段水平动量不会被清空，只会在移动结束处乘以摩擦系数
 * （陆地 / 空中 0.91、冰面 0.98），于是玩家会继续滑一段。梯子上限速只有 ±0.15/tick，
 * 但同样按 0.91 衰减，所以看起来像在冰面上；飞行速度更高，松开后滑得更远
 * 空中同时按跳跃 + 潜行时竖直速度
 * 相互抵消，水平残留依旧保留，因此也会飘。
 *
 * <p>本功能挂在 {@code LivingEntity#handleOnClimbable} 的返回点：它在 {@code move()} 之前执行，
 * 且是攀爬 / 陆行 / 飞行共用的移动收尾处，所以能立刻停住（不是等下一 tick 才停），
 * 并且在同一个回调里排在其它攀爬功能之后 → 优先级高于它们的子设置。
 * 水里 / 岩浆 / 鞘翅滑翔走的是别的移动分支，不在本功能作用范围内。
 */
public final class NoDriftMomentum
{
    public static final double EPSILON = 1.0E-6D;

    private NoDriftMomentum()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.NO_DRIFT_MOMENTUM.getBooleanValue();
    }

    public static boolean appliesTo(LocalPlayer player, boolean jumping)
    {
        if (isEnabled() == false || player == null || player.isPassenger())
        {
            return false;
        }

        // 滑墙有独立的漂移动量开关；开启时优先级高于全局「禁用漂移动量」。
        if (WallSlide.isActive() && PersonalConfig.SpecialMovement.WALL_MOMENTUM.getBooleanValue())
        {
            return false;
        }

        if (PersonalConfig.NoDriftMomentum.IN_FLIGHT.getBooleanValue() && player.getAbilities().flying)
        {
            return true;
        }

        if (PersonalConfig.NoDriftMomentum.ON_CLIMBABLE.getBooleanValue() && player.onClimbable())
        {
            return true;
        }

        return PersonalConfig.NoDriftMomentum.AIR_STABLE.getBooleanValue()
                && player.onGround() == false
                && jumping
                && player.isShiftKeyDown();
    }

    /** 额外攀爬方块不是原版 onClimbable，需要独立入口才能享受「挂梯时禁用」。 */
    public static boolean appliesToExtraClimbable(LocalPlayer player)
    {
        return isEnabled()
                && player != null
                && player.isPassenger() == false
                && PersonalConfig.NoDriftMomentum.ON_CLIMBABLE.getBooleanValue();
    }

    /** 在额外攀爬更新完竖直速度后调用：松开方向键时把水平残留压到设定比例。 */
    public static void applyToExtraClimbable(LocalPlayer player)
    {
        if (appliesToExtraClimbable(player) == false || hasHorizontalInput(player))
        {
            return;
        }

        final double keep = retention();

        if (keep >= 1.0D)
        {
            return;
        }

        final net.minecraft.world.phys.Vec3 delta = player.getDeltaMovement();

        if (Math.abs(delta.x) > EPSILON || Math.abs(delta.z) > EPSILON)
        {
            player.setDeltaMovement(delta.x * keep, delta.y, delta.z * keep);
        }
    }

    /** 拿不到输入时按「有输入」处理，避免误杀。 */
    public static boolean hasHorizontalInput(LocalPlayer player)
    {
        if (player.input == null)
        {
            return true;
        }

        return player.input.getMoveVector().length() > EPSILON;
    }

    public static double retention()
    {
        return Mth.clamp(PersonalConfig.NoDriftMomentum.RETENTION.getDoubleValue() / 100.0D, 0.0D, 1.0D);
    }
}
