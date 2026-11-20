package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class MultiDirectionalMovement
{
    private static final double EPSILON = 1.0E-5D;

    private MultiDirectionalMovement()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.SPECIAL_MOVEMENT.getBooleanValue()
                && XTweakConfigs.Features.MULTI_DIRECTIONAL_MOVEMENT.getBooleanValue();
    }

    public static boolean isCheatMode()
    {
        return PersonalConfig.MultiDirectionalMovement.CHEAT_MODE.getBooleanValue();
    }

    public static boolean usesPerDirectionSettings()
    {
        return isCheatMode() && getSettingType() == ConfigEnums.DirectionalSpeedSettingType.DIRECTIONAL;
    }

    public static ConfigEnums.DirectionalSpeedSettingType getSettingType()
    {
        Object value = PersonalConfig.MultiDirectionalMovement.SETTING_TYPE.getOptionListValue();

        return value instanceof ConfigEnums.DirectionalSpeedSettingType type
                ? type
                : ConfigEnums.DirectionalSpeedSettingType.OMNI;
    }

    public static double unifiedMultiplier()
    {
        return isCheatMode() ? PersonalConfig.MultiDirectionalMovement.MULTI_DIRECTIONAL_SHARED_SPEED.getDoubleValue() : 1.0D;
    }

    public static boolean hasCustomSpeed()
    {
        if (isCheatMode() == false)
        {
            return false;
        }

        if (usesPerDirectionSettings() == false)
        {
            return !isNear(unifiedMultiplier(), 1.0D);
        }

        return !isNear(PersonalConfig.MultiDirectionalMovement.FORWARD_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.BACKWARD_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.LEFT_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.RIGHT_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.FORWARD_LEFT_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.FORWARD_RIGHT_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.BACKWARD_LEFT_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.BACKWARD_RIGHT_MULTIPLIER.getDoubleValue(), 1.0D);
    }

    public static double directionMultiplier(double forward, double side)
    {
        if (usesPerDirectionSettings() == false)
        {
            return unifiedMultiplier();
        }

        boolean movingForward = forward > EPSILON;
        boolean movingBackward = forward < -EPSILON;
        boolean movingLeft = side > EPSILON;
        boolean movingRight = side < -EPSILON;

        if (movingForward && movingLeft)
        {
            return PersonalConfig.MultiDirectionalMovement.FORWARD_LEFT_MULTIPLIER.getDoubleValue();
        }
        if (movingForward && movingRight)
        {
            return PersonalConfig.MultiDirectionalMovement.FORWARD_RIGHT_MULTIPLIER.getDoubleValue();
        }
        if (movingBackward && movingLeft)
        {
            return PersonalConfig.MultiDirectionalMovement.BACKWARD_LEFT_MULTIPLIER.getDoubleValue();
        }
        if (movingBackward && movingRight)
        {
            return PersonalConfig.MultiDirectionalMovement.BACKWARD_RIGHT_MULTIPLIER.getDoubleValue();
        }
        if (movingBackward)
        {
            return PersonalConfig.MultiDirectionalMovement.BACKWARD_MULTIPLIER.getDoubleValue();
        }
        if (movingLeft)
        {
            return PersonalConfig.MultiDirectionalMovement.LEFT_MULTIPLIER.getDoubleValue();
        }
        if (movingRight)
        {
            return PersonalConfig.MultiDirectionalMovement.RIGHT_MULTIPLIER.getDoubleValue();
        }

        return PersonalConfig.MultiDirectionalMovement.FORWARD_MULTIPLIER.getDoubleValue();
    }

    public static boolean hasMovementInput(double forward, double side)
    {
        return (forward * forward + side * side) > 1.0E-7D;
    }

    private static boolean isNear(double a, double b)
    {
        return Math.abs(a - b) < EPSILON;
    }
}
