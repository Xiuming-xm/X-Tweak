package ink.xiuming.xtweak.feature.piston;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import fi.dy.masa.malilib.event.TickHandler;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.block.state.BlockState;

public final class PbBreaker
{
    private static final int MAX_PENDING_SCENES = 4;

    private static final String LOG_TAG = "活塞强制破坏";

    private static final Map<BlockPos, PbBreakSession> SESSIONS = new LinkedHashMap<>();
    private static final Map<BlockPos, java.util.Set<BlockPos>> FAILED_PISTONS = new LinkedHashMap<>();

    static java.util.Set<BlockPos> failedPistonsFor(BlockPos target)
    {
        java.util.Set<BlockPos> set = FAILED_PISTONS.get(target);

        return set == null ? java.util.Set.of() : new java.util.LinkedHashSet<>(set);
    }

    static void recordFailedPiston(BlockPos target, BlockPos pistonPos)
    {
        if (target != null && pistonPos != null)
        {
            FAILED_PISTONS.computeIfAbsent(target, k -> new java.util.LinkedHashSet<>()).add(pistonPos);
        }
    }

    static void clearFailedPistons(BlockPos target)
    {
        if (target != null)
        {
            FAILED_PISTONS.remove(target);
        }
    }

    static void clearAllFailedPistons()
    {
        FAILED_PISTONS.clear();
    }

    private static final Deque<PbScene> PENDING_SCENES = new ArrayDeque<>();

    private static boolean inCutPower;

    private static boolean tickHandlerInstalled;

    private static String lastFailureReason;
    private static boolean lastOperationSuccessful;
    private static boolean lastOperationMayLeaveResidue;
    private static long lastOperationTotalTicks;

    private PbBreaker()
    {
    }


    public static boolean isBusy()
    {
        for (PbBreakSession session : SESSIONS.values())
        {
            if (session.isActive())
            {
                return true;
            }
        }

        return false;
    }

    public static boolean hasActiveSessions()
    {
        return isBusy();
    }

    public static int activeSessionCount()
    {
        int count = 0;

        for (PbBreakSession session : SESSIONS.values())
        {
            if (session.isActive())
            {
                ++count;
            }
        }

        return count;
    }

    public static String lastFailureReason()
    {
        return lastFailureReason;
    }

    public static boolean lastOperationSuccessful()
    {
        return lastOperationSuccessful;
    }

    public static boolean lastOperationMayLeaveResidue()
    {
        return lastOperationMayLeaveResidue;
    }

    public static long lastOperationTotalTicks()
    {
        return lastOperationTotalTicks;
    }

    static void recordFinished(boolean ok, String reason, boolean residue, long totalTicks)
    {
        lastOperationSuccessful = ok;
        lastOperationMayLeaveResidue = residue;
        lastOperationTotalTicks = totalTicks;
        lastFailureReason = ok ? null : reason;
    }

    public static BlockPos activeHighlightTarget()
    {
        for (PbBreakSession session : SESSIONS.values())
        {
            if (session.isActive())
            {
                return session.targetPosition();
            }
        }

        return null;
    }

    public static BlockPos activeHighlightPiston()
    {
        for (PbBreakSession session : SESSIONS.values())
        {
            if (session.isActive())
            {
                return session.pistonPosition();
            }
        }

        return null;
    }

    public static BlockPos activeHighlightLever()
    {
        for (PbBreakSession session : SESSIONS.values())
        {
            if (session.isActive())
            {
                return session.leverPosition();
            }
        }

        return null;
    }

    public static String phaseName()
    {
        for (PbBreakSession session : SESSIONS.values())
        {
            if (session.isActive())
            {
                return session.phaseName();
            }
        }

        return "IDLE";
    }

    public static boolean startBreak(LocalPlayer player, MultiPlayerGameMode gameMode, BlockPos target)
    {
        lastFailureReason = null;
        lastOperationSuccessful = false;
        lastOperationMayLeaveResidue = false;

        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft == null ? null : minecraft.level;
        BlockState targetState = (level != null && target != null) ? level.getBlockState(target) : null;
        boolean whitelisted = targetState != null && PbBlockFinder.isWhitelisted(targetState);
        String airFaces = (level != null && target != null) ? adjacentAirFaces(level, target) : "-";

        PbSignalSource signalSource = PbSignalSource.LEVER;
        net.minecraft.world.item.Item signalItem = signalSource == PbSignalSource.TORCH
                ? net.minecraft.world.item.Items.REDSTONE_TORCH : net.minecraft.world.item.Items.LEVER;
        String signalId = signalSource == PbSignalSource.TORCH
                ? "minecraft:redstone_torch" : "minecraft:lever";

        if (player != null)
        {
        }

        if (isBusy())
        {
            lastFailureReason = "上一次强制破坏还没结束";


            return false;
        }

        if (player == null || gameMode == null || target == null)
        {
            lastFailureReason = "还不在世界里";


            return false;
        }

        PbBreakSession existing = SESSIONS.get(target);

        if (existing != null && existing.isActive())
        {
            lastFailureReason = "这一格已经在处理中";

            return false;
        }

        PbBreakSession session = new PbBreakSession();
        boolean started = session.startSession(player, gameMode, target);

        if (started == false)
        {
            lastFailureReason = session.failureReason();


            return false;
        }

        SESSIONS.put(session.targetPosition(), session);


        return true;
    }

