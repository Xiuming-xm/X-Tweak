package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class AntiCheatFlightCompat
{
    private static final double SERVER_FALL_THRESHOLD = 0.03125D;

    private static int fallCounter;

    private static int restoreTicks;

    private static boolean loggedEnter;

    private static boolean loggedFall;

    private AntiCheatFlightCompat()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CLIENT_FLIGHT.getBooleanValue()
                && PersonalConfig.LocalFlight.Flight.ANTI_CHEAT_COMPAT.getBooleanValue();
    }

    public static void onClientTick(Minecraft minecraft, LocalPlayer player)
    {
        if (minecraft == null || player == null || player.getAbilities() == null)
        {
            return;
        }

        if (loggedEnter == false)
        {
            loggedEnter = true;
            XtweakLog.info("反作弊兼容", "进入", "开关=" + isEnabled()
                    + " flying=" + player.getAbilities().flying
                    + " mayfly=" + player.getAbilities().mayfly
                    + " onGround=" + player.onGround()
                    + " y=" + String.format("%.2f", player.getY()));
        }

        if (isEnabled() == false || player.getAbilities().flying == false || player.onGround())
        {
            fallCounter = 0;
            restoreTicks = 0;
            return;
        }

        if (minecraft.options != null && minecraft.options.keyJump != null
                && minecraft.options.keyJump.isDown())
        {
            return;
        }

        int interval = Math.max(5, PersonalConfig.LocalFlight.Flight.ANTI_CHEAT_INTERVAL.getIntegerValue());

        double distance = Math.min(0.08D, Math.max(SERVER_FALL_THRESHOLD + 0.005D,
                PersonalConfig.LocalFlight.Flight.ANTI_CHEAT_DISTANCE.getDoubleValue()));

        boolean restore = PersonalConfig.LocalFlight.Flight.ANTI_CHEAT_RESTORE.getBooleanValue();

        if (++fallCounter >= interval)
        {
            fallCounter = 0;
            player.setPos(player.getX(), player.getY() - distance, player.getZ());
            restoreTicks = restore ? Math.max(0, interval - 1) : 0;

            if (loggedFall == false)
            {
                loggedFall = true;
                XtweakLog.info("反作弊兼容", "生效", "首次下沉 " + String.format("%.3f", distance)
                        + " 格（间隔 " + interval + " tick）→ y=" + String.format("%.2f", player.getY()));
            }

            return;
        }

        if (restoreTicks > 0)
        {
            restoreTicks--;
            double step = distance / Math.max(1, interval - 1);
            player.setPos(player.getX(), player.getY() + step, player.getZ());
        }
    }
}