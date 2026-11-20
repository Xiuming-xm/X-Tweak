package ink.xiuming.xtweak.feature.display;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;

public final class TeleportFade
{
    private static final long MAX_HOLD_MS = 1200L;

    private static final long MIN_REHOLD_GAP_MS = 1000L;

    private static final int MIN_TICKS_IN_WORLD = 60;

    private static final long JOIN_GRACE_MS = 2000L;

    private static final long VEHICLE_GRACE_MS = 1500L;

    private static final double ENDER_PEARL_MAX_BLOCKS = 64.0D;

    private static final double SMALL_TELEPORT_BLOCKS = 8.0D;

    private static Object lastVehicle;

    private static long lastVehicleChangeAt;

    private static boolean lastVehicleWereNull = true;

    private static long worldSince;

    private static int fadeLogs;

    private enum Phase
    {
        NONE,
        FADE_IN,
        HOLD,
        FADE_OUT
    }

    private static Phase phase = Phase.NONE;

    private static long phaseStart;

    private static ClientboundPlayerPositionPacket pending;

    private static long pendingSince;

    private static long lastAppliedAt;

    private static boolean applying;

    private TeleportFade()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.TELEPORT_FADE.getBooleanValue();
    }


    private static long fadeInMs()
    {
        return Math.max(0L, PersonalConfig.TeleportFade.FADE_IN_MS.getIntegerValue());
    }

    private static long holdMs()
    {
        return Math.max(0L, PersonalConfig.TeleportFade.HOLD_MS.getIntegerValue());
    }

    private static long fadeOutMs()
    {
        return Math.max(50L, PersonalConfig.TeleportFade.FADE_MS.getIntegerValue());
    }


    public static boolean holdTeleport(ClientboundPlayerPositionPacket packet)
    {
        if (applying)
        {
            return false;
        }

        if (isEnabled() == false || packet == null)
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.level == null || minecraft.player == null)
        {
            return false;
        }

        if (minecraft.player.tickCount < MIN_TICKS_IN_WORLD)
        {
            return false;
        }

        if (worldSince == 0L || System.currentTimeMillis() - worldSince < JOIN_GRACE_MS)
        {
            return false;
        }

        if (justChangedVehicle())
        {
            return false;
        }

        if (isSmallMove(minecraft, packet))
        {
            return false;
        }

        if (PersonalConfig.TeleportFade.ENDER_PEARL.getBooleanValue() == false
                && isEnderPearlLikeMove(minecraft, packet))
        {
            return false;
        }

        long fadeIn = fadeInMs();

        if (fadeIn <= 0L)
        {
            if (phase == Phase.NONE)
            {
                phase = holdMs() > 0L ? Phase.HOLD : Phase.FADE_OUT;
                phaseStart = System.currentTimeMillis();
            }

            return false;
        }

        if (lastAppliedAt != 0L && System.currentTimeMillis() - lastAppliedAt < MIN_REHOLD_GAP_MS)
        {
            return false;
        }

        if (pending == null)
        {
            pendingSince = System.currentTimeMillis();
        }

        pending = packet;
        phase = Phase.FADE_IN;
        phaseStart = System.currentTimeMillis();

        if (fadeLogs < 3)
        {
            fadeLogs++;
            ink.xiuming.xtweak.feature.XtweakLog.info("传送淡入淡出", "开始",
                    "扣住位置包，准备淡入 {}ms（第 {} 次，仅前 3 次会记日志）", fadeIn, fadeLogs);
        }

        return true;
    }

    private static boolean justChangedVehicle()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null)
        {
            return false;
        }

        Object vehicle = minecraft.player.getVehicle();
        long now = System.currentTimeMillis();

        if (vehicle != lastVehicle)
        {
            lastVehicle = vehicle;
            lastVehicleChangeAt = now;

            if (vehicle == null && lastVehicleWereNull)
            {
                return false;
            }

            lastVehicleWereNull = vehicle == null;

            return true;
        }

        lastVehicleWereNull = vehicle == null;

        return lastVehicleChangeAt != 0L && now - lastVehicleChangeAt < VEHICLE_GRACE_MS;
    }

    private static boolean isSmallMove(Minecraft minecraft, ClientboundPlayerPositionPacket packet)
    {
        try
        {
            var change = packet.change();
            double dx = Math.abs(change.position().x - minecraft.player.getX());
            double dy = Math.abs(change.position().y - minecraft.player.getY());
            double dz = Math.abs(change.position().z - minecraft.player.getZ());

            return dx < SMALL_TELEPORT_BLOCKS && dy < SMALL_TELEPORT_BLOCKS && dz < SMALL_TELEPORT_BLOCKS;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    private static boolean isEnderPearlLikeMove(Minecraft minecraft, ClientboundPlayerPositionPacket packet)
    {
        try
        {
            if (minecraft.player.getVehicle() != null)
            {
                return false;
            }

            var change = packet.change();
            double dx = Math.abs(change.position().x - minecraft.player.getX());
            double dy = Math.abs(change.position().y - minecraft.player.getY());
            double dz = Math.abs(change.position().z - minecraft.player.getZ());
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

            return distance >= SMALL_TELEPORT_BLOCKS && distance <= ENDER_PEARL_MAX_BLOCKS;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    public static void onClientTick(Minecraft minecraft)
    {
        if (isEnabled() == false)
        {
            if (pending != null)
            {
                applyPending(minecraft);
            }

            phase = Phase.NONE;
            return;
        }

        long now = System.currentTimeMillis();

        if (worldSince == 0L)
        {
            worldSince = now;
        }

        if (phase == Phase.NONE)
        {
            return;
        }
        long elapsed = now - phaseStart;

        if (pending != null && now - pendingSince >= MAX_HOLD_MS)
        {
            applyPending(minecraft);
            return;
        }

        switch (phase)
        {
            case FADE_IN ->
            {
                if (elapsed >= fadeInMs())
                {
                    applyPending(minecraft);
                }
            }
            case HOLD ->
            {
                if (elapsed >= holdMs())
                {
                    phase = Phase.FADE_OUT;
                    phaseStart = now;
                }
            }
            case FADE_OUT ->
            {
                if (elapsed >= fadeOutMs())
                {
                    phase = Phase.NONE;
                }
            }
            default ->
            {
            }
        }
    }

    private static void applyPending(Minecraft minecraft)
    {
        ClientboundPlayerPositionPacket packet = pending;
        pending = null;

        if (packet != null && minecraft != null && minecraft.getConnection() != null)
        {
            applying = true;

            try
            {
                minecraft.getConnection().handleMovePlayer(packet);
            }
            finally
            {
                applying = false;
            }
        }

        lastAppliedAt = System.currentTimeMillis();

        phase = holdMs() > 0L ? Phase.HOLD : Phase.FADE_OUT;
        phaseStart = System.currentTimeMillis();
    }

    public static void onWorldUnavailable()
    {
        pending = null;
        applying = false;
        phase = Phase.NONE;
        worldSince = 0L;
    }


    public static int currentAlpha()
    {
        if (isEnabled() == false)
        {
            return 0;
        }

        long elapsed = System.currentTimeMillis() - phaseStart;

        if (elapsed < 0L)
        {
            phase = Phase.NONE;
            return 0;
        }

        return switch (phase)
        {
            case FADE_IN -> (int) (255L * Math.min(elapsed, fadeInMs()) / Math.max(1L, fadeInMs()));
            case HOLD -> 255;
            case FADE_OUT -> (int) (255L * Math.max(0L, fadeOutMs() - elapsed) / fadeOutMs());
            case NONE -> 0;
        };
    }

    public static void render(GuiGraphics graphics)
    {
        int alpha = currentAlpha();

        if (alpha <= 0 || graphics == null)
        {
            return;
        }

        int rgb = PersonalConfig.TeleportFade.COLOR.getIntegerValue() & 0x00FFFFFF;

        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), (alpha << 24) | rgb);
    }
}