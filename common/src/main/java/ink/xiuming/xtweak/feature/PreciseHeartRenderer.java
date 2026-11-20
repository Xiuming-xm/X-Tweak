package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

public final class PreciseHeartRenderer
{
    public static final int HEART_SIZE = 9;

    public static final int HEART_SEPARATION = 8;

    public static final int HEART_CONTENT_LEFT = 1;

    public static final int HEART_CONTENT_WIDTH = 7;

    private static final int HEARTS_PER_ROW = 10;

    private static final int Y_TOLERANCE = 2;

    private static final float FRACTION_EPSILON = 0.05F;

    private static boolean logged = false;


    private static boolean active = false;
    private static boolean healthTargetValid = false;
    private static int healthTargetX = -1;
    private static int healthTargetY = -1;
    private static float healthTargetFraction = 0.0F;
    private static boolean absorptionTargetValid = false;
    private static int absorptionTargetX = -1;
    private static int absorptionTargetY = -1;
    private static float absorptionTargetFraction = 0.0F;

    private PreciseHeartRenderer()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.PARTIAL_HEARTS.getBooleanValue();
    }

    public static boolean isActive()
    {
        return active;
    }

    public static float fractionOf(float health)
    {
        if (health <= 0.0F)
        {
            return 0.0F;
        }

        float rest = health % 2.0F;

        if (rest < FRACTION_EPSILON || rest >= 2.0F - FRACTION_EPSILON)
        {
            return 0.0F;
        }

        return rest / 2.0F;
    }

    public static int heartX(int leftX, int index)
    {
        return leftX + (index % HEARTS_PER_ROW) * HEART_SEPARATION;
    }

    public static int heartY(int baseY, int rowSpacing, int index)
    {
        return baseY - (index / HEARTS_PER_ROW) * rowSpacing;
    }

    public static void beginPass(Player player, int leftX, int baseY, int rowSpacing, float maxHealth)
    {
        healthTargetValid = false;
        absorptionTargetValid = false;

        if (isEnabled() == false)
        {
            active = false;
            return;
        }

        active = true;

        if (logged == false)
        {
            logged = true;
            XtweakLog.debug("更精细的显示生命值", "首次生效",
                    "最后一颗心按实际比例裁切（纯客户端，只改 HUD 绘制；本会话只打这一条）");
        }

        int heartSlots = (int) Math.ceil(maxHealth / 2.0);

        float health = player.getHealth();
        float healthFraction = fractionOf(health);

        if (healthFraction > 0.0F)
        {
            int index = (int) (health / 2.0F);

            if (index >= 0 && index < heartSlots)
            {
                healthTargetValid = true;
                healthTargetX = heartX(leftX, index);
                healthTargetY = heartY(baseY, rowSpacing, index);
                healthTargetFraction = healthFraction;
            }
        }

        if (PersonalConfig.PreciseHeartBar.ABSORPTION.getBooleanValue())
        {
            float absorption = player.getAbsorptionAmount();
            float absorptionFraction = fractionOf(absorption);

            if (absorptionFraction > 0.0F)
            {
                int index = heartSlots + (int) (absorption / 2.0F);

                absorptionTargetValid = true;
                absorptionTargetX = heartX(leftX, index);
                absorptionTargetY = heartY(baseY, rowSpacing, index);
                absorptionTargetFraction = absorptionFraction;
            }
        }
    }

    public static void endPass()
    {
        active = false;
        healthTargetValid = false;
        absorptionTargetValid = false;
    }

    public static int clipWidthFor(Identifier sprite, int x, int y)
    {
        if (active == false)
        {
            return -1;
        }

        if (healthTargetValid && matchesTarget(healthTargetX, healthTargetY, x, y))
        {
            return clipWidth(sprite, healthTargetFraction);
        }

        if (absorptionTargetValid && matchesTarget(absorptionTargetX, absorptionTargetY, x, y))
        {
            return clipWidth(sprite, absorptionTargetFraction);
        }

        return -1;
    }

    private static boolean matchesTarget(int targetX, int targetY, int x, int y)
    {
        return x == targetX && Math.abs(y - targetY) <= Y_TOLERANCE;
    }

    private static int clipWidth(Identifier sprite, float fraction)
    {
        String path = sprite.getPath();

        if (path.startsWith("hud/heart/") == false || path.contains("container"))
        {
            return -1;
        }

        if (fraction <= 0.0F)
        {
            return -1;
        }

        int pixels = HEART_CONTENT_LEFT + Math.round(HEART_CONTENT_WIDTH * fraction);

        if (pixels >= HEART_CONTENT_LEFT + HEART_CONTENT_WIDTH)
        {
            return -1;
        }

        int minimum = PersonalConfig.PreciseHeartBar.MIN_PIXELS.getIntegerValue();

        if (minimum > 0 && HEART_CONTENT_LEFT + minimum > pixels)
        {
            pixels = HEART_CONTENT_LEFT + minimum;
        }

        if (pixels >= HEART_CONTENT_LEFT + HEART_CONTENT_WIDTH)
        {
            return -1;
        }

        return Math.max(0, pixels);
    }
}
