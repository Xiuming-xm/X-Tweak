package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class AutoFlipControls
{
    public static final String FEATURE_ID = "unlockedCamera";

    private AutoFlipControls()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.UNLOCKED_CAMERA.getBooleanValue()
                && PersonalConfig.UnlockedCamera.AUTO_FLIP.getBooleanValue();
    }

    public static boolean isInverted(Entity entity)
    {
        return Mth.cos(entity.getXRot() * Mth.DEG_TO_RAD) < 0.0F;
    }

    public static Vec3 compensateLookAngle(LivingEntity entity, Vec3 lookAngle)
    {
        if (lookAngle == null || (entity instanceof LocalPlayer) == false)
        {
            return lookAngle;
        }

        if (isEnabled() == false || entity.isFallFlying() == false || isInverted(entity) == false)
        {
            return lookAngle;
        }

        return new Vec3(-lookAngle.x, lookAngle.y, -lookAngle.z);
    }

    public static double adjustYawDelta(LocalPlayer player, double yawDelta)
    {
        if (player == null || isEnabled() == false)
        {
            return yawDelta;
        }

        if (player.isFallFlying() == false || isInverted(player) == false)
        {
            return yawDelta;
        }

        return -yawDelta;
    }
}
