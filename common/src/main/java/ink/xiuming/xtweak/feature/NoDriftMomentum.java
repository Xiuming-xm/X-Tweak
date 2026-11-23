package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

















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

    
    public static boolean appliesToExtraClimbable(LocalPlayer player)
    {
        return isEnabled()
                && player != null
                && player.isPassenger() == false
                && PersonalConfig.NoDriftMomentum.ON_CLIMBABLE.getBooleanValue();
    }

    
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
