package ink.xiuming.xtweak.feature.piston;

import fi.dy.masa.malilib.event.TickHandler;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class PistonForceBreak
{
    public static final String FEATURE_ID = "pistonForceBreak";

    private static final String LOG_TAG = "活塞强制破坏";

    private static boolean hotkeyCallbacksInstalled;

    private PistonForceBreak()
    {
    }


    public static boolean shouldProcess(BlockPos pos)
    {
        if (pos == null)
        {
            return false;
        }

        if (XTweakConfigs.Features.PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            return false;
        }

        PbMode mode = currentMode();

        PbRegions.Region region = PbRegions.forMode(mode);

        if (region == null || region.contains(pos) == false)
        {
            return false;
        }

        return PbFilter.appliesTo(mode) == false || PbFilter.passes(pos);
    }

    public static PbMode currentMode()
    {
        Object value = PersonalConfig.PistonForceBreak.MODE.getOptionListValue();

        return value instanceof PbMode mode ? mode : PbMode.CORNER;
    }

    private static boolean cornerSelectionSet = true;
    private static net.minecraft.client.multiplayer.ClientPacketListener cornerLastConnection;
    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> cornerLastDimension;

    public static boolean isCornerSelectionSet()
    {
        return cornerSelectionSet;
    }

    public static void clearCornerSelection(String reason)
    {
        cornerSelectionSet = false;
        actionBarCorner("角点选区已清空" + (reason == null ? "" : "（" + reason + "）") + "，请重新设置");
    }

    public static void registerCornerLifecycleTick()
    {
        try
        {
            TickHandler.getInstance().registerClientTickHandler(PistonForceBreak::cornerLifecycleTick);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void cornerLifecycleTick(net.minecraft.client.Minecraft minecraft)
    {
        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            return;
        }

        net.minecraft.client.multiplayer.ClientPacketListener connection = minecraft.getConnection();
        net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension = minecraft.level.dimension();

        if (cornerLastConnection != null && connection != null && cornerLastConnection != connection)
        {
            if (cornerSelectionSet)
            {
                clearCornerSelection("重新连接");
            }
        }
        else if (cornerLastDimension != null && dimension != null && cornerLastDimension.equals(dimension) == false)
        {
            if (cornerSelectionSet)
            {
                clearCornerSelection("切换维度");
            }
        }

        cornerLastConnection = connection;
        cornerLastDimension = dimension;
    }

    private static void actionBarCorner(String message)
    {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();

        if (minecraft != null && minecraft.player != null)
        {
            minecraft.player.displayClientMessage(net.minecraft.network.chat.Component.literal("[活塞强制破坏] " + message), true);
        }
    }

    public static BlockPos cornerMin()
    {
        if (cornerSelectionSet == false)
        {
            return null;
        }

        return new BlockPos(
                Math.min(PersonalConfig.PistonForceBreak.CORNER_1X.getIntegerValue(),
                        PersonalConfig.PistonForceBreak.CORNER_2X.getIntegerValue()),
                Math.min(PersonalConfig.PistonForceBreak.CORNER_1Y.getIntegerValue(),
                        PersonalConfig.PistonForceBreak.CORNER_2Y.getIntegerValue()),
                Math.min(PersonalConfig.PistonForceBreak.CORNER_1Z.getIntegerValue(),
                        PersonalConfig.PistonForceBreak.CORNER_2Z.getIntegerValue()));
    }

    public static BlockPos cornerMax()
    {
        if (cornerSelectionSet == false)
        {
            return null;
        }

        return new BlockPos(
                Math.max(PersonalConfig.PistonForceBreak.CORNER_1X.getIntegerValue(),
                        PersonalConfig.PistonForceBreak.CORNER_2X.getIntegerValue()),
                Math.max(PersonalConfig.PistonForceBreak.CORNER_1Y.getIntegerValue(),
                        PersonalConfig.PistonForceBreak.CORNER_2Y.getIntegerValue()),
                Math.max(PersonalConfig.PistonForceBreak.CORNER_1Z.getIntegerValue(),
                        PersonalConfig.PistonForceBreak.CORNER_2Z.getIntegerValue()));
    }

    public static PbRegions.Region currentRegion()
    {
        return PbRegions.forMode(currentMode());
    }


    public static boolean captureCorner(boolean corner1)
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null)
        {
            XtweakLog.once("pistonForceBreak.corner.noPlayer", LOG_TAG, "设置角点",
                    "还不在世界里，无法读取玩家坐标，本次没有改角点");

            return false;
        }

        int x = player.getBlockX();
        int y = player.getBlockY();
        int z = player.getBlockZ();

        cornerSelectionSet = true;

        if (corner1)
        {
            PersonalConfig.PistonForceBreak.CORNER_1X.setIntegerValue(x);
            PersonalConfig.PistonForceBreak.CORNER_1Y.setIntegerValue(y);
            PersonalConfig.PistonForceBreak.CORNER_1Z.setIntegerValue(z);
        }
        else
        {
            PersonalConfig.PistonForceBreak.CORNER_2X.setIntegerValue(x);
            PersonalConfig.PistonForceBreak.CORNER_2Y.setIntegerValue(y);
            PersonalConfig.PistonForceBreak.CORNER_2Z.setIntegerValue(z);
        }

        XtweakLog.debug(LOG_TAG, "设置角点", "角点 {} 已设为 ({}, {}, {})",
                corner1 ? "1" : "2", x, y, z);

        return true;
    }


    public static boolean nudgeFilter(int delta)
    {
        if (XTweakConfigs.Features.PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            return false;
        }

        return PbFilter.move(delta);
    }


    public static boolean tryBreakOne(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (XTweakConfigs.Features.MANUAL_PISTON_FORCE_BREAK.getBooleanValue() == false)
        {

            return false;
        }

        if (PbQueue.isBatching())
        {
            return rejectManual("自动批量破坏进行中，先停止批量再手动触发");
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (player == null || gameMode == null || minecraft == null || minecraft.hitResult == null
                || minecraft.hitResult.getType() != HitResult.Type.BLOCK
                || (minecraft.hitResult instanceof BlockHitResult) == false)
        {
            return rejectManual("准星没有指着方块");
        }

        BlockPos target = ((BlockHitResult) minecraft.hitResult).getBlockPos();
        ClientLevel level = minecraft.level;

        if (level == null)
        {
            return rejectManual("还不在世界里");
        }

        BlockState state = level.getBlockState(target);

        if (PbBlockFinder.isWhitelisted(state) == false)
        {

            return false;
        }

        if (PbBreaker.isBusy())
        {
            return false;
        }

        if (PbBreaker.startBreak(player, gameMode, target) == false)
        {
            showActionBarFailure(player, PbBreaker.lastFailureReason());

            return false;
        }

        return true;
    }

    public static boolean tryBreakOneFromHotkey()
    {
        if (XTweakConfigs.Features.MANUAL_PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        String hitBlock = "miss";
        String targetName = "<无>";

        if (minecraft != null && minecraft.hitResult instanceof BlockHitResult blockHit)
        {
            targetName = blockHit.getBlockPos().toShortString();

            if (minecraft.level != null)
            {
                hitBlock = minecraft.level.getBlockState(blockHit.getBlockPos()).toString();
            }
        }


        if (minecraft == null || minecraft.player == null || minecraft.gameMode == null)
        {

            return false;
        }

        return tryBreakOne(minecraft.player, minecraft.gameMode);
    }

    private static boolean rejectManual(String reason)
    {
        Minecraft minecraft = Minecraft.getInstance();

        showActionBarFailure(minecraft == null ? null : minecraft.player, reason);

        return false;
    }

    private static void showActionBar(LocalPlayer player, Component message)
    {
        if (player != null)
        {
            player.displayClientMessage(message, true);
        }
    }

    private static void showActionBarFailure(LocalPlayer player, String reason)
    {
        String text = reason == null ? "未知原因" : reason;


        if (player != null)
        {
            player.displayClientMessage(
                    Component.translatable("xtweak.message.pistonForceBreakFailure", text), true);
        }
    }


    public static boolean startBatch(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (XTweakConfigs.Features.PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            return false;
        }

        PbMode mode = currentMode();
        PbRegions.Region region = PbRegions.forMode(mode);


        if (PbQueue.isBatching())
        {
            showActionBarFailure(player, "已经有一批在跑");

            return false;
        }

        String refusal = PbQueue.start(player, gameMode);

        if (refusal != null)
        {
            showActionBarFailure(player, refusal);
            XtweakLog.debug(LOG_TAG, "批量开始", "拒绝：{}", refusal);

            return false;
        }

        return true;
    }

    public static void stopBatch()
    {
        PbQueue.stop();
    }

    public static boolean isBatching()
    {
        return PbQueue.isBatching();
    }

    public static boolean toggleBatchFromHotkey()
    {
        if (XTweakConfigs.Features.PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            return false;
        }

        if (PbQueue.isBatching())
        {
            PbQueue.stop();

            return true;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.gameMode == null)
        {
            XtweakLog.once("pistonForceBreak.batch.noPlayer", LOG_TAG, "自动开始",
                    "还不在世界里，自动破坏热键被忽略");

            return false;
        }

        return startBatch(minecraft.player, minecraft.gameMode);
    }


    public static void installHotkeyCallbacks()
    {
        if (hotkeyCallbacksInstalled)
        {
            return;
        }

        hotkeyCallbacksInstalled = true;

        PersonalConfig.PistonForceBreak.SET_CORNER_1.action(() -> captureCorner(true));
        PersonalConfig.PistonForceBreak.SET_CORNER_2.action(() -> captureCorner(false));

        PersonalConfig.PistonForceBreak.TOGGLE_BATCH.getKeybind().setCallback(
                (action, key) -> toggleBatchFromHotkey());

        PersonalConfig.PistonForceBreak.FILTER_INCREASE.getKeybind().setCallback(
                (action, key) -> nudgeFilter(1));

        PersonalConfig.PistonForceBreak.FILTER_DECREASE.getKeybind().setCallback(
                (action, key) -> nudgeFilter(-1));

        PersonalConfig.ManualPistonForceBreak.MANUAL_TRIGGER.getKeybind().setCallback(
                (action, key) -> tryBreakOneFromHotkey());
    }
}
