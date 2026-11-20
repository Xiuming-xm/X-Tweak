package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;

public final class LocalNoFall
{
    private static final String FEATURE = "落地无伤";

    private static final ThreadLocal<Boolean> SENDING_POSITION = new ThreadLocal<>();

    private static LocalPlayer trackedPlayer;

    private LocalNoFall()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.NO_FALL_DAMAGE.getBooleanValue();
    }


    public static void setSendingPosition(boolean sending)
    {
        if (sending && isEnabled() == false)
        {
            return;
        }

        if (sending)
        {
            SENDING_POSITION.set(Boolean.TRUE);
        }
        else
        {
            SENDING_POSITION.remove();
        }
    }

    public static boolean isSendingPosition()
    {
        return SENDING_POSITION.get() == Boolean.TRUE;
    }

    public static boolean packetOnGround(LocalPlayer self)
    {
        if (self == null)
        {
            return false;
        }

        if (isSendingPosition() && shouldFakeGround(self))
        {
            return true;
        }


        return self.onGround();
    }

    public static boolean shouldFakeGround(LocalPlayer player)
    {
        if (isEnabled() == false)
        {
            return false;
        }

        if (PersonalConfig.LocalFlight.NoFall.SERVER_PACKET.getBooleanValue() == false)
        {
            return false;
        }

        if (player.isPassenger() || player.isFallFlying() || player.isInWater()
                || player.isInLava() || player.isSwimming() || player.onClimbable())
        {
            return false;
        }

        if (baseOnGround(player))
        {
            return false;
        }

        return player.getDeltaMovement().y < 0.0D;
    }

    private static boolean baseOnGround(LocalPlayer player)
    {
        return player.onGround();
    }

    public static void onClientTick(LocalPlayer player)
    {
        if (player != trackedPlayer)
        {
            boolean hadTracked = trackedPlayer != null;
            trackedPlayer = player;

            if (hadTracked && isEnabled())
            {
                XtweakLog.debug(FEATURE, "重建状态", "玩家实例更换 —— 落地无伤的跟踪状态已重建");
            }
        }

        if (isEnabled() == false)
        {
            return;
        }

        if (PersonalConfig.LocalFlight.NoFall.LOCAL_FALL_DISTANCE.getBooleanValue())
        {
            resetLocalFallDistance(player);
        }
    }

    public static void resetLocalFallDistance(LocalPlayer player)
    {
        if (player.fallDistance > 0.0D)
        {
            player.fallDistance = 0.0D;
        }
    }
}
