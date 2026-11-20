package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

public final class EntityScaleGuard
{
    private EntityScaleGuard()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ENTITY_SCALE_GUARD.getBooleanValue();
    }

    public static double limit()
    {
        return Math.max(8, PersonalConfig.EntityScaleGuard.LIMIT.getIntegerValue());
    }

    public static boolean shouldSkip(Entity entity)
    {
        if (isEnabled() == false || entity == null)
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && entity == minecraft.player)
        {
            return false;
        }

        try
        {
            AABB box = entity.getBoundingBox();

            if (box == null)
            {
                return false;
            }

            double limit = limit();

            return box.getXsize() > limit || box.getYsize() > limit || box.getZsize() > limit;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }
}