package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.util.Mth;

public final class UnlockedCamera
{
    public static final String FEATURE_ID = "unlockedCamera";

    public static final float VANILLA_LIMIT = 90.0F;

    private static final float HARD_MAX_LIMIT = 1800.0F;

    private UnlockedCamera()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.UNLOCKED_CAMERA.getBooleanValue();
    }

    public static float pitchLimit()
    {
        int configured = PersonalConfig.UnlockedCamera.PITCH_LIMIT.getIntegerValue();

        return Mth.clamp((float) configured, VANILLA_LIMIT, HARD_MAX_LIMIT);
    }

    public static float clampPitch(float pitch)
    {
        float limit = pitchLimit();

        if (limit <= 360.0F)
        {
            pitch = pitch % 360.0F;
        }

        return Mth.clamp(pitch, -limit, limit);
    }
}
