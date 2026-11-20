package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class LocalFlightState
{

    private static final int ABILITY_ECHO_WINDOW = 20;

    private static LocalPlayer lastSeenPlayer;

    private static boolean desiredMayfly;

    private static int lastAbilityEditTick = -1000;

    private static boolean abilityPacketScheduled;

    private static int lastAppliedState;

    private static boolean lastConfigEnabled;
    private LocalFlightState()
    {
    }


    public static void onLevelOrPlayerChanged()
    {
        LocalPlayer player = currentPlayer();

        if (player == lastSeenPlayer)
        {
            return;
        }

        resetForNewContext(player);
    }

    public static void onClientTick()
    {
        LocalPlayer player = currentPlayer();
        Minecraft mc = Minecraft.getInstance();

        AntiCheatFlightCompat.onClientTick(mc, player);

        if (player == null)
        {
            if (lastSeenPlayer != null)
            {
                resetForNewContext(null);
            }

            return;
        }

        if (player != lastSeenPlayer)
        {
            resetForNewContext(player);
            XtweakLog.onStateChange("localFlight.context", FEATURE, "重建状态",
                    System.identityHashCode(player),
                    "检测到玩家实例更换（换维度 / 重生 / 重进世界）—— 已重建客户端飞行状态，用户飞行意图保留");
        }

        syncUserToggle();

        if (desiredMayfly && mc.level != null && mc.isPaused() == false
                && shouldForceFly(player))
        {
            applyMayfly(player, true);
        }

        LocalNoFall.onClientTick(player);
    }

    public static boolean handleServerAbilities(boolean serverMayfly)
    {
        LocalPlayer player = currentPlayer();

        if (serverMayfly)
        {
            lastSeenPlayer = player;
            return false;
        }

        if (desiredMayfly == false)
        {
            return false;
        }

        int tick = player == null ? 0 : player.tickCount;
        boolean freshPlayer = player != lastSeenPlayer;
        boolean recentEdit = freshPlayer == false && tick - lastAbilityEditTick <= ABILITY_ECHO_WINDOW;

        if (freshPlayer || recentEdit)
        {
            XtweakLog.debug(FEATURE, "能力包", "收到 mayfly=false，判为回声（freshPlayer={}，距上次改写 {} tick），不撤销意图",
                    freshPlayer, tick - lastAbilityEditTick);
            return false;
        }

        if (PersonalConfig.LocalFlight.Flight.REVOKE_ON_SERVER_FALSE.getBooleanValue())
        {
                return true;
        }

        XtweakLog.debug(FEATURE, "能力包", "服务端收回飞行权限，但子设置要求不跟随（继续按客户端意图飞行）");
        return false;
    }

    private static void syncUserToggle()
    {
        boolean configEnabled = isEnabled();

        if (configEnabled == lastConfigEnabled)
        {
            return;
        }

        lastConfigEnabled = configEnabled;
        setDesiredMayfly(configEnabled);
    }

    public static void setDesiredMayfly(boolean value)
    {
        desiredMayfly = value;
        abilityPacketScheduled = false;
        lastAppliedState = 0;

        LocalPlayer player = currentPlayer();

        if (player == null)
        {
            return;
        }

        if (value == false)
        {
            player.getAbilities().flying = false;
        }

        applyMayfly(player, value);
        lastSeenPlayer = player;
    }

    public static boolean isDesiredMayfly()
    {
        return desiredMayfly;
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CLIENT_FLIGHT.getBooleanValue();
    }


    private static void resetForNewContext(LocalPlayer player)
    {
        lastSeenPlayer = player;
        abilityPacketScheduled = false;
        lastAbilityEditTick = -1000;
        lastAppliedState = 0;
    }

    private static boolean shouldForceFly(LocalPlayer player)
    {
        if (player.isCreative() || player.isSpectator() || player.isPassenger())
        {
            return false;
        }

        return player.isAlive();
    }

    private static void applyMayfly(LocalPlayer player, boolean value)
    {
        var abilities = player.getAbilities();

        if (abilities.mayfly == value)
        {
            return;
        }

        abilities.mayfly = value;
        lastAbilityEditTick = player.tickCount;

        if (lastAppliedState != (value ? 1 : 2))
        {
            lastAppliedState = value ? 1 : 2;
            XtweakLog.onStateChange("localFlight.mayfly", FEATURE, "施加飞行",
                    lastAppliedState,
                    "客户端飞行已{}（mayfly={}）", value ? "开启" : "关闭", value);
        }

        if (value && abilityPacketScheduled == false)
        {
            abilityPacketScheduled = true;
            player.onUpdateAbilities();
        }
    }

    private static LocalPlayer currentPlayer()
    {
        try
        {
            return Minecraft.getInstance().player;
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static final String FEATURE = "客户端飞行";
}
