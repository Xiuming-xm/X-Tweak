package ink.xiuming.xtweak.feature.piston;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;

import fi.dy.masa.malilib.event.TickHandler;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FarmHotbarSupply;
import ink.xiuming.xtweak.feature.SelfActionGuard;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.mixin.PbGameModeAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.Vec3;

public final class PbBreakSession
{
    public final String FEATURE_ID = "pistonForceBreak";

    private static final String LOG_TAG = "活塞强制破坏";

    private static final int WAIT_EXTEND_MAX_TICKS = 40;
    private static final int MINE_MAX_TICKS = 200;
    private static final int VERIFY_MAX_TICKS = 40;
    private static final int CLEANUP_MAX_TICKS = 240;
    private static final int CLEANUP_TARGET_MAX_TICKS = 120;
    private static final int MAX_PLACEMENT_ATTEMPTS = 3;
    private static final int LEVER_PLACEMENT_MAX_ATTEMPTS = 3;

    private static final int LEVER_POWER_OFF_MAX_ATTEMPTS = 10;

    private static final int STUCK_LOG_INTERVAL_TICKS = 100;

    private static final int STUCK_ABORT_TICKS = 100;

    private static final long FRESH_PISTON_PROTECT_MS = 100L;

    private int mineContinueCalls;

    private enum Phase
    {
        IDLE,
        PLACE_PISTON_TURN,
        PLACE_PISTON,
        PLACE_PISTON_VERIFY,
        PLACE_SUPPORT_TURN,
        PLACE_SUPPORT,
        PLACE_SUPPORT_VERIFY,
        PLACE_LEVER_TURN,
        PLACE_LEVER,
        PLACE_LEVER_VERIFY,
        POWER_LEVER,
        WAIT_EXTEND,
        MINE,
        VERIFY,
        CLEANUP
    }


    private enum CleanupTarget
    {
        NONE,
        PISTON,
        LEVER,
        SUPPORT
    }

    private record CleanupJob(CleanupTarget type, BlockPos pos)
    {
    }

    private Phase phase = Phase.IDLE;

    private ClientLevel recordedLevel;
    private ResourceKey<Level> recordedDimension;

    private BlockPos targetPos;
    private BlockPos pistonPos;
    private BlockPos leverPos;
    private Direction pistonFacing;
    private Direction bedrockDir;
    private Direction leverAttachDir;
    private final Set<BlockPos> failedPistonSlots = new HashSet<>();

    private boolean needPlacePiston;
    private boolean needPlaceLever;
    private boolean needPowerLever;
    private PbSignalSource signalSource = PbSignalSource.LEVER;
    private BlockPos supportPos;
    private Item supportItem;
    private Block supportBlock;
    private boolean needPlaceSupport;
    private boolean fastSupportFallback;
    private boolean reuseDiagnosed;
    private boolean placedPiston;
    private boolean placedLever;

    private int waitTicks;
    private int mineTicks;
    private int verifyTicks;
    private int cleanupTicks;
    private int placementAttempts;
    private int leverPlacementAttempts;

    private boolean miningStarted;
    private boolean cleanupStarted;
    private boolean breakDone;

    private boolean throttleMiningActive;
    private boolean throttleProgressMeasured;
    private float throttleProgressPerCall;
    private int throttleCompletionTick;
    private long lastContinueStateTick = -1L;
    private long mineStartStateTick;
    private boolean mineFastPath;
    private boolean slowDiag;
    private int slowDiagContinues;
    private long slowDiagStartStateTick;
    private int throttleSyncFailures;
    private boolean throttleFallbackEmptyHand;
    private boolean mineUseCurrentItem;
    private boolean success;
    private boolean finishedSuccessfully;
    private boolean reportToPlayer;

    private CleanupTarget cleanupTarget = CleanupTarget.NONE;
    private BlockPos cleanupTargetPos;
    private int cleanupTargetTicks;
    private boolean cleanupResidue;
    private int leverPowerOffAttempts;

    private final List<BlockPos> placedPistons = new ArrayList<>();
    private final List<BlockPos> placedLevers = new ArrayList<>();
    private final List<BlockPos> placedSupports = new ArrayList<>();
    private final List<BlockPos> residuePositions = new ArrayList<>();
    private final Deque<CleanupJob> cleanupJobs = new ArrayDeque<>();
    private CleanupJob currentCleanupJob;
    private boolean cleanupJobsBuilt;
    private int cleanupLeverPowerAttempts;

    private boolean cleanupDelaySkipLogged;

    private static final int CLEANUP_VERIFY_TICKS = 10;
    private BlockPos cleanupVerifyPos;
    private CleanupTarget cleanupVerifyType = CleanupTarget.NONE;
    private int cleanupVerifyTicks;
    private final Map<BlockPos, Integer> cleanupRetryCounts = new HashMap<>();

    private long ticksPlace;
    private long ticksPower;
    private long ticksMine;
    private long ticksVerify;
    private long ticksCleanup;

    private int originalSelectedSlot = -1;
    private int autoSelectedSlot = -1;
    private boolean autoSelected;
    private int playerChosenSlot = -1;

    private Phase lastLoggedPhase = Phase.IDLE;
    private long stateTicks;
    private long phaseStartTick;
    private long lastStuckLogTick;

    private PbScene pendingScene;
    private boolean sceneQueued;
    private boolean inCutPower;

    private BlockPos protectedPos;
    private long protectedUntilMs;

    private boolean serverViewRedirected;
    private boolean tickHandlerInstalled;

    private String lastFailureReason;
    private String primaryFailureReason;

    private boolean lastOperationSuccessful;

    private boolean lastOperationMayLeaveResidue;

    PbBreakSession()
    {
    }






    void cancelSession(String reason)
    {
        if (phase == Phase.IDLE)
        {
            return;
        }

        if (phase == Phase.CLEANUP)
        {
            lastFailureReason = reason;

            return;
        }

        fail(reason);
    }

    void resetSession()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        MultiPlayerGameMode gameMode = minecraft == null ? null : minecraft.gameMode;


        releaseMaterial(player, gameMode);

        restoreServerView();
        restorePlayerSlotIfOurs(player);

