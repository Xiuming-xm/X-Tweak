package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.world.entity.LivingEntity;

public final class ClimbableNoSlowdown
{
    private ClimbableNoSlowdown()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CLIMBABLE_NO_SLOWDOWN.getBooleanValue();
    }

    public static boolean removesHorizontalClamp(LivingEntity entity)
    {
        return isEnabled() && entity.isSuppressingSlidingDownLadder() == false;
    }
}
