package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

public final class ClimbAcceleration
{
    private static final double VANILLA_CLIMB_UP_SPEED = 0.2D;

    private static final double VANILLA_SLIDE_DOWN_SPEED = 0.15D;

    private static final int RAMP_TICKS = 60;

    private static final float MAX_ACCELERATION_PITCH = 20.0F;

    private static final double MAX_MULTIPLIER = 1.5D;

    private static final double EPSILON = 1.0E-4D;

    private ClimbAcceleration()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.SPECIAL_MOVEMENT.getBooleanValue()
                && XTweakConfigs.Features.CLIMB_ACCELERATION.getBooleanValue();
    }

    public static boolean isActivelyClimbingUp(LivingEntity entity, boolean jumping)
    {
        return entity.onClimbable() && (entity.horizontalCollision || jumping);
    }

    public static int advanceClimbUpTicks(int current, boolean climbingUp)
    {
        return climbingUp ? Math.min(current + 1, RAMP_TICKS) : 0;
    }

    
    public static int advanceClimbDownTicks(int current, boolean climbingDown)
    {
        return climbingDown ? Math.min(current + 1, RAMP_TICKS) : 0;
    }

    public static double acceleratedY(LivingEntity entity, int climbUpTicks, double vanillaY)
    {
        if (climbUpTicks <= 0 || shouldAccelerate(entity) == false)
        {
            return vanillaY;
        }

        double multiplier = Mth.clamp(PersonalConfig.ClimbAcceleration.MULTIPLIER.getDoubleValue(), 1.0D, MAX_MULTIPLIER);
        double maxSpeed = Math.max(0.0D, PersonalConfig.ClimbAcceleration.MAX_SPEED.getDoubleValue());

        double base = Math.min(VANILLA_CLIMB_UP_SPEED, maxSpeed);
        double target = Math.min(VANILLA_CLIMB_UP_SPEED * multiplier, maxSpeed);
        double want = Mth.clampedMap(climbUpTicks, 0, RAMP_TICKS, base, target);

        return Math.max(vanillaY, want);
    }

    



    public static double acceleratedDownY(int climbDownTicks, double vanillaY)
    {
        if (climbDownTicks <= 0)
        {
            return vanillaY;
        }

        double multiplier = Mth.clamp(PersonalConfig.ClimbAcceleration.MULTIPLIER.getDoubleValue(), 1.0D, MAX_MULTIPLIER);
        double maxSpeed = Math.max(0.0D, PersonalConfig.ClimbAcceleration.MAX_SPEED.getDoubleValue());

        double base = Math.min(VANILLA_SLIDE_DOWN_SPEED, maxSpeed);
        double target = Math.min(VANILLA_SLIDE_DOWN_SPEED * multiplier, maxSpeed);
        double want = Mth.clampedMap(climbDownTicks, 0, RAMP_TICKS, base, target);

        return Math.min(vanillaY, -want);
    }

    public static boolean shouldAccelerate(LivingEntity entity)
    {
        if (isEnabled() == false || entity.onClimbable() == false)
        {
            return false;
        }

        if (entity.isSuppressingSlidingDownLadder())
        {
            return false;
        }

        return entity.getXRot() <= MAX_ACCELERATION_PITCH;
    }

    public static double epsilon()
    {
        return EPSILON;
    }
}
