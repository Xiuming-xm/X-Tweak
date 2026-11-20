package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * 攀爬逻辑修改（配置键仍是 ladderAutoHang，显示名已改为「攀爬逻辑修改」）——
 * 在所有可攀爬方块（梯子 / 藤蔓 / 脚手架等）上自动获得「按住 Shift」的防下滑效果，
 * 但不需要真的蹲下。
 *
 * <p>原版逻辑在 {@code LivingEntity#handleOnClimbable(Vec3)}：可攀爬时先把竖直速度夹到
 * {@code [-0.15, +∞)}，然后只有当 {@code isSuppressingSlidingDownLadder()}（1.21.11 的
 * {@code LivingEntity} 实现就是 {@code isShiftKeyDown()}）为真时，才把向下的分量清成 0。
 * 也就是说「在梯子上不下滑」= 按住 Shift。本功能在客户端攀爬移动的返回点上直接改写竖直
 * 分量：没按 Shift 时把负竖直速度清零（挂住），按住 Shift 时按设定速度下滑（因为「停住」
 * 已经被自动接管，Shift 改作下滑键）。
 *
 * <p>下滑速度默认取原版自由下滑的终端速度 0.15 格/tick（3 格/秒）。脚手架不再按原版豁免：
 * 原版在脚手架上按 Shift 本来就是缓降，接管后行为基本一致，并且同样能自动挂住。
 */
public final class LadderAutoHang
{
    private static final double MIN_DESCEND_SPEED = 0.05D;

    private static final double MAX_DESCEND_SPEED = 0.30D;

    private LadderAutoHang()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.LADDER_AUTO_HANG.getBooleanValue();
    }

    /**
     * 只有本地玩家、真正贴在可攀爬方块上，并且没有处于飞行 / 鞘翅 / 骑乘 / 旁观状态时才接管；
     * 其余情况一律回落到原版。
     */
    public static boolean appliesTo(LocalPlayer player)
    {
        if (isEnabled() == false || player == null || player.onClimbable() == false)
        {
            return false;
        }

        return player.getAbilities().flying == false
                && player.isFallFlying() == false
                && player.isPassenger() == false
                && player.isSpectator() == false;
    }

    /** 开启「Shift 下滑」且玩家真的按着 Shift 时走下滑分支，否则走挂住分支。 */
    public static boolean wantsDescend(LocalPlayer player)
    {
        return PersonalConfig.LadderAutoHang.SHIFT_DESCEND.getBooleanValue() && player.isShiftKeyDown();
    }

    /** 额外攀爬方块联动：开启后，贴住白名单方块的竖直速度也交给自动挂住 / Shift 下滑处理。 */
    public static boolean linksExtraClimbable()
    {
        return PersonalConfig.LadderAutoHang.LINK_EXTRA_CLIMBABLE.getBooleanValue();
    }

    public static double extraClimbableY(LocalPlayer player, double vanillaY)
    {
        if (isEnabled() == false || linksExtraClimbable() == false)
        {
            return vanillaY;
        }

        return wantsDescend(player) ? descendY(vanillaY) : hangY(vanillaY);
    }

    public static double hangY(double vanillaY)
    {
        return vanillaY < 0.0D ? 0.0D : vanillaY;
    }

    public static double descendY(double vanillaY)
    {
        double speed = Mth.clamp(PersonalConfig.LadderAutoHang.DESCEND_SPEED.getDoubleValue(),
                MIN_DESCEND_SPEED, MAX_DESCEND_SPEED);

        return Math.min(vanillaY, -speed);
    }
}
