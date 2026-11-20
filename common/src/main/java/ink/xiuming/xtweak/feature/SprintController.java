package ink.xiuming.xtweak.feature;

import net.minecraft.client.player.LocalPlayer;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class SprintController
{
    private static final String FEATURE_ID = "forceSprint";

    private static boolean attackKeptThisTick;

    private SprintController()
    {
    }

    public static boolean isForceSprintEnabled()
    {
        if (ConfigGate.isConfigReady() == false)
        {
            return false;
        }

        return XTweakConfigs.Features.FORCE_SPRINT.getBooleanValue();
    }

    public static boolean isNoHungerLimitEnabled()
    {
        if (ConfigGate.isConfigReady() == false)
        {
            return false;
        }

        return PersonalConfig.ForceSprint.NO_HUNGER_LIMIT.getBooleanValue();
    }

    public static boolean shouldBypassHungerLimit()
    {
        return isNoHungerLimitEnabled();
    }

    public static void markAttackKeptSprint()
    {
        attackKeptThisTick = true;
    }

    public static void onAiStepTail(LocalPlayer player)
    {
        boolean attackFallback = attackKeptThisTick;

        attackKeptThisTick = false;

        if (player == null)
        {
            return;
        }

        boolean force = isForceSprintEnabled();

        if (force == false && attackFallback == false)
        {
            return;
        }

        if (player.isSprinting())
        {
            return;
        }

        if (canSprintNow(player) == false)
        {
            return;
        }

        FeatureGuard.run(FEATURE_ID, "恢复疾跑", () ->
        {
            player.setSprinting(true);

            AttackCanSprint.resendStartSprinting(player);
        });
    }

    private static boolean canSprintNow(LocalPlayer player)
    {
        if (player.isSpectator() || player.isDeadOrDying())
        {
            return false;
        }

        if (player.isShiftKeyDown() || player.isPassenger() || player.getAbilities().flying)
        {
            return false;
        }

        return player.input != null && player.input.hasForwardImpulse();
    }
}
