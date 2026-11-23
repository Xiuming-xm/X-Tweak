package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
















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

    
    public static boolean wantsDescend(LocalPlayer player)
    {
        return PersonalConfig.LadderAutoHang.SHIFT_DESCEND.getBooleanValue() && player.isShiftKeyDown();
    }

    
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