        phase = Phase.IDLE;
        recordedLevel = null;
        recordedDimension = null;
        targetPos = null;
        pistonPos = null;
        leverPos = null;
        pistonFacing = null;
        bedrockDir = null;
        leverAttachDir = null;
        failedPistonSlots.clear();
        needPlacePiston = false;
        needPlaceLever = false;
        needPowerLever = false;
        placedPiston = false;
        placedLever = false;
        waitTicks = 0;
        mineTicks = 0;
        verifyTicks = 0;
        cleanupTicks = 0;
        placementAttempts = 0;
        leverPlacementAttempts = 0;
        miningStarted = false;
        cleanupStarted = false;
        breakDone = false;
        throttleMiningActive = false;
        throttleProgressMeasured = false;
        throttleProgressPerCall = 0.0F;
        throttleCompletionTick = 0;
        lastContinueStateTick = -1L;
        mineStartStateTick = 0L;
        mineFastPath = false;
        slowDiag = false;
        slowDiagContinues = 0;
        slowDiagStartStateTick = 0L;
        throttleSyncFailures = 0;
        throttleFallbackEmptyHand = false;
        mineUseCurrentItem = false;
        mineContinueCalls = 0;
        success = false;
        finishedSuccessfully = false;
        reportToPlayer = false;
        pendingScene = null;
        inCutPower = false;
        sceneQueued = false;
        protectedPos = null;
        protectedUntilMs = 0L;
        cleanupTarget = CleanupTarget.NONE;
        cleanupTargetPos = null;
        cleanupTargetTicks = 0;
        cleanupResidue = false;
        leverPowerOffAttempts = 0;
        originalSelectedSlot = -1;
        autoSelectedSlot = -1;
        autoSelected = false;
        playerChosenSlot = -1;
        lastLoggedPhase = Phase.IDLE;
        stateTicks = 0;
        phaseStartTick = 0;
        lastStuckLogTick = 0;
        cleanupDelaySkipLogged = false;
        cleanupVerifyPos = null;
        cleanupVerifyType = CleanupTarget.NONE;
        cleanupVerifyTicks = 0;
        cleanupRetryCounts.clear();
        placedPistons.clear();
        placedLevers.clear();
        residuePositions.clear();
        cleanupJobs.clear();
        currentCleanupJob = null;
        cleanupJobsBuilt = false;
 ticksPlace = 0;
        reuseDiagnosed = false;
 ticksPower = 0;
 ticksMine = 0;
 ticksVerify = 0;
 ticksCleanup = 0;
        lastFailureReason = null;
    }




    boolean startSession(LocalPlayer player, MultiPlayerGameMode gameMode, BlockPos target)
    {
        lastFailureReason = null;
        finishedSuccessfully = false;
        lastOperationSuccessful = false;
        lastOperationMayLeaveResidue = false;
        signalSource = configuredSignalSource();

        if (phase != Phase.IDLE)
        {
            lastFailureReason = "上一次强制破坏还没结束";

            return false;
        }

        if (player == null || gameMode == null || target == null)
        {
            lastFailureReason = "还不在世界里";

            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft == null ? null : minecraft.level;

        if (level == null)
        {
            lastFailureReason = "还不在世界里";

            return false;
        }

        BlockState targetState = level.getBlockState(target);

        if (PbBlockFinder.isWhitelisted(targetState) == false)
        {
            lastFailureReason = "该方块不在白名单里";

            return false;
        }

        if (PbBlockFinder.hasAdjacentAir(level, target) == false)
        {
            lastFailureReason = "该方块没有任何相邻空气面，活塞伸不出来";

            return false;
        }

        if (PbBlockFinder.isInReach(player, target) == false)
        {
            lastFailureReason = "距离太远，靠近一点再试";

            return false;
        }

        if (findFastestCorrectToolSlot(player) < 0 && findEmptyHotbarSlot(player) < 0)
        {
            lastFailureReason = "快捷栏里没有可用于挖掘的格子（需要一把镐，或一个空手格）";

            return false;
        }

        if (signalSource == PbSignalSource.TORCH)
        {
            String torchRefusal = PbInstantBreak.torchRefusalReason(player, level);

            if (torchRefusal != null)
            {
                lastFailureReason = torchRefusal;

                return false;
            }
        }

        if (PbBreaker.ensureTickHandler() == false)
        {
            lastFailureReason = "无法注册客户端 tick 回调";

            return false;
        }

        recordedLevel = level;
        recordedDimension = level.dimension();
        targetPos = target.immutable();
        placedPiston = false;
        placedLever = false;
        success = false;
        reportToPlayer = true;
        placementAttempts = 0;
        leverPlacementAttempts = 0;
        failedPistonSlots.clear();
        failedPistonSlots.addAll(PbBreaker.failedPistonsFor(target));
        serverViewRedirected = false;
        pendingScene = null;
        inCutPower = false;

        throttleMiningActive = false;
        throttleProgressMeasured = false;
        throttleProgressPerCall = 0.0F;
        throttleCompletionTick = 0;
        lastContinueStateTick = -1L;
        mineStartStateTick = 0L;
        mineFastPath = false;
        slowDiag = false;
        slowDiagContinues = 0;
        slowDiagStartStateTick = 0L;
        throttleSyncFailures = 0;
        throttleFallbackEmptyHand = false;
        mineUseCurrentItem = false;
        mineContinueCalls = 0;

        originalSelectedSlot = player.getInventory().getSelectedSlot();
        autoSelected = false;
        autoSelectedSlot = -1;
        playerChosenSlot = -1;

        cleanupTarget = CleanupTarget.NONE;
        cleanupTargetPos = null;
        cleanupTargetTicks = 0;
        cleanupResidue = false;
        leverPowerOffAttempts = 0;

        stateTicks = 0;
        phaseStartTick = 0;
        lastLoggedPhase = Phase.IDLE;
        lastStuckLogTick = 0;

        if (plan(level, player) == false)
        {
            return false;
        }

        phase = Phase.PLACE_PISTON_TURN;

        XtweakLog.debug(LOG_TAG, "开始",
                "目标 {}，活塞 {}（朝向 {}），拉杆 {}（附着 {}，需放活塞={}，需放拉杆={}，需通电={}）",
                targetPos.toShortString(), pistonPos.toShortString(), pistonFacing,
                leverPos.toShortString(), leverAttachDir, needPlacePiston, needPlaceLever, needPowerLever);

        return true;
    }

    boolean tickSession(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        finishedSuccessfully = false;

        if (phase == Phase.IDLE)
        {
            return false;
        }

        if (player == null || gameMode == null)
        {
            resetSession();

            return false;
        }

        ClientLevel level = recordedLevel;

        if (level == null || Minecraft.getInstance() == null || Minecraft.getInstance().level != level)
        {
            hardAbort("换世界或换维度，已取消");

            return false;
        }

        if (recordedDimension != null && recordedDimension.equals(level.dimension()) == false)
        {
            hardAbort("换维度，已取消");

            return false;
        }

        if (player.isRemoved() || player.isDeadOrDying())
        {
            hardAbort("玩家死亡或已移除，已取消");

            return false;
        }

        FarmHotbarSupply.keepAlive(PB_LEDGER_OWNER);

        if (phase != Phase.CLEANUP && Minecraft.getInstance().screen != null)
        {
            fail("打开了界面，已中止");

            return false;
        }

        switch (phase)
        {
            case PLACE_PISTON_TURN -> tickPlacePistonTurn(player, gameMode);
            case PLACE_PISTON -> tickPlacePiston(player, gameMode);
            case PLACE_PISTON_VERIFY -> tickPlacePistonVerify(level, player);
            case PLACE_SUPPORT_TURN -> tickPlaceSupportTurn(player, gameMode);
            case PLACE_SUPPORT -> tickPlaceSupport(player, gameMode);
            case PLACE_SUPPORT_VERIFY -> tickPlaceSupportVerify(level, player);
            case PLACE_LEVER_TURN -> tickPlaceLeverTurn(player, gameMode);
            case PLACE_LEVER -> tickPlaceLever(player, gameMode);
            case PLACE_LEVER_VERIFY -> tickPlaceLeverVerify(level, player);
            case POWER_LEVER -> tickPowerLever(level, player, gameMode);
            case WAIT_EXTEND -> tickWaitExtend(level, player, gameMode);
            case MINE -> tickMine(level, player, gameMode);
            case VERIFY -> tickVerify(level, player, gameMode);
            case CLEANUP -> tickCleanup(level, player, gameMode);
            default -> resetSession();
        }

        ++stateTicks;
        logPhase(player);

        if (stateTicks % 20 == 0)
        {
        }

        return finishedSuccessfully;
    }

    private void logPhase(LocalPlayer player)
    {
        if (phase == Phase.IDLE)
        {
            return;
        }

        if (phase != lastLoggedPhase)
        {
            Phase previous = lastLoggedPhase;
            accountPhaseTime(previous);
            lastLoggedPhase = phase;
            phaseStartTick = stateTicks;
            lastStuckLogTick = stateTicks;



            return;
        }

        if (stateTicks - lastStuckLogTick >= STUCK_LOG_INTERVAL_TICKS)
        {
            lastStuckLogTick = stateTicks;

        }
    }

    private void accountPhaseTime(Phase previous)
    {
        if (previous == null || previous == Phase.IDLE)
        {
            return;
        }

        long delta = stateTicks - phaseStartTick;

        if (delta <= 0)
        {
            return;
        }

        switch (previous)
        {
            case PLACE_PISTON_TURN, PLACE_PISTON, PLACE_PISTON_VERIFY,
                    PLACE_LEVER_TURN, PLACE_LEVER, PLACE_LEVER_VERIFY -> this.ticksPlace += delta;
            case POWER_LEVER, WAIT_EXTEND -> this.ticksPower += delta;
            case MINE -> this.ticksMine += delta;
            case VERIFY -> this.ticksVerify += delta;
            case CLEANUP -> this.ticksCleanup += delta;
            default ->
            {
            }
        }
    }

    private String posName(BlockPos pos)
    {
        return pos == null ? "-" : pos.toShortString();
    }





    private void logCaptureFailure(String reason)
    {
    }





    boolean isActive()
    {
        return phase != Phase.IDLE;
    }

    BlockPos targetPosition()
    {
        return targetPos;
    }

    BlockPos pistonPosition()
    {
        return pistonPos;
    }

    BlockPos leverPosition()
    {
        return leverPos;
    }

    Direction pistonFacing()
    {
        return pistonFacing;
    }

    Direction bedrockDirection()
    {
        return bedrockDir;
    }

    boolean needsPlacePiston()
    {
        return needPlacePiston;
    }

    boolean needsPlaceLever()
    {
        return needPlaceLever;
    }

    boolean needsPowerLever()
    {
        return needPowerLever;
    }

    String failureReason()
    {
        return lastFailureReason;
    }

    String phaseName()
    {
        return phase == null ? "IDLE" : phase.name();
    }

    boolean isSceneQueued()
    {
        return this.sceneQueued;
    }

    void setSceneQueued(boolean queued)
    {
        this.sceneQueued = queued;
    }

    boolean isMiningPiston(BlockPos pos)
    {
        return phase == Phase.MINE && pistonPos != null && pos != null
                && pos.equals(pistonPos) && pendingScene == null;
    }

    boolean hasPendingScene()
    {
        return pendingScene != null && inCutPower == false && phase == Phase.MINE;
    }

    boolean shouldBlockPlayerAttack()
    {
        if (phase == Phase.MINE || phase == Phase.CLEANUP)
        {
            return true;
        }

        if (protectedPos == null)
        {
            return false;
        }

        if (System.currentTimeMillis() >= protectedUntilMs)
        {
            protectedPos = null;

            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        HitResult hit = minecraft == null ? null : minecraft.hitResult;

        return hit instanceof BlockHitResult blockHit && blockHit.getBlockPos().equals(protectedPos);
    }

    private void sendRawTorchBreakPackets(LocalPlayer player)
    {
        if (player == null || player.connection == null || leverPos == null)
        {
            return;
        }

        player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerActionPacket(
                net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                leverPos, Direction.UP));
        player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerActionPacket(
                net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK,
                leverPos, Direction.UP));
    }

    PbScene prepareScene(BlockPos pos)
    {
        if (phase != Phase.MINE || pistonPos == null || pos == null
                || pos.equals(pistonPos) == false || pendingScene != null)
        {
            return null;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.gameMode == null || minecraft.level == null)
        {
            logCaptureFailure("世界/玩家为空");

            return null;
        }

        BlockState pistonState = minecraft.level.getBlockState(pos);

        if (pistonState.is(Blocks.PISTON) == false || pistonState.getValue(PistonBaseBlock.EXTENDED) == false)
        {
            logCaptureFailure("被挖的不是伸出的活塞（可能挖到了活塞头/已回缩）");

            return null;
        }

        if (PbBlockFinder.isWhitelisted(minecraft.level.getBlockState(targetPos)) == false)
        {
            logCaptureFailure("目标方块不在白名单里");

            return null;
        }

        if (slowDiag)
        {
            BlockState pistonNow = minecraft.level.getBlockState(pistonPos);
            BlockState signalNow = leverPos == null ? null : minecraft.level.getBlockState(leverPos);

        }

        if (signalSource == PbSignalSource.TORCH)
        {
            if (leverPos == null)
            {
                lastFailureReason = "TORCH 模式缺少火把位置";
                logCaptureFailure("TORCH 模式缺少火把位置");

                return null;
            }

            sendRawTorchBreakPackets(minecraft.player);

            removePlacedPiston(pos);
            PbScene scene = new PbScene(pos, bedrockDir, leverPos);
            pendingScene = scene;
            sceneQueued = true;

            return scene;
        }

        if (leverPos == null || minecraft.level.getBlockState(leverPos).is(Blocks.LEVER) == false)
        {
            lastFailureReason = "挖活塞时找不到可切断的拉杆";
            logCaptureFailure("找不到可切断的拉杆");

            return null;
        }

        removePlacedPiston(pos);
        PbScene scene = new PbScene(pos, bedrockDir, leverPos);
        pendingScene = scene;
        inCutPower = true;
        boolean cut = true;

        try
        {
            LocalPlayer player = minecraft.player;
            MultiPlayerGameMode gameMode = minecraft.gameMode;
            BlockPos powerPos = scene.leverPos();

            cut = runOwnedBoolean(() -> cutPower(player, gameMode, powerPos));
        }
        catch (RuntimeException e)
        {
            cut = false;

            XtweakLog.warn(LOG_TAG, "切断充能", "断信号时抛异常（本次按失败处理）: {}", e.toString());
        }
        finally
        {
            inCutPower = false;
        }

        if (cut == false)
        {
            pendingScene = null;

            if (lastFailureReason == null)
            {
                lastFailureReason = "切断拉杆失败（拉杆可能已经掉落或点击没生效）";
            }

            XtweakLog.warn(LOG_TAG, "切断充能", "断信号失败：{}", lastFailureReason);

            return null;
        }

        this.sceneQueued = true;


        return scene;
    }

    void completeScene(PbScene scene)
    {
        if (phase != Phase.MINE)
        {
            pendingScene = null;
            this.sceneQueued = false;

            return;
        }

        pendingScene = null;

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.gameMode == null || minecraft.level == null)
        {
            this.sceneQueued = false;
            XtweakLog.warn(LOG_TAG, "替换活塞", "破坏包已发，但世界/玩家为空，场景丢弃");

            return;
        }

        LocalPlayer player = minecraft.player;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        BlockState atPistonPos = minecraft.level.getBlockState(scene.pistonPos());


        SelfActionGuard.runOwned(FEATURE_ID, () -> placeFreshPiston(player, gameMode, scene));

        boolean placed = minecraft.level.getBlockState(scene.pistonPos()).is(Blocks.PISTON);

        breakDone = true;
        this.sceneQueued = false;

    }


    private void tickPlacePistonTurn(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (needPlacePiston == false)
        {
            phase = Phase.PLACE_LEVER_TURN;

            return;
        }

        if (ensureMaterialInHand(player, gameMode, Items.PISTON) == false)
        {
            if (FarmHotbarSupply.isAwaitingShulker())
            {
                return;
            }

            fail("材料不足：活塞取不到（快捷栏 / 副手没有，从主背包换出也失败："
                    + FarmHotbarSupply.lastMissingReason() + "）");

            return;
        }

        SelfActionGuard.runOwned(FEATURE_ID, () -> sendRotationFor(player, pistonFacing));
        serverViewRedirected = true;

        phase = Phase.PLACE_PISTON;
    }

    private void tickPlacePiston(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (ensureStillHolding(player, gameMode, Items.PISTON, "活塞") == false)
        {
            return;
        }

        SelfActionGuard.runOwned(FEATURE_ID, () -> placeBlockWithView(player, gameMode, pistonPos, pistonFacing));

        phase = Phase.PLACE_PISTON_VERIFY;

        ClientLevel level = Minecraft.getInstance() == null ? null : Minecraft.getInstance().level;

        if (level != null && level.getBlockState(pistonPos).is(Blocks.PISTON))
        {
 tickPlacePistonVerify(level, player);
        }
    }

    private void tickPlacePistonVerify(ClientLevel level, LocalPlayer player)
    {
        if (level.getBlockState(pistonPos).is(Blocks.PISTON))
        {
            placedPiston = true;
            recordPlacedPiston(pistonPos);

            if (syncRealPistonFacing(level, player) == false)
            {
                return;
            }

            Direction realFacing = level.getBlockState(pistonPos).getValue(PistonBaseBlock.FACING);
            BlockPos realHead = pistonPos.relative(realFacing);
            BlockState headState = level.getBlockState(realHead);
            boolean headUsable = realHead.equals(targetPos) == false
                    && (headState.isAir() || headState.canBeReplaced());


            if (headUsable == false)
            {
                XtweakLog.warn(LOG_TAG, "PB 朝向", "活塞={} 真实朝向={} 头格={} 头格可用=false（朝向基岩/目标）",
                        posName(pistonPos), realFacing, posName(realHead));

                PbBreaker.recordFailedPiston(targetPos, pistonPos);
                fail("PISTON_NOT_EXTENDED: 活塞真实朝向=" + realFacing + " 头格="
                        + posName(realHead) + " 不可用（朝向基岩/目标）");

                return;
            }

            if (needPlaceSupport && supportItem != null)
            {
                MultiPlayerGameMode gameMode = Minecraft.getInstance() == null
                        ? null : Minecraft.getInstance().gameMode;

                if (gameMode != null)
                {
 tickPlaceSupportTurn(player, gameMode);

                    if (phase == Phase.PLACE_SUPPORT)
                    {
 tickPlaceSupport(player, gameMode);
                    }
                }

                return;
            }

            phase = Phase.PLACE_LEVER_TURN;

            return;
        }

        failedPistonSlots.add(pistonPos);

        if (++placementAttempts > MAX_PLACEMENT_ATTEMPTS)
        {
            fail("活塞放不上去（位置可能被挡住）");

            return;
        }

        if (plan(level, player) == false)
        {
            return;
        }

        phase = Phase.PLACE_PISTON_TURN;
    }

    private void tickPlaceSupportTurn(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        BlockState pistonState = player.level().getBlockState(pistonPos);

        if (pistonState.is(Blocks.PISTON))
        {
            Direction realFacing = pistonState.getValue(PistonBaseBlock.FACING);
            BlockPos realHead = pistonPos.relative(realFacing);

            if (supportPos != null && supportPos.equals(realHead))
            {
                XtweakLog.warn(LOG_TAG, "PB 激励源", "附着方块位置落在活塞头格（support={} 头={}），回退普通方案",
                        posName(supportPos), posName(realHead));

                if (player.level() instanceof ClientLevel clientLevel)
                {
                    fallbackSupport(clientLevel, player, "supportPos == realHead");
                }

                return;
            }
        }

        if (supportItem == null || ensureMaterialInHand(player, gameMode, supportItem) == false)
        {
            if (FarmHotbarSupply.isAwaitingShulker())
            {
                return;
            }

            fail("材料不足：附着方块取不到（快捷栏 / 副手没有，从主背包换出也失败："
                    + FarmHotbarSupply.lastMissingReason() + "）");

            return;
        }

        phase = Phase.PLACE_SUPPORT;
    }

    private void tickPlaceSupport(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (supportItem != null && ensureStillHolding(player, gameMode, supportItem, "附着方块") == false)
        {
            return;
        }

        SelfActionGuard.runOwned(FEATURE_ID, () -> placeSupportWithView(player, gameMode));

        ClientLevel level = Minecraft.getInstance() == null ? null : Minecraft.getInstance().level;

        if (level != null && supportBlock != null && level.getBlockState(supportPos).is(supportBlock))
        {
            recordPlacedSupport(supportPos);
 tickPlaceLeverTurn(player, gameMode);

            if (phase == Phase.PLACE_LEVER)
            {
 tickPlaceLever(player, gameMode);
            }

            return;
        }

        phase = Phase.PLACE_SUPPORT_VERIFY;
    }

    private void discardIllegalLever(ClientLevel level, LocalPlayer player, String actual)
    {
        XtweakLog.warn(LOG_TAG, "加速模式", "附着非法（拉杆={} 实际支撑={} 期望={}），已挖掉并回退",
                posName(leverPos), actual, needPlaceSupport && supportPos != null
                        ? posName(supportPos) : "普通支撑");

        Minecraft minecraft = Minecraft.getInstance();
        MultiPlayerGameMode gameMode = minecraft == null ? null : minecraft.gameMode;

        if (gameMode != null)
        {
            breakBlockInstantly(player, gameMode, leverPos);
        }

        if (level.getBlockState(leverPos).is(Blocks.LEVER))
        {
            recordPlacedLever(leverPos);
        }

        fallbackSupport(level, player, actual);
    }

    private void tickPlaceSupportVerify(ClientLevel level, LocalPlayer player)
    {
        BlockState actual = level.getBlockState(supportPos);

        if (supportBlock != null && actual.is(supportBlock))
        {
            recordPlacedSupport(supportPos);
            phase = Phase.PLACE_LEVER_TURN;

            return;
        }

        if (actual.isAir())
        {
            fallbackSupport(level, player, "附着方块放置失败（位置仍为空气）");

            return;
        }

        fallbackSupport(level, player, "附着方块未被识别（期望="
                + BuiltInRegistries.BLOCK.getKey(supportBlock) + " 实际="
                + BuiltInRegistries.BLOCK.getKey(actual.getBlock()) + "）");
    }

    private void fallbackSupport(ClientLevel level, LocalPlayer player, String why)
    {
        XtweakLog.warn(LOG_TAG, "加速模式", "附着方块放置失败/未被识别（pos={} 期望={} 原因={}），回退普通方案",
                posName(supportPos), supportBlock == null ? "?" : BuiltInRegistries.BLOCK.getKey(supportBlock), why);

        fastSupportFallback = true;
        needPlaceSupport = false;
        supportBlock = null;
        supportItem = null;
        supportPos = null;

        if (plan(level, player) == false)
        {
            return;
        }

        phase = needPlacePiston ? Phase.PLACE_PISTON_TURN : Phase.PLACE_LEVER_TURN;
    }

    private void placeSupportWithView(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        Direction clickDir = PbBlockFinder.findSupportClickDirection(player.level(), supportPos, leverPos);

        if (clickDir == null)
        {
            return;
        }

        Direction face = clickDir.getOpposite();
        BlockPos hitPos = supportPos.relative(clickDir);
        Vec3 hitVec = Vec3.atCenterOf(hitPos).add(
                face.getStepX() * 0.5D, face.getStepY() * 0.5D, face.getStepZ() * 0.5D);
        BlockHitResult hitResult = new BlockHitResult(hitVec, face, hitPos, false);

        useItemOnWithView(player, gameMode, InteractionHand.MAIN_HAND, hitResult, face);
    }

    private boolean syncRealPistonFacing(net.minecraft.world.level.Level level, LocalPlayer player)
    {
        BlockState state = level.getBlockState(pistonPos);

        if (state.is(Blocks.PISTON) == false)
        {
            return true;
        }

        Direction realFacing = state.getValue(PistonBaseBlock.FACING);

        if (realFacing == pistonFacing)
        {
            return true;
        }

        XtweakLog.warn(LOG_TAG, "PB 拉杆", "真实朝向={} 规划朝向={} 头格={}（不一致，重新选激励源位置）",
                realFacing, pistonFacing, posName(pistonPos.relative(realFacing)));

        pistonFacing = realFacing;
        PbBlockFinder.LeverSpot spot = PbBlockFinder.findLeverSpotFor(level, player, targetPos, pistonPos, realFacing);

        if (spot == null)
        {
            fail("活塞真实朝向改变后找不到可用的激励源位置（NO_LEVER_SPOT）");

            return false;
        }

        leverPos = spot.pos();
        leverAttachDir = spot.attachDir();
        needPlaceLever = true;
        needPowerLever = signalSource == PbSignalSource.LEVER;


        return true;
    }

    private void tickPlaceLeverTurn(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (needPlaceLever == false)
        {
            phase = needPowerLever ? Phase.POWER_LEVER : Phase.WAIT_EXTEND;
            waitTicks = 0;

            return;
        }

        if (syncRealPistonFacing(player.level(), player) == false)
        {
            return;
        }


        BlockPos realHead = pistonPos.relative(pistonFacing);

        if (leverPos.equals(realHead) || leverPos.relative(leverAttachDir).equals(realHead))
        {
            fail("激励源位置落在活塞头格（真实朝向校正后仍冲突）");

            return;
        }

        if (ensureMaterialInHand(player, gameMode, signalItem()) == false)
        {
            if (FarmHotbarSupply.isAwaitingShulker())
            {
                return;
            }

            fail("材料不足：激励源取不到（快捷栏 / 副手没有，从主背包换出也失败："
                    + FarmHotbarSupply.lastMissingReason() + "）");

            return;
        }

        Direction clickFace = leverAttachDir.getOpposite();
        SelfActionGuard.runOwned(FEATURE_ID, () -> sendRotationFor(player, clickFace));
        serverViewRedirected = true;

        phase = Phase.PLACE_LEVER;
    }

    private void tickPlaceLever(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (ensureStillHolding(player, gameMode, signalItem(), "激励源") == false)
        {
            return;
        }

        SelfActionGuard.runOwned(FEATURE_ID, () -> placeLeverWithView(player, gameMode));


        phase = Phase.PLACE_LEVER_VERIFY;
    }

    private void tickPlaceLeverVerify(ClientLevel level, LocalPlayer player)
    {
        BlockState signalState = level.getBlockState(leverPos);

        if (signalSource == PbSignalSource.TORCH)
        {
            if (isTorchBlock(signalState)
                    && PbBlockFinder.isLeverPlacementValid(level, leverPos, leverAttachDir, pistonPos, pistonFacing))
            {
                placedLever = true;
                recordPlacedLever(leverPos);

                if (level.hasNeighborSignal(pistonPos) == false)
                {
                    fail("红石火把放下后没有给活塞充能（位置无法激活活塞），已中止并清理；"
                            + "若要自动改用电杆请手动切换激励源为「拉杆」");

                    return;
                }

                phase = Phase.WAIT_EXTEND;
                waitTicks = 0;

                return;
            }

        }
        else if (signalState.is(Blocks.LEVER))
        {
            Direction actualAttach = PbBlockFinder.leverAttachDirection(level, leverPos);
            BlockPos actualSupport = actualAttach == null ? null : leverPos.relative(actualAttach);

            if (actualSupport == null || actualSupport.equals(pistonPos))
            {
                discardIllegalLever(level, player, actualSupport == null ? "无法反推支撑" : "支撑=活塞");

                return;
            }

            if (needPlaceSupport && supportPos != null && actualSupport.equals(supportPos) == false)
            {
                discardIllegalLever(level, player, "实际支撑=" + posName(actualSupport)
                        + " 期望=" + posName(supportPos));

                return;
            }

            if (isLeverSupportStable(level, signalState))
            {
                placedLever = true;
                recordPlacedLever(leverPos);


                phase = needPowerLever ? Phase.POWER_LEVER : Phase.WAIT_EXTEND;
                waitTicks = 0;

                return;
            }

        }

        if (++leverPlacementAttempts >= LEVER_PLACEMENT_MAX_ATTEMPTS)
        {
            fail("激励源放不上去或附着面不稳定（已尝试 " + leverPlacementAttempts + " 次）");

            return;
        }


        if (plan(level, player) == false)
        {
            return;
        }

        phase = Phase.PLACE_LEVER_TURN;
    }

    private boolean isLeverSupportStable(ClientLevel level, BlockState leverState)
    {
        Direction supportDir = leverSupportDirection(leverState);
        BlockPos supportPos = leverPos.relative(supportDir);
        BlockState support = level.getBlockState(supportPos);

        if (support.isFaceSturdy(level, supportPos, supportDir.getOpposite()) == false)
        {
            return false;
        }

        if (supportPos.equals(pistonPos))
        {
            if (supportDir.equals(pistonFacing.getOpposite()))
            {
                return false;
            }

            if (support.getValue(PistonBaseBlock.EXTENDED))
            {
                return false;
            }
        }

        return leverPos.equals(pistonPos.relative(pistonFacing)) == false;
    }

    private Direction leverSupportDirection(BlockState leverState)
    {
        AttachFace face = leverState.getValue(LeverBlock.FACE);

        return switch (face)
        {
            case FLOOR -> Direction.DOWN;
            case CEILING -> Direction.UP;
            case WALL -> leverState.getValue(LeverBlock.FACING).getOpposite();
        };
    }

    private void tickPowerLever(ClientLevel level, LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (level.getBlockState(leverPos).is(Blocks.LEVER) == false)
        {
            fail("拉杆不见了，无法给活塞充能");

            return;
        }

        if (level.getBlockState(leverPos).getValue(LeverBlock.POWERED))
        {
            phase = Phase.WAIT_EXTEND;
            waitTicks = 0;

            return;
        }

        SelfActionGuard.runOwned(FEATURE_ID, () -> useItemOnAt(player, gameMode, leverPos, Direction.UP));

        phase = Phase.WAIT_EXTEND;
        waitTicks = 0;
    }

    private void tickWaitExtend(ClientLevel level, LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (leverPos != null)
        {
            BlockState signalState = level.getBlockState(leverPos);
            boolean present = signalSource == PbSignalSource.TORCH
                    ? isTorchBlock(signalState)
                    : signalState.is(Blocks.LEVER);

            if (present == false)
            {
                fail("激励源在通电时掉落（附着面不稳定），活塞没能伸出");

                return;
            }
        }

        BlockState pistonState = level.getBlockState(pistonPos);

        if (signalSource == PbSignalSource.TORCH && waitTicks >= 5
                && level.hasNeighborSignal(pistonPos) == false)
        {
            fail("红石火把没有给活塞充能（等了 " + waitTicks + " tick 仍无信号），已中止并清理");

            return;
        }

        if (signalSource == PbSignalSource.LEVER && waitTicks >= 1 && leverPos != null
                && level.getBlockState(leverPos).getValue(LeverBlock.POWERED)
                && level.hasNeighborSignal(pistonPos) == false)
        {
            fail("拉杆已拉下但没有给活塞充能（拉杆位置无法激活活塞）");

            return;
        }

        if (pistonState.is(Blocks.PISTON) && pistonState.getValue(PistonBaseBlock.EXTENDED))
        {
            if (ensurePistonReserve(player, gameMode) == false)
            {
                if (FarmHotbarSupply.isAwaitingShulker())
                {
                    return;
                }

                fail("材料不足：替换活塞取不到（" + FarmHotbarSupply.lastMissingReason()
                        + "）；破坏活塞前必须先把替换用的活塞拿到手上");

                return;
            }

            phase = Phase.MINE;
            mineTicks = 0;
            miningStarted = false;
            breakDone = false;

            return;
        }

        if (++waitTicks > WAIT_EXTEND_MAX_TICKS)
        {
            PbBreaker.recordFailedPiston(targetPos, pistonPos);
            fail("PISTON_NOT_EXTENDED: 活塞没有伸出（拉杆可能没有充能到它）");
        }
    }

    private void tickMine(ClientLevel level, LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (breakDone)
        {
            phase = Phase.VERIFY;
            verifyTicks = 0;
            restorePlayerSlotIfOurs(player);

            return;
        }

        BlockState pistonState = level.getBlockState(pistonPos);

        if (pistonState.is(Blocks.PISTON) == false)
        {
            phase = Phase.VERIFY;
            verifyTicks = 0;
            restorePlayerSlotIfOurs(player);

            return;
        }

        if (++mineTicks > MINE_MAX_TICKS)
        {
            fail("挖活塞超时");

            return;
        }

        if (miningStarted == false && PbAirMiningFix.isPenalized(player))
        {
            if (mineTicks % 10 == 1)
            {
                XtweakLog.debug(LOG_TAG, "PB 空中",
                        "处于原版挖掘惩罚状态（{}），等落地后再开挖（最多再等 {} tick）",
                        PbAirMiningFix.penaltyReason(player),
                        MINE_MAX_TICKS - mineTicks);
            }

            return;
        }


        if (autoSelected && player.getInventory().getSelectedSlot() != autoSelectedSlot)
        {
            autoSelected = false;
            playerChosenSlot = player.getInventory().getSelectedSlot();

        }

        if (bedrockDir.getAxis() != Direction.Axis.Y)
        {
            SelfActionGuard.runOwned(FEATURE_ID, () -> sendRotationFor(player, bedrockDir));
            serverViewRedirected = true;
        }

        if (mineTicks % 20 == 0)
        {
            logMineDiagnostics(player, gameMode, level);
        }

        if (miningStarted == false)
        {
            startMining(player, gameMode);

            if (phase == Phase.CLEANUP || throttleMiningActive == false)
            {
                return;
            }

            tickMineThrottled(level, player, gameMode);

            return;
        }

        if (throttleMiningActive)
        {
            tickMineThrottled(level, player, gameMode);

            return;
        }

        if (signalSource == PbSignalSource.TORCH && wouldCompleteNext(player, level, pistonState)
                && ensureTorchBroken(player, gameMode) == false)
        {
            return;
        }

        ++mineContinueCalls;
        SelfActionGuard.runOwned(FEATURE_ID, () -> gameMode.continueDestroyBlock(pistonPos, Direction.UP));
    }

    private void logMineDiagnostics(LocalPlayer player, MultiPlayerGameMode gameMode, ClientLevel level)
    {
        float progress = -1.0F;
        int delay = -1;
        boolean destroying = false;
        PbGameModeAccessor access = gameModeAccess(gameMode);

        if (access != null)
        {
            try
            {
                progress = access.getDestroyProgress();
                delay = access.getDestroyDelay();
                destroying = access.isDestroyingBlock();
            }
            catch (RuntimeException | LinkageError e)
            {
                progress = -2.0F;
            }
        }

        ItemStack held = player.getMainHandItem();

    }

    private void startMining(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        int slot;

        if (mineUseCurrentItem)
        {
            slot = player.getInventory().getSelectedSlot();
        }
        else if (throttleFallbackEmptyHand)
        {
            slot = findEmptyHotbarSlot(player);
        }
        else
        {
            slot = findFastestCorrectToolSlot(player);

            if (slot < 0)
            {
                slot = findEmptyHotbarSlot(player);
            }
        }

        if (slot < 0)
        {
            fail("快捷栏里没有可用于挖掘的格子（需要一把镐，或一个空手格）");

            return;
        }

        int slotToUse = slot;
        runOwnedBoolean(() -> {
            switchToSlot(player, slotToUse);

            return true;
        });

        autoSelected = mineUseCurrentItem == false;
        autoSelectedSlot = slot;

        ItemStack selectedTool = player.getInventory().getItem(slot);
        BlockState pistonStateBefore = player.level().getBlockState(pistonPos);
        float progressBefore = pistonStateBefore.getDestroyProgress(player, player.level(), pistonPos);
        float hardnessBefore = pistonStateBefore.getDestroySpeed(player.level(), pistonPos);

        if (hardnessBefore > 0.0F)
        {
            progressBefore = Math.max(progressBefore,
                    player.getDestroySpeed(pistonStateBefore) / hardnessBefore / 30.0F);
        }

        float judgeProgress = progressBefore;
        boolean penalized = PbAirMiningFix.isPenalized(player);

        if (penalized)
        {
            judgeProgress = PbAirMiningFix.compensateProgress(progressBefore, player, true);

            XtweakLog.debug(LOG_TAG, "PB 空中",
                    "起挖时处于原版惩罚状态（{}），判定按站定口径 {} 计（实际推进仍走原版，避免假成功）",
                    PbAirMiningFix.penaltyReason(player),
                    String.format(Locale.ROOT, "%.4f", judgeProgress));
        }

        int mineTicksNeeded = PbInstantBreak.mineTicks(judgeProgress);
        mineFastPath = PbInstantBreak.isInstantProgress(judgeProgress);

        throttleMiningActive = mineUseCurrentItem == false
                && (isCorrectPistonTool(selectedTool) || mineFastPath == false);
        mineUseCurrentItem = false;
        throttleProgressMeasured = false;
        throttleProgressPerCall = 0.0F;
        throttleCompletionTick = 0;

        String reason;

        if (signalSource == PbSignalSource.TORCH && mineFastPath == false)
        {
            fail(PbInstantBreak.torchRefusalMessage(judgeProgress));

            return;
        }

        if (mineUseCurrentItem)
        {
            reason = "沿用玩家当前物品";
        }
        else if (throttleFallbackEmptyHand && selectedTool.isEmpty())
        {
            reason = "节流失败降级空手";
        }
        else if (isCorrectPistonTool(selectedTool))
        {
            reason = "正确工具最快";
        }
        else
        {
            reason = "无正确工具用空手/当前";
        }


        logMiningStart(pistonPos, player.level().getBlockState(pistonPos), player, "MINE");

        SelfActionGuard.runOwned(FEATURE_ID, () ->
        {
            gameMode.stopDestroyBlock();
            gameMode.startDestroyBlock(pistonPos, Direction.UP);
        });

        miningStarted = true;
        mineStartStateTick = stateTicks;

        if (mineFastPath == false)
        {
            throttleProgressPerCall = progressBefore;
            throttleProgressMeasured = true;
            throttleCompletionTick = mineTicks + PbSharedConfig.throttleTicks();
            slowDiag = true;
            slowDiagContinues = 0;
            slowDiagStartStateTick = stateTicks;

            XtweakLog.debug(LOG_TAG, "PB 慢镐", "开始 目标={} 活塞={} 方块={} 工具={} 每刻进度={} 预计刻数={}",
                    posName(targetPos), posName(pistonPos), pistonStateBefore,
                    selectedTool.isEmpty() ? "空手" : selectedTool.getItem().toString(),
                    String.format(Locale.ROOT, "%.4f", progressBefore),
                    progressBefore <= 0.0F ? -1 : (int) Math.ceil(1.0F / progressBefore));
        }

        if (throttleMiningActive && mineFastPath)
        {
            PbGameModeAccessor access = gameModeAccess(gameMode);

            if (access != null)
            {
                try
                {
                    access.setDestroyDelay(0);
                }
                catch (RuntimeException | LinkageError ignored)
                {
                }
            }
        }
    }

    private void tickMineThrottled(ClientLevel level, LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        try
        {
 tickMineThrottledUnsafe(level, player, gameMode);
        }
        catch (RuntimeException | LinkageError e)
        {
            degradeThrottle(player, gameMode, "读取挖掘状态出错（" + e.getClass().getSimpleName() + "）");
        }
    }

    private void tickMineThrottledUnsafe(ClientLevel level, LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        PbGameModeAccessor access = gameModeAccess(gameMode);

        if (access == null)
        {
            degradeThrottle(player, gameMode, "无法读取挖掘进度");

            return;
        }

        BlockPos destroyingPos = access.getDestroyBlockPos();
        ItemStack destroyingItem = access.getDestroyingItem();
        boolean sameTarget = access.isDestroyingBlock()
                && destroyingPos != null && destroyingPos.equals(pistonPos);
        boolean sameItem = destroyingItem != null
                && ItemStack.isSameItemSameComponents(destroyingItem, player.getMainHandItem());

        if (sameTarget == false || sameItem == false)
        {
            if (++throttleSyncFailures >= 2)
            {
                degradeThrottle(player, gameMode, "挖掘目标/手持物被重置");

                return;
            }

            mineUseCurrentItem = sameItem == false;
            gameMode.stopDestroyBlock();
            miningStarted = false;
            throttleProgressMeasured = false;
            throttleProgressPerCall = 0.0F;


            return;
        }

        float progress = access.getDestroyProgress();

        if (throttleProgressMeasured == false)
        {
            if (access.getDestroyDelay() > 0)
            {
                callContinue(gameMode);

                return;
            }

            float before = progress;
            callContinue(gameMode);
            float after = access.getDestroyProgress();

            if (after > before)
            {
                throttleProgressPerCall = after - before;
                throttleProgressMeasured = true;
                throttleCompletionTick = mineTicks + PbSharedConfig.throttleTicks();

                if (throttleProgressPerCall < 1.0F)
                {
                    slowDiag = true;
                    slowDiagContinues = 0;
                    slowDiagStartStateTick = stateTicks;

                    XtweakLog.debug(LOG_TAG, "PB 慢镐", "开始 目标={} 活塞={} 方块={} 工具={} 每刻进度={} 预计刻数={}",
                            posName(targetPos), posName(pistonPos),
                            player.level().getBlockState(pistonPos),
                            player.getMainHandItem().isEmpty() ? "空手" : player.getMainHandItem().getItem().toString(),
                            String.format(Locale.ROOT, "%.4f", throttleProgressPerCall),
                            (int) Math.ceil(1.0F / throttleProgressPerCall));
                }
            }

            return;
        }

        if (throttleProgressPerCall <= 0.0F)
        {
            degradeThrottle(player, gameMode, "实测进度增量无效");

            return;
        }

        if (progress >= 1.0F)
        {
            if (serverProgressReadyForStop() == false)
            {
                return;
            }

            ensureTorchBroken(player, gameMode);
            callContinue(gameMode);

            return;
        }


        if (progress + throttleProgressPerCall * 1.01F >= 1.0F)
        {
            if (mineTicks >= throttleCompletionTick && serverProgressReadyForStop())
            {
                ensureTorchBroken(player, gameMode);
                callContinue(gameMode);
            }

            return;
        }

        callContinue(gameMode);
    }


    private boolean serverProgressReadyForStop()
    {
        if (throttleProgressPerCall <= 0.0F || mineStartStateTick <= 0L)
        {
            return false;
        }

        long elapsed = stateTicks - mineStartStateTick;
        float theoretical = throttleProgressPerCall * (elapsed + 1.0F);

        return theoretical >= PbSharedConfig.SERVER_STOP_THRESHOLD + 0.05F;
    }

    private void callContinue(MultiPlayerGameMode gameMode)
    {
        if (lastContinueStateTick == stateTicks)
        {
            return;
        }


        lastContinueStateTick = stateTicks;
        ++mineContinueCalls;
        SelfActionGuard.runOwned(FEATURE_ID, () -> gameMode.continueDestroyBlock(pistonPos, Direction.UP));
    }

    private void degradeThrottle(LocalPlayer player, MultiPlayerGameMode gameMode, String reason)
    {
        throttleFallbackEmptyHand = true;
        throttleMiningActive = false;
        throttleProgressMeasured = false;
        throttleSyncFailures = 0;
        miningStarted = false;
        gameMode.stopDestroyBlock();
    }

    private PbGameModeAccessor gameModeAccess(MultiPlayerGameMode gameMode)
    {
        try
        {
            return (PbGameModeAccessor) (Object) gameMode;
        }
        catch (ClassCastException e)
        {
            return null;
        }
    }

    private void tickVerify(ClientLevel level, LocalPlayer player, MultiPlayerGameMode gameMode)
    {

        releaseMaterial(player, gameMode);

        if (PbBlockFinder.isWhitelisted(level.getBlockState(targetPos)) == false)
        {
            if (++verifyTicks < 3)
            {
                return;
            }

            BlockState replacement = level.getBlockState(pistonPos);
            boolean replacementOk = replacement.is(Blocks.PISTON)
                    && replacement.getValue(PistonBaseBlock.EXTENDED) == false;

            if (replacementOk == false)
            {
                if (verifyTicks > VERIFY_MAX_TICKS)
                {
                    fail("目标已消失但替换活塞没有放上（可能是服务端回滚/假方块）");
                }

                return;
            }

            success = true;
            phase = Phase.CLEANUP;
            cleanupTicks = 0;
            cleanupStarted = false;
            cleanupTarget = CleanupTarget.NONE;
            cleanupTargetPos = null;
            cleanupTargetTicks = 0;
            leverPowerOffAttempts = 0;

            return;
        }

        if (++verifyTicks > VERIFY_MAX_TICKS)
        {
            fail(lastFailureReason != null ? lastFailureReason : "目标方块没有被破坏");

            return;
        }

        if (bedrockDir.getAxis() != Direction.Axis.Y)
        {
            SelfActionGuard.runOwned(FEATURE_ID, () -> sendRotationFor(player, bedrockDir));
            serverViewRedirected = true;
        }
    }

    private void tickCleanup(ClientLevel level, LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (++cleanupTicks > CLEANUP_MAX_TICKS)
        {
            lastOperationMayLeaveResidue = hasResidue(level) || residuePositions.isEmpty() == false;

            if (residuePositions.isEmpty() == false)
            {
                XtweakLog.warn(LOG_TAG, "清理", "清理总时长超时，仍残留 {} 个：{}",
                        residuePositions.size(), posList(residuePositions));
            }

            if (success)
            {
                finish(true);
            }
            else
            {
                lastFailureReason = (lastFailureReason == null ? "未知原因" : lastFailureReason)
                        + "（清理超时，可能留下活塞 / 拉杆，请手动处理）";
                finish(false);
            }

            return;
        }

        if (cleanupJobsBuilt == false)
        {
            buildCleanupJobs(level);
            cleanupJobsBuilt = true;
        }

        if (currentCleanupJob == null)
        {
            currentCleanupJob = cleanupJobs.pollFirst();
            cleanupTarget = CleanupTarget.NONE;
            cleanupTargetPos = null;
            cleanupStarted = false;
            cleanupTargetTicks = 0;
            cleanupLeverPowerAttempts = 0;

            if (currentCleanupJob == null)
            {
                if (finishCleanupWithResidue(level))
                {
                    return;
                }

                return;
            }
        }

        CleanupJob job = currentCleanupJob;
        BlockPos pos = job.pos();

        if (job.type() == CleanupTarget.PISTON)
        {
            if (level.getBlockState(pos).is(Blocks.PISTON))
            {
                if (mineCleanupTarget(player, gameMode, CleanupTarget.PISTON, pos))
                {
                    return;
                }

                markResidue("活塞", pos, CLEANUP_TARGET_MAX_TICKS);
            }

            currentCleanupJob = null;

            return;
        }

        if (job.type() == CleanupTarget.SUPPORT)
        {
            if (level.getBlockState(pos).isAir() == false)
            {
                if (mineCleanupTarget(player, gameMode, CleanupTarget.SUPPORT, pos))
                {
                    return;
                }

                markResidue("临时支撑", pos, CLEANUP_TARGET_MAX_TICKS);
            }

            currentCleanupJob = null;

            return;
        }

        BlockState cleanupSignal = level.getBlockState(pos);

        if (job.type() == CleanupTarget.LEVER
                && (cleanupSignal.is(Blocks.LEVER) || isTorchBlock(cleanupSignal)))
        {
            if (cleanupSignal.is(Blocks.LEVER) && cleanupSignal.getValue(LeverBlock.POWERED))
            {
                if (++cleanupLeverPowerAttempts <= LEVER_POWER_OFF_MAX_ATTEMPTS)
                {
                    SelfActionGuard.runOwned(FEATURE_ID, () -> useItemOnAt(player, gameMode, pos, Direction.UP));

                    return;
                }

                XtweakLog.warn(LOG_TAG, "清理", "拉杆 {} 点了 {} 次仍未关闭，改为直接破坏（可能留下供电状态）",
                        pos.toShortString(), LEVER_POWER_OFF_MAX_ATTEMPTS);
            }

            if (mineCleanupTarget(player, gameMode, CleanupTarget.LEVER, pos))
            {
                return;
            }

            markResidue(isTorchBlock(cleanupSignal) ? "火把" : "拉杆", pos, CLEANUP_TARGET_MAX_TICKS);
        }

        currentCleanupJob = null;
    }

    private void beginCleanupVerification(CleanupJob job)
    {
        cleanupVerifyPos = job.pos();
        cleanupVerifyType = job.type();
        cleanupVerifyTicks = 0;
    }

    private void buildCleanupJobs(ClientLevel level)
    {
        cleanupJobs.clear();

        for (BlockPos pos : placedSupports)
        {
            if (level.getBlockState(pos).isAir() == false)
            {
                cleanupJobs.addLast(new CleanupJob(CleanupTarget.SUPPORT, pos));
            }
        }

        for (BlockPos pos : placedPistons)
        {
            if (level.getBlockState(pos).is(Blocks.PISTON))
            {
                cleanupJobs.addLast(new CleanupJob(CleanupTarget.PISTON, pos));
            }
        }

        if (placedPiston && pistonPos != null && level.getBlockState(pistonPos).is(Blocks.PISTON)
                && containsJob(CleanupTarget.PISTON, pistonPos) == false)
        {
            cleanupJobs.addLast(new CleanupJob(CleanupTarget.PISTON, pistonPos));
        }

        if (needPlaceSupport == false)
        {
            for (BlockPos pos : placedLevers)
            {
                if (level.getBlockState(pos).is(Blocks.LEVER))
                {
                    cleanupJobs.addLast(new CleanupJob(CleanupTarget.LEVER, pos));
                }
            }

            if (placedLever && leverPos != null && level.getBlockState(leverPos).is(Blocks.LEVER)
                    && containsJob(CleanupTarget.LEVER, leverPos) == false)
            {
                cleanupJobs.addLast(new CleanupJob(CleanupTarget.LEVER, leverPos));
            }
        }
    }

    private boolean containsJob(CleanupTarget type, BlockPos pos)
    {
        for (CleanupJob job : cleanupJobs)
        {
            if (job.type() == type && job.pos().equals(pos))
            {
                return true;
            }
        }

        return false;
    }

    private int countJobs(CleanupTarget type)
    {
        int count = 0;

        for (CleanupJob job : cleanupJobs)
        {
            if (job.type() == type)
            {
                ++count;
            }
        }

        return count;
    }

    private void markResidue(String label, BlockPos pos, int ticks)
    {
        cleanupResidue = true;
        lastOperationMayLeaveResidue = true;

        if (residuePositions.contains(pos) == false)
        {
            residuePositions.add(pos.immutable());
        }

        XtweakLog.warn(LOG_TAG, "清理", "{} {} 回收失败（{} tick 超时 / 够不着），已记为残留",
                label, pos.toShortString(), ticks);
    }

    private boolean finishCleanupWithResidue(ClientLevel level)
    {
        boolean requeued = false;

        if (level != null)
        {
            for (BlockPos pos : placedPistons)
            {
                if (residuePositions.contains(pos) == false && level.getBlockState(pos).is(Blocks.PISTON))
                {
                    requeued |= requeueCleanupOrResidue(CleanupTarget.PISTON, "活塞", pos);
                }
            }

            for (BlockPos pos : placedLevers)
            {
                BlockState leverState = level.getBlockState(pos);
                boolean stillLever = signalSource == PbSignalSource.TORCH && pos.equals(leverPos)
                        ? isTorchBlock(leverState) : leverState.is(Blocks.LEVER);

                if (residuePositions.contains(pos) == false && stillLever)
                {
                    requeued |= requeueCleanupOrResidue(CleanupTarget.LEVER, "拉杆", pos);
                }
            }

            for (BlockPos pos : placedSupports)
            {
                if (residuePositions.contains(pos) == false && level.getBlockState(pos).isAir() == false)
                {
                    requeued |= requeueCleanupOrResidue(CleanupTarget.SUPPORT, "临时支撑", pos);
                }
            }
        }

        if (requeued)
        {
            return true;
        }

        if (residuePositions.isEmpty() == false)
        {
            lastOperationMayLeaveResidue = true;
            cleanupResidue = true;

            XtweakLog.warn(LOG_TAG, "清理", "残留 {} 个，坐标={}，请手动回收",
                    residuePositions.size(), posList(residuePositions));
        }

        finish(success);

        return false;
    }

    private boolean requeueCleanupOrResidue(CleanupTarget type, String label, BlockPos pos)
    {
        if (residuePositions.contains(pos))
        {
            return false;
        }

        int retries = cleanupRetryCounts.getOrDefault(pos, 0);

        if (retries < 2)
        {
            cleanupRetryCounts.put(pos, retries + 1);
            cleanupJobs.addLast(new CleanupJob(type, pos));


            return true;
        }

        markResidue(label, pos, CLEANUP_VERIFY_TICKS);

        return false;
    }
    private String posList(List<BlockPos> list)
    {
        StringBuilder builder = new StringBuilder();

        for (BlockPos pos : list)
        {
            if (builder.length() > 0)
            {
                builder.append(';');
            }

            builder.append(pos.toShortString());
        }

        return builder.length() == 0 ? "无" : builder.toString();
    }
    private boolean mineCleanupTarget(LocalPlayer player, MultiPlayerGameMode gameMode,
            CleanupTarget type, BlockPos pos)
    {
        if (cleanupTarget != type || cleanupTargetPos == null || cleanupTargetPos.equals(pos) == false)
        {
            cleanupTarget = type;
            cleanupTargetPos = pos.immutable();
            cleanupTargetTicks = 0;
            cleanupStarted = runOwnedBoolean(() -> startCleanupMining(player, gameMode, pos));

            if (cleanupStarted == false)
            {
                XtweakLog.warn(LOG_TAG, "清理", "没有可用的挖掘工具，跳过 {} 的清理", pos.toShortString());

                return false;
            }

            SelfActionGuard.runOwned(FEATURE_ID, () -> gameMode.startDestroyBlock(pos, Direction.UP));

            if (PbSharedConfig.CLEANUP_ACCELERATION.getBooleanValue())
            {
                PbGameModeAccessor access = gameModeAccess(gameMode);

                if (access != null)
                {
                    try
                    {
                        access.setDestroyDelay(0);

                        if (cleanupDelaySkipLogged == false)
                        {
                            cleanupDelaySkipLogged = true;

                        }
                    }
                    catch (RuntimeException | LinkageError e)
                    {
                        XtweakLog.warn(LOG_TAG, "清理加速", "清零 destroyDelay 失败，保持原版节奏: {}", e.toString());
                    }
                }
            }
        }

        if (++cleanupTargetTicks > CLEANUP_TARGET_MAX_TICKS)
        {
            return false;
        }

        if (PbSharedConfig.CLEANUP_ACCELERATION.getBooleanValue())
        {
            PbGameModeAccessor access = gameModeAccess(gameMode);
            float threshold = PbSharedConfig.cleanupProgressThreshold();

            if (access != null && threshold < 1.0F)
            {
                try
                {
                    if (access.isDestroyingBlock()
                            && pos.equals(access.getDestroyBlockPos())
                            && access.getDestroyProgress() >= threshold)
                    {
                        access.setDestroyProgress(1.0F);
                    }
                }
                catch (RuntimeException | LinkageError ignored)
                {
                }
            }
        }

        SelfActionGuard.runOwned(FEATURE_ID, () -> gameMode.continueDestroyBlock(pos, Direction.UP));

        return true;
    }


    private boolean plan(ClientLevel level, LocalPlayer player)
    {
        signalSource = configuredSignalSource();
        List<Block> fastSupportBlocks = signalSource == PbSignalSource.LEVER
                && PbSharedConfig.FAST_SUPPORT.getBooleanValue()
                && fastSupportFallback == false ? PbBlockFinder.configuredSupportBlocks() : List.of();
        PbBlockFinder.Search search = PbBlockFinder.findPlacement(level, player, targetPos, failedPistonSlots,
                signalSource, fastSupportBlocks);

        if (search.success() == false)
        {
            lastFailureReason = search.failure();

            return false;
        }

        PbBlockFinder.Placement placement = search.placement();

        pistonPos = placement.pistonPos();
        pistonFacing = placement.pistonFacing();
        leverPos = placement.leverPos();
        leverAttachDir = placement.leverAttachDir();
        needPlacePiston = placement.needPlacePiston();
        needPlaceLever = placement.needPlaceLever();
        needPowerLever = placement.needPowerLever();
        supportPos = placement.supportPos();
        needPlaceSupport = placement.needPlaceSupport();
        supportBlock = needPlaceSupport ? placement.supportBlock() : null;
        supportItem = supportBlock == null ? null : supportBlock.asItem();

        bedrockDir = directionBetween(pistonPos, targetPos);

        if (bedrockDir == null)
        {
            lastFailureReason = "活塞与目标不在一条轴上，布局异常";

            return false;
        }

        if (PbBlockFinder.isInReach(player, pistonPos) == false
                || PbBlockFinder.isInReach(player, leverPos) == false)
        {
            lastFailureReason = "装置位置超出交互距离，靠近一点再试";

            return false;
        }

        return checkMaterials(player);
    }

    private boolean checkMaterials(LocalPlayer player)
    {
        int totalPistons = PbBlockFinder.countInInventory(player, Items.PISTON);
        int needPistons = (needPlacePiston ? 1 : 0) + 1;

        if (totalPistons < needPistons)
        {
            lastFailureReason = "活塞不够：需要 " + needPistons + " 个，背包里只有 " + totalPistons + " 个";

            return false;
        }

        if (needPlaceSupport)
        {
            if (supportItem == null || PbBlockFinder.countInInventory(player, supportItem) < 1)
            {
                lastFailureReason = "附着方块不够：加速模式需要 1 个白名单方块（可回退到普通支撑）";

                return false;
            }
        }

        Item signal = signalItem();

        if (needPlaceLever)
        {
            int totalSignals = PbBlockFinder.countInInventory(player, signalItem());

            if (totalSignals < 1)
            {
                lastFailureReason = "激励源不够：需要 1 个" + (signalSource == PbSignalSource.TORCH ? "红石火把" : "拉杆");

                return false;
            }
        }

        int emptyHotbarSlots = 0;

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            if (player.getInventory().getItem(i).isEmpty())
            {
                ++emptyHotbarSlots;
            }
        }

        int fromBackpack = 0;

        if (PbBlockFinder.countInHotbar(player, Items.PISTON)
                + PbBlockFinder.countInOffhand(player, Items.PISTON) < needPistons)
        {
            ++fromBackpack;
        }

        if (needPlaceSupport && supportItem != null
                && PbBlockFinder.countInHotbar(player, supportItem)
                + PbBlockFinder.countInOffhand(player, supportItem) < 1)
        {
            ++fromBackpack;
        }

        if (needPlaceLever
                && PbBlockFinder.countInHotbar(player, signal)
                + PbBlockFinder.countInOffhand(player, signal) < 1)
        {
            ++fromBackpack;
        }

        if (fromBackpack > emptyHotbarSlots)
        {
            lastFailureReason = "材料不足：快捷栏没有空格承接从主背包取出的材料（需要 " + fromBackpack
                    + " 个空快捷栏格，当前 " + emptyHotbarSlots + " 个）：腾出一格再试";

            return false;
        }

        return true;
    }

    private void fail(String reason)
    {
        lastFailureReason = reason;
        success = false;
        pendingScene = null;
        phase = Phase.CLEANUP;
        cleanupTicks = 0;
        cleanupStarted = false;
        cleanupTarget = CleanupTarget.NONE;
        cleanupTargetPos = null;
        cleanupTargetTicks = 0;
        leverPowerOffAttempts = 0;

        XtweakLog.warn(LOG_TAG, "强制破坏", "失败：{}", reason);
    }

    private void hardAbort(String reason)
    {
        XtweakLog.warn(LOG_TAG, "强制破坏", "中断：{}", reason);

        boolean report = reportToPlayer;

        boolean residue = placedPiston || placedLever || cleanupResidue;

        resetSession();

        PbBreaker.recordFinished(false, report ? reason : null, residue, 0L);

        if (report)
        {
            reportToPlayer = false;
            lastFailureReason = reason;
            LocalPlayer player = Minecraft.getInstance() == null ? null : Minecraft.getInstance().player;

            if (player != null)
            {
                player.displayClientMessage(Component.translatable(
                        "xtweak.message.pistonForceBreakFailure", reason), true);
            }
        }
    }

    private void finish(boolean ok)
    {
        LocalPlayer player = Minecraft.getInstance() == null ? null : Minecraft.getInstance().player;

        restoreServerView();

        if (reportToPlayer && player != null)
        {
            Component message = ok
                    ? Component.translatable("xtweak.message.pistonForceBreakSuccess")
                    : Component.translatable("xtweak.message.pistonForceBreakFailure",
                            lastFailureReason == null ? "未知原因" : lastFailureReason);

            player.displayClientMessage(message, true);
        }

        String reason = lastFailureReason;
        String targetName = posName(targetPos);
        boolean residue = lastOperationMayLeaveResidue;

        accountPhaseTime(phase);

        long totalTicks = this.ticksPlace + this.ticksPower + this.ticksMine + this.ticksVerify + this.ticksCleanup;
        long placeTicks = this.ticksPlace;
        long powerTicks = this.ticksPower;
        long mineTicksTotal = this.ticksMine;
        long verifyTicksTotal = this.ticksVerify;
        long cleanupTicksTotal = this.ticksCleanup;

        if (slowDiag)
        {
            XtweakLog.debug(LOG_TAG, "PB 慢镐", "结果={} 原因={} 目标={} 活塞={}",
                    ok ? "成功" : "失败", primaryFailureReason != null ? primaryFailureReason : reason,
                    targetName, posName(pistonPos));
        }

        XtweakLog.debug(LOG_TAG, "PB 阶段耗时",
                "{} 目标={} 总={} tick（放置 {} / 通电 {} / 挖掘 {} / 校验 {} / 清理 {}）",
                ok ? "成功" : "失败", targetName, totalTicks,
                placeTicks, powerTicks, mineTicksTotal, verifyTicksTotal, cleanupTicksTotal);

        if (ok == false)
        {
            XtweakLog.info(LOG_TAG, "PB 失败", "原因={} 目标={}",
                    primaryFailureReason != null ? primaryFailureReason : reason, targetName);
        }

        resetSession();

        lastFailureReason = ok ? null : reason;
        finishedSuccessfully = ok;
        lastOperationSuccessful = ok;
        PbBreaker.recordFinished(ok, reason, residue, totalTicks);


    }

    private boolean hasResidue(ClientLevel level)
    {
        if (cleanupResidue || residuePositions.isEmpty() == false)
        {
            return true;
        }

        if (level == null)
        {
            return placedPiston || placedLever || placedPistons.isEmpty() == false || placedLevers.isEmpty() == false;
        }

        for (BlockPos pos : placedPistons)
        {
            if (level.getBlockState(pos).is(Blocks.PISTON))
            {
                return true;
            }
        }

        for (BlockPos pos : placedLevers)
        {
            if (level.getBlockState(pos).is(Blocks.LEVER))
            {
                return true;
            }
        }

        boolean pistonLeft = placedPiston && pistonPos != null
                && level.getBlockState(pistonPos).is(Blocks.PISTON);
        boolean leverLeft = placedLever && leverPos != null
                && level.getBlockState(leverPos).is(Blocks.LEVER);

        return pistonLeft || leverLeft;
    }

    private void recordPlacedPiston(BlockPos pos)
    {
        placedPiston = true;

        if (pos != null && placedPistons.contains(pos) == false)
        {
            placedPistons.add(pos.immutable());
        }
    }

    private void removePlacedPiston(BlockPos pos)
    {
        if (pos != null && placedPistons.remove(pos))
        {
        }
    }

    private void recordPlacedLever(BlockPos pos)
    {
        placedLever = true;

        if (pos != null && placedLevers.contains(pos) == false)
        {
            placedLevers.add(pos.immutable());
        }
    }

    private void recordPlacedSupport(BlockPos pos)
    {
        if (pos != null && placedSupports.contains(pos) == false)
        {
            placedSupports.add(pos.immutable());
        }
    }


    private boolean cutPower(LocalPlayer player, MultiPlayerGameMode gameMode, BlockPos leverPos)
    {
        BlockState state = player.level().getBlockState(leverPos);

        if (state.is(Blocks.LEVER) == false)
        {
            lastFailureReason = "需要断信号时拉杆已经不见了（可能附着面不稳定）";

            XtweakLog.warn(LOG_TAG, "断信号", "失败：拉杆已不存在（{}），无法断电", posName(leverPos));

            return false;
        }

        if (state.getValue(LeverBlock.POWERED) == false)
        {

            return true;
        }

        Vec3 center = Vec3.atCenterOf(leverPos);
        double distance = player.getEyePosition().distanceTo(center);
        Direction face = chooseLeverClickFace(player, leverPos);
        Direction[] faces = { face, face.getOpposite(), Direction.UP };
        InteractionResult lastResult = null;
        boolean serverLikelyToggled = false;


        for (int attempt = 0; attempt < faces.length; ++attempt)
        {
            Direction clickFace = faces[attempt];
            Vec3 hitVec = center.add(
                    clickFace.getStepX() * 0.5D, clickFace.getStepY() * 0.5D, clickFace.getStepZ() * 0.5D);
            BlockHitResult hitResult = new BlockHitResult(hitVec, clickFace, leverPos, false);

            lastResult = gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hitResult);

            BlockState after = player.level().getBlockState(leverPos);


            if (after.is(Blocks.LEVER) == false)
            {
                lastFailureReason = "断信号时拉杆被破坏（附着面不稳定）";

                XtweakLog.warn(LOG_TAG, "断信号", "失败：点击后拉杆被破坏（附着面不稳定）");

                return false;
            }

            if (after.getValue(LeverBlock.POWERED) == false)
            {

                return true;
            }

            if (lastResult != null && lastResult.consumesAction())
            {
                serverLikelyToggled = true;


                break;
            }
        }

        if (serverLikelyToggled)
        {

            return true;
        }

        try
        {
            Direction fallbackFace = face;
            Vec3 fallbackHitVec = center.add(
                    fallbackFace.getStepX() * 0.5D, fallbackFace.getStepY() * 0.5D, fallbackFace.getStepZ() * 0.5D);
            BlockHitResult fallbackHit = new BlockHitResult(fallbackHitVec, fallbackFace, leverPos, false);

            player.connection.send(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, fallbackHit, 0));


            return true;
        }
        catch (RuntimeException e)
        {
            XtweakLog.warn(LOG_TAG, "断信号", "直发 ServerboundUseItemOnPacket 也失败: {}", e.toString());
        }

        lastFailureReason = "拉杆没有关掉（点击结果=" + lastResult + "）";

        XtweakLog.warn(LOG_TAG, "断信号", "失败：{} 次点击后 POWERED 仍为 true，result={}",
                faces.length, lastResult);

        return false;
    }


    private Direction chooseLeverClickFace(LocalPlayer player, BlockPos leverPos)
    {
        Vec3 delta = player.getEyePosition().subtract(Vec3.atCenterOf(leverPos));

        double ax = Math.abs(delta.x);
        double ay = Math.abs(delta.y);
        double az = Math.abs(delta.z);

        if (ax >= ay && ax >= az)
        {
            return delta.x >= 0.0D ? Direction.EAST : Direction.WEST;
        }

        if (ay >= ax && ay >= az)
        {
            return delta.y >= 0.0D ? Direction.UP : Direction.DOWN;
        }

        return delta.z >= 0.0D ? Direction.SOUTH : Direction.NORTH;
    }

    private void placeFreshPiston(LocalPlayer player, MultiPlayerGameMode gameMode, PbScene scene)
    {
        BlockPos pos = scene.pistonPos();
        ClientLevel level = Minecraft.getInstance() == null ? null : Minecraft.getInstance().level;
        BlockState current = level == null ? null : level.getBlockState(pos);
        ItemStack held = player.getMainHandItem();


        if (level == null)
        {
            lastFailureReason = "替换活塞：客户端世界为空";

            XtweakLog.warn(LOG_TAG, "替换活塞", "跳过放置：客户端世界为空（pistonPos={}）", posName(pos));

            return;
        }

        if (current.isAir() == false)
        {
        }

        InteractionHand hand = findPistonHand(player);

        if (hand == null)
        {
            lastFailureReason = "背包里没有活塞可用于替换";

            XtweakLog.warn(LOG_TAG, "替换活塞", "跳过放置：手里/快捷栏/副手找不到可放置的活塞（pistonPos={}）",
                    posName(pos));

            return;
        }

        final InteractionHand pistonHand = hand;

        Direction facing = scene.bedrockDir();
        BlockPos hitPos = pos.relative(facing.getOpposite());
        Vec3 hitVec = Vec3.atCenterOf(hitPos).add(
                facing.getStepX() * 0.5D, facing.getStepY() * 0.5D, facing.getStepZ() * 0.5D);
        BlockHitResult hitResult = new BlockHitResult(hitVec, facing, pos, false);


        try
        {
            SelfActionGuard.runOwned(FEATURE_ID, () ->
            {
                sendRotationFor(player, facing);
                useItemOnWithView(player, gameMode, pistonHand, hitResult, facing);
            });
        }
        catch (RuntimeException e)
        {
            lastFailureReason = "放替换活塞时抛异常: " + e;

            XtweakLog.warn(LOG_TAG, "替换活塞", "放置时抛异常（本次按失败处理）: {}", e.toString());

            return;
        }

        placedPiston = true;
        recordPlacedPiston(pos);

        BlockState after = level.getBlockState(pos);
        boolean placedLocally = after.is(Blocks.PISTON);

        if (placedLocally)
        {
            Direction actualFacing = after.getValue(PistonBaseBlock.FACING);

            if (actualFacing != facing)
            {
                XtweakLog.warn(LOG_TAG, "替换活塞",
                        "真实朝向与规划不一致：pos={} 期望={} 实际={}（检查水平朝向的 Rot 包时序）",
                        posName(pos), facing, actualFacing);
            }
        }


        if (placedLocally == false)
        {
            lastFailureReason = "替换活塞没有放上（服务器可能拒绝了这次放置）";

            XtweakLog.warn(LOG_TAG, "替换活塞", "客户端预测未变成活塞（服务端可能拒绝或延迟），等待 VERIFY：{}", posName(pos));
        }

        protectFreshPiston(pos);
    }

    private void placeBlockWithView(LocalPlayer player, MultiPlayerGameMode gameMode,
            BlockPos pos, Direction facing)
    {
        BlockPos hitPos = pos.relative(facing.getOpposite());
        Vec3 hitVec = Vec3.atCenterOf(hitPos).add(
                facing.getStepX() * 0.5D, facing.getStepY() * 0.5D, facing.getStepZ() * 0.5D);
        BlockHitResult hitResult = new BlockHitResult(hitVec, facing, pos, false);

        useItemOnWithView(player, gameMode, InteractionHand.MAIN_HAND, hitResult, facing);
    }

    private void placeLeverWithView(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        BlockPos attachTarget = leverPos.relative(leverAttachDir);
        Direction clickFace = leverAttachDir.getOpposite();
        Vec3 hitVec = Vec3.atCenterOf(attachTarget).add(
                clickFace.getStepX() * 0.5D, clickFace.getStepY() * 0.5D, clickFace.getStepZ() * 0.5D);
        BlockHitResult hitResult = new BlockHitResult(hitVec, clickFace, attachTarget, false);

        useItemOnWithView(player, gameMode, InteractionHand.MAIN_HAND, hitResult, clickFace);
    }

    private void useItemOnWithView(LocalPlayer player, MultiPlayerGameMode gameMode,
            InteractionHand hand, BlockHitResult hitResult, Direction viewDir)
    {
        float[] yawPitch = yawPitch(viewDir);
        float oldXRot = player.getXRot();
        float oldYRot = player.getYRot();
        float oldYHeadRot = player.yHeadRot;

        try
        {
            player.setXRot(yawPitch[1]);
            player.setYRot(yawPitch[0]);
            player.yHeadRot = yawPitch[0];

            gameMode.useItemOn(player, hand, hitResult);
        }
        finally
        {
            player.setXRot(oldXRot);
            player.setYRot(oldYRot);
            player.yHeadRot = oldYHeadRot;
        }
    }

    private void useItemOnAt(LocalPlayer player, MultiPlayerGameMode gameMode, BlockPos pos, Direction face)
    {
        gameMode.useItemOn(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
    }

    private void sendRotationFor(LocalPlayer player, Direction viewDir)
    {
        float[] yawPitch = yawPitch(viewDir);

        player.connection.send(new ServerboundMovePlayerPacket.Rot(
                yawPitch[0], yawPitch[1], player.onGround(), false));
    }

    private void restoreServerView()
    {
        if (serverViewRedirected == false)
        {
            return;
        }

        serverViewRedirected = false;

        LocalPlayer player = Minecraft.getInstance() == null ? null : Minecraft.getInstance().player;

        if (player == null)
        {
            return;
        }

        try
        {
            SelfActionGuard.runOwned(FEATURE_ID, () -> player.connection.send(
                    new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround(), false)));
        }
        catch (RuntimeException ignored)
        {
        }
    }


    private static final int PB_LEDGER_OWNER = 5;

    private boolean ensureMaterialInHand(LocalPlayer player, MultiPlayerGameMode gameMode, Item item)
    {
        if (item == null || player == null || gameMode == null)
        {
            return false;
        }

        if (runOwnedBoolean(() -> switchToHotbarItem(player, item)))
        {
            return true;
        }

        return runOwnedBoolean(() -> acquireMaterial(player, gameMode, item));
    }

    private boolean acquireMaterial(LocalPlayer player, MultiPlayerGameMode gameMode, Item item)
    {
        boolean previousAllowBackpack = FarmHotbarSupply.allowBackpack();
        java.util.Set<Integer> previousSlots = FarmHotbarSupply.allowedHotbarSlots();
        boolean previousPreferOffhand = FarmHotbarSupply.preferOffhand();

        FarmHotbarSupply.setAcquireOwner(PB_LEDGER_OWNER);
        FarmHotbarSupply.setAllowBackpack(ink.xiuming.xtweak.feature.SupplySettings.backpackEnabled());
        FarmHotbarSupply.setAllowedHotbarSlots(java.util.Set.of());
        FarmHotbarSupply.setPreferOffhand(false);

        try
        {
            int result = FarmHotbarSupply.acquire(player, gameMode, item);

            return result == FarmHotbarSupply.RESULT_HELD || result == FarmHotbarSupply.RESULT_SWITCHED;
        }
        finally
        {
            FarmHotbarSupply.setAcquireOwner(0);
            FarmHotbarSupply.setAllowBackpack(previousAllowBackpack);
            FarmHotbarSupply.setAllowedHotbarSlots(previousSlots);
            FarmHotbarSupply.setPreferOffhand(previousPreferOffhand);
        }
    }

    private boolean ensureStillHolding(LocalPlayer player, MultiPlayerGameMode gameMode, Item item, String what)
    {
        if (item == null || player == null)
        {
            return false;
        }

        if (player.getMainHandItem().is(item))
        {
            return true;
        }

        if (ensureMaterialInHand(player, gameMode, item))
        {
            return true;
        }

        fail("材料不足：" + what + "在放块前被换走了（" + FarmHotbarSupply.lastMissingReason() + "）");

        return false;
    }

    private void releaseMaterial(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (player == null)
        {
            return;
        }

        FarmHotbarSupply.releaseNoTarget(player, gameMode, PB_LEDGER_OWNER);
    }

    private boolean ensurePistonReserve(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (PbBlockFinder.countInHotbar(player, Items.PISTON)
                + PbBlockFinder.countInOffhand(player, Items.PISTON) >= 1)
        {
            return true;
        }

        return ensureMaterialInHand(player, gameMode, Items.PISTON);
    }

    private boolean switchToHotbarItem(LocalPlayer player, Item item)
    {
        Inventory inventory = player.getInventory();

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.is(item))
            {
                autoSelected = true;
                autoSelectedSlot = i;
                switchToSlot(player, i);

                return true;
            }
        }

        return false;
    }

    private void switchToSlot(LocalPlayer player, int slot)
    {
        if (slot < 0 || slot >= Inventory.getSelectionSize())
        {
            return;
        }

        if (player.getInventory().getSelectedSlot() == slot)
        {
            return;
        }

        FarmHotbarSupply.selectSlotNow(player, slot);
    }

    private boolean runOwnedBoolean(BooleanSupplier action)
    {
        if (action == null)
        {
            return false;
        }

        boolean[] result = { false };
        SelfActionGuard.runOwned(FEATURE_ID, () -> result[0] = action.getAsBoolean());

        return result[0];
    }

    private int findFastestCorrectToolSlot(LocalPlayer player)
    {
        Inventory inventory = player.getInventory();
        int bestSlot = -1;
        float bestSpeed = -1.0F;

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (isCorrectPistonTool(stack) == false)
            {
                continue;
            }

            float speed = effectiveMiningSpeed(stack);

            if (speed > bestSpeed)
            {
                bestSpeed = speed;
                bestSlot = i;
            }
        }

        return bestSlot;
    }

    private int findEmptyHotbarSlot(LocalPlayer player)
    {
        Inventory inventory = player.getInventory();

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            if (inventory.getItem(i).isEmpty())
            {
                return i;
            }
        }

        return -1;
    }

    private boolean isCorrectPistonTool(ItemStack stack)
    {
        return stack != null && stack.isEmpty() == false
                && stack.isCorrectToolForDrops(Blocks.PISTON.defaultBlockState());
    }

    private boolean startCleanupMining(LocalPlayer player, MultiPlayerGameMode gameMode, BlockPos pos)
    {
        gameMode.stopDestroyBlock();

        BlockState targetState = player.level().getBlockState(pos);
        int bestSlot = findFastestMiningSlotFor(player, targetState);

        if (bestSlot >= 0)
        {
            autoSelected = true;
            autoSelectedSlot = bestSlot;
            switchToSlot(player, bestSlot);

        }
        else
        {
        }

        logMiningStart(pos, targetState, player, "CLEANUP");

        return true;
    }

    private int findFastestMiningSlotFor(LocalPlayer player, BlockState targetState)
    {
        Inventory inventory = player.getInventory();
        int bestSlot = -1;
        float bestSpeed = -1.0F;

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() || stack.isCorrectToolForDrops(targetState) == false)
            {
                continue;
            }

            float speed = effectiveMiningSpeedFor(stack, targetState);

            if (speed > bestSpeed)
            {
                bestSpeed = speed;
                bestSlot = i;
            }
        }

        return bestSlot;
    }

    private void logMiningStart(BlockPos pos, BlockState state, LocalPlayer player, String stage)
    {
        ItemStack tool = player.getMainHandItem();
        float speed = effectiveMiningSpeedFor(tool, state);
        boolean correct = tool.isEmpty() == false && tool.isCorrectToolForDrops(state);
        float hardness = state.getDestroySpeed(player.level(), pos);
        float perTick = (speed <= 0.0F || hardness <= 0.0F) ? 0.0F : speed / hardness / 30.0F;
        int ticks = perTick <= 0.0F ? -1 : (int) Math.ceil(1.0F / perTick) + miningDelayTicks(stage);

    }

    private int miningDelayTicks(String stage)
    {
        if ("CLEANUP".equals(stage) && PbSharedConfig.CLEANUP_ACCELERATION.getBooleanValue())
        {
            return 0;
        }

        return 5;
    }

    private String blockId(BlockState state)
    {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    private int findFastestMiningSlot(LocalPlayer player)
    {
        Inventory inventory = player.getInventory();
        int bestToolSlot = -1;
        float bestToolSpeed = -1.0F;
        int bestAnySlot = -1;
        float bestAnySpeed = -1.0F;

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            ItemStack stack = inventory.getItem(i);
            float speed = effectiveMiningSpeed(stack);

            if (isCorrectPistonTool(stack) && speed > bestToolSpeed)
            {
                bestToolSpeed = speed;
                bestToolSlot = i;
            }

            if (speed > bestAnySpeed)
            {
                bestAnySpeed = speed;
                bestAnySlot = i;
            }
        }

        if (bestToolSlot >= 0)
        {
            return bestToolSlot;
        }

        return bestAnySlot;
    }

    private void restorePlayerSlotIfOurs(LocalPlayer player)
    {
        if (autoSelected == false)
        {
            autoSelectedSlot = -1;
            playerChosenSlot = -1;

            return;
        }

        int original = playerChosenSlot >= 0 ? playerChosenSlot : originalSelectedSlot;
        int ours = autoSelectedSlot;
        autoSelected = false;
        autoSelectedSlot = -1;
        playerChosenSlot = -1;

        if (player == null || ours < 0)
        {
            return;
        }

        if (player.getInventory().getSelectedSlot() != ours)
        {

            return;
        }

        if (original >= 0 && original < Inventory.getSelectionSize())
        {
            SelfActionGuard.runOwned(FEATURE_ID, () -> switchToSlot(player, original));
        }
    }

    private float effectiveMiningSpeed(ItemStack stack)
    {
        return effectiveMiningSpeedFor(stack, Blocks.PISTON.defaultBlockState());
    }

    private float effectiveMiningSpeedFor(ItemStack stack, BlockState state)
    {
        if (stack == null || stack.isEmpty())
        {
            return 1.0F;
        }

        float base = stack.getDestroySpeed(state);
        int efficiency = efficiencyLevel(stack);

        if (efficiency > 0 && base > 1.0F)
        {
            base += efficiency * efficiency + 1;
        }

        return base;
    }

    private int efficiencyLevel(ItemStack stack)
    {
        ItemEnchantments enchantments = stack.getEnchantments();

        if (enchantments == null)
        {
            return 0;
        }

        for (var entry : enchantments.entrySet())
        {
            if (entry.getKey().is(Enchantments.EFFICIENCY))
            {
                return entry.getValue();
            }
        }

        return 0;
    }

    private InteractionHand findPistonHand(LocalPlayer player)
    {
        Inventory inventory = player.getInventory();

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.is(Items.PISTON))
            {
                autoSelected = true;
                autoSelectedSlot = i;
                switchToSlot(player, i);

                return InteractionHand.MAIN_HAND;
            }
        }

        ItemStack offhand = inventory.getItem(Inventory.SLOT_OFFHAND);

        return offhand.isEmpty() == false && offhand.is(Items.PISTON)
                ? InteractionHand.OFF_HAND
                : null;
    }

    private void logLeverReuseDiagnostic(ClientLevel level, LocalPlayer player, PbBlockFinder.Placement placement)
    {
        if (reuseDiagnosed)
        {
            return;
        }

        reuseDiagnosed = true;

        BlockPos existingLever = null;
        int slots = 0;

        for (Direction dir : Direction.values())
        {
            BlockPos pos = placement.pistonPos().relative(dir);
            BlockState state = level.getBlockState(pos);

            if (state.is(Blocks.LEVER) && pos.equals(targetPos) == false)
            {
                existingLever = pos;
                slots = countLeverAdjacentPistonSlots(level, pos);
                break;
            }
        }


        PbQueue.recordLeverReuseDiagnostic(existingLever != null);
    }

    private int countLeverAdjacentPistonSlots(ClientLevel level, BlockPos leverPos)
    {
        int count = 0;

        for (Direction dir : Direction.values())
        {
            BlockPos pos = leverPos.relative(dir);

            if (pos.equals(targetPos))
            {
                continue;
            }

            BlockState state = level.getBlockState(pos);

            if (state.isAir() || state.canBeReplaced())
            {
                ++count;
            }
        }

        return count;
    }

    private PbSignalSource configuredSignalSource()
    {
        Object value = PbSharedConfig.SIGNAL_SOURCE.getOptionListValue();

        return value instanceof PbSignalSource source ? source : PbSignalSource.LEVER;
    }

    private Item signalItem()
    {
        return signalSource == PbSignalSource.TORCH ? Items.REDSTONE_TORCH : Items.LEVER;
    }

    private boolean isTorchBlock(BlockState state)
    {
        return state.is(Blocks.REDSTONE_TORCH) || state.is(Blocks.REDSTONE_WALL_TORCH);
    }

    private boolean ensureTorchBroken(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        return true;
    }
    private boolean wouldCompleteNext(LocalPlayer player, ClientLevel level, BlockState pistonState)
    {
        PbGameModeAccessor access = gameModeAccess(Minecraft.getInstance() == null ? null : Minecraft.getInstance().gameMode);

        if (access == null)
        {
            return false;
        }

        float progress = access.getDestroyProgress();
        float perCall = pistonState.getDestroyProgress(player, level, pistonPos);

        return progress + perCall >= 1.0F;
    }

    private void breakBlockInstantly(LocalPlayer player, MultiPlayerGameMode gameMode, BlockPos pos)
    {
        SelfActionGuard.runOwned(FEATURE_ID, () ->
        {
            gameMode.startDestroyBlock(pos, Direction.UP);

            PbGameModeAccessor access = gameModeAccess(gameMode);

            if (access != null)
            {
                try
                {
                    access.setDestroyDelay(0);
                    access.setDestroyProgress(1.0F);
                }
                catch (RuntimeException | LinkageError ignored)
                {
                }
            }

            gameMode.continueDestroyBlock(pos, Direction.UP);
        });
    }

    private Direction directionBetween(BlockPos from, BlockPos to)
    {
        int dx = to.getX() - from.getX();
        int dy = to.getY() - from.getY();
        int dz = to.getZ() - from.getZ();

        if (dx != 0)
        {
            return Direction.fromAxisAndDirection(Direction.Axis.X,
                    dx > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
        }

        if (dy != 0)
        {
            return Direction.fromAxisAndDirection(Direction.Axis.Y,
                    dy > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
        }

        if (dz != 0)
        {
            return Direction.fromAxisAndDirection(Direction.Axis.Z,
                    dz > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
        }

        return null;
    }

    private float[] yawPitch(Direction direction)
    {
        float yaw = switch (direction)
        {
            case SOUTH -> 180.0F;
            case EAST -> 90.0F;
            case NORTH -> 0.0F;
            case WEST -> -90.0F;
            default -> 0.0F;
        };

        float pitch = switch (direction)
        {
            case UP -> 90.0F;
            case DOWN -> -90.0F;
            default -> 0.0F;
        };

        return new float[] { yaw, pitch };
    }

    private Direction clickFaceForFacing(Direction facing)
    {
        return facing.getOpposite();
    }




    private void protectFreshPiston(BlockPos pos)
    {
        protectedPos = pos;
        protectedUntilMs = System.currentTimeMillis() + FRESH_PISTON_PROTECT_MS;
    }
}