    public static void cancel(String reason)
    {
        for (PbBreakSession session : new ArrayList<>(SESSIONS.values()))
        {
            session.cancelSession(reason);
        }
    }

    public static void reset()
    {
        resetInternal();
    }

    private static void resetInternal()
    {
        for (PbBreakSession session : new ArrayList<>(SESSIONS.values()))
        {
            session.resetSession();
        }

        SESSIONS.clear();
        PENDING_SCENES.clear();
        inCutPower = false;
        lastFailureReason = null;
    }


    public static boolean tick(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (SESSIONS.isEmpty())
        {
            return false;
        }

        boolean finished = false;
        Iterator<Map.Entry<BlockPos, PbBreakSession>> iterator = SESSIONS.entrySet().iterator();

        while (iterator.hasNext())
        {
            PbBreakSession session = iterator.next().getValue();
            boolean ok = session.tickSession(player, gameMode);
            finished |= ok;

            if (session.isActive() == false)
            {
                iterator.remove();
            }
        }

        return finished;
    }

    public static void onClientTick(Minecraft minecraft)
    {
        if (SESSIONS.isEmpty())
        {
            return;
        }

 tick(minecraft == null ? null : minecraft.player, minecraft == null ? null : minecraft.gameMode);
    }


    public static void onBlockBreakStarted(BlockPos pos)
    {
        if (inCutPower || pos == null)
        {
            return;
        }

        PbBreakSession session = findSessionByPiston(pos);

        if (session == null || session.isSceneQueued())
        {
            return;
        }

        PbScene scene;

        inCutPower = true;

        try
        {
            scene = session.prepareScene(pos);
        }
        finally
        {
            inCutPower = false;
        }

        if (scene == null)
        {
            return;
        }

        if (PENDING_SCENES.size() >= MAX_PENDING_SCENES)
        {
            PENDING_SCENES.clear();

            for (PbBreakSession other : SESSIONS.values())
            {
                other.setSceneQueued(false);
            }

            XtweakLog.warn(LOG_TAG, "场景队列", "未消费场景堆积超过 {} 个，已清空本次放置（配对异常）",
                    MAX_PENDING_SCENES);

            return;
        }

        PENDING_SCENES.addLast(scene);
    }

    public static void onPredictionSent()
    {
        if (inCutPower)
        {
            return;
        }

        PbScene scene = PENDING_SCENES.pollFirst();

        if (scene == null)
        {
            return;
        }

        PbBreakSession session = findSessionByPiston(scene.pistonPos());

        if (session == null)
        {
            return;
        }

        session.completeScene(scene);
    }

    public static boolean shouldBlockPlayerAttack()
    {
        for (PbBreakSession session : SESSIONS.values())
        {
            if (session.shouldBlockPlayerAttack())
            {
                return true;
            }
        }

        return false;
    }

    public static boolean isMiningOurPiston(BlockPos pos)
    {
        PbBreakSession session = findSessionByPiston(pos);

        return session != null && session.isMiningPiston(pos);
    }

    public static boolean shouldPlaceReplacement()
    {
        for (PbBreakSession session : SESSIONS.values())
        {
            if (session.hasPendingScene())
            {
                return true;
            }
        }

        return false;
    }

    private static PbBreakSession findSessionByPiston(BlockPos pos)
    {
        for (PbBreakSession session : SESSIONS.values())
        {
            BlockPos pistonPos = session.pistonPosition();

            if (session.isActive() && pistonPos != null && pistonPos.equals(pos))
            {
                return session;
            }
        }

        return null;
    }


    public static void registerTickHandler()
    {
        if (tickHandlerInstalled)
        {
            return;
        }

        try
        {
            TickHandler.getInstance().registerClientTickHandler(PbBreaker::onClientTick);
 tickHandlerInstalled = true;
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_TAG, "注册 tick",
                    "注册强制破坏的客户端 tick 回调失败: {}", throwable.toString());
        }
    }

    static boolean ensureTickHandler()
    {
        return tickHandlerInstalled;
    }

    private static String posName(BlockPos pos)
    {
        return pos == null ? "-" : pos.toShortString();
    }

    private static String adjacentAirFaces(ClientLevel level, BlockPos target)
    {
        StringBuilder builder = new StringBuilder();

        for (Direction direction : Direction.values())
        {
            if (level.getBlockState(target.relative(direction)).isAir())
            {
                if (builder.length() > 0)
                {
                    builder.append(',');
                }

                builder.append(direction.getName());
            }
        }

        return builder.length() == 0 ? "无" : builder.toString();
    }
}
