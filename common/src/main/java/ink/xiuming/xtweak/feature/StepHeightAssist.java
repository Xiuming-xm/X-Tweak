package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class StepHeightAssist
{
    private static final String FEATURE = "步高增强";

    private static final String FEATURE_ID = "stepHeight";

    private static final double MAX_STEP_HEIGHT_NO_CHEAT = 1.0D;

    private static final double MAX_STEP_HEIGHT_CHEAT = 5.0D;

    private static final double MIN_STEP_HEIGHT = 0.0D;

    private static final double EPSILON = 1.0E-6D;

    private static LocalPlayer trackedPlayer;

    private static double originalBaseValue = Double.NaN;

    private static boolean overridden;

    private static boolean lastCheatMode;

    private static boolean cheatModeSeen;

    private StepHeightAssist()
    {
    }

    public static double maxStepHeight()
    {
        return PersonalConfig.StepHeight.CHEAT_MODE.getBooleanValue()
                ? MAX_STEP_HEIGHT_CHEAT
                : MAX_STEP_HEIGHT_NO_CHEAT;
    }

    public static boolean clampConfiguredHeightToCurrentRange()
    {
        double value = PersonalConfig.StepHeight.HEIGHT.getDoubleValue();
        boolean cheatMode = PersonalConfig.StepHeight.CHEAT_MODE.getBooleanValue();

        double target = cheatMode
                ? Mth.clamp(value, MIN_STEP_HEIGHT, MAX_STEP_HEIGHT_CHEAT)
                : MAX_STEP_HEIGHT_NO_CHEAT;

        if (Math.abs(target - value) > EPSILON)
        {
            PersonalConfig.StepHeight.HEIGHT.setDoubleValue(target);
            XtweakLog.debug(FEATURE, cheatMode ? "档位钳制" : "非作弊锁定",
                    "步高 {} → {}（{}）", value, target,
                    cheatMode
                            ? "超出作弊档区间 [" + MIN_STEP_HEIGHT + ", " + MAX_STEP_HEIGHT_CHEAT + "]，已钳制"
                            : "不开启作弊模式时步高锁定为 1.0");

            return true;
        }

        return false;
    }

    public static void onClientTick()
    {
        FeatureGuard.run(FEATURE_ID, "每 tick 同步步高", StepHeightAssist::tickInternal);
    }

    private static void tickInternal()
    {
        syncCheatModeRange();

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null)
        {
            trackedPlayer = null;
            originalBaseValue = Double.NaN;
            overridden = false;
            return;
        }

        AttributeInstance attribute = player.getAttribute(Attributes.STEP_HEIGHT);

        if (attribute == null)
        {
            return;
        }

        if (player != trackedPlayer)
        {
            trackedPlayer = player;
            originalBaseValue = attribute.getBaseValue();
            overridden = false;
            XtweakLog.debug(FEATURE, "记录原值", "玩家实例变化 → 记录步高原值 {}（关闭功能时按它还原）", originalBaseValue);
        }

        if (isActive(player))
        {
            double target = Mth.clamp(PersonalConfig.StepHeight.HEIGHT.getDoubleValue(),
                    MIN_STEP_HEIGHT, maxStepHeight());

            if (Math.abs(attribute.getBaseValue() - target) > EPSILON)
            {
                attribute.setBaseValue(target);
                overridden = true;
                XtweakLog.debugOnStateChange("stepHeight.applied", FEATURE, "写入步高", target,
                        "步高设为 {}（已按当前档位上限钳制）", target);
            }
        }
        else if (overridden)
        {
            attribute.setBaseValue(originalBaseValue);
            overridden = false;
            XtweakLog.debugOnStateChange("stepHeight.applied", FEATURE, "还原步高", "restored",
                    "步高还原为 {}（功能未生效 / 已关闭）", originalBaseValue);
        }
    }

    private static void syncCheatModeRange()
    {
        boolean cheatMode = PersonalConfig.StepHeight.CHEAT_MODE.getBooleanValue();

        if (cheatModeSeen == false || cheatMode != lastCheatMode)
        {
            cheatModeSeen = true;
            lastCheatMode = cheatMode;

            clampConfiguredHeightToCurrentRange();
        }
    }

    private static boolean isActive(LocalPlayer player)
    {
        if (XTweakConfigs.Features.SPECIAL_MOVEMENT.getBooleanValue() == false
                || XTweakConfigs.Features.STEP_HEIGHT.getBooleanValue() == false)
        {
            return false;
        }

        boolean sneaking = player.isShiftKeyDown();
        ConfigEnums.StepHeightTiming timing = (ConfigEnums.StepHeightTiming) PersonalConfig.StepHeight.ACTIVE_WHEN.getOptionListValue();

        if (timing == ConfigEnums.StepHeightTiming.SNEAKING)
        {
            return sneaking;
        }

        if (timing == ConfigEnums.StepHeightTiming.NOT_SNEAKING)
        {
            return sneaking == false;
        }

        return true;
    }
}
