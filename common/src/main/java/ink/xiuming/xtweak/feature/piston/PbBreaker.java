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

/**
 * 「活塞强制破坏」的外壳：<b>会话注册表 + 包序场景队列 + 对外 API</b>。
 *
 * <h2>拆成 PbBreaker + PbBreakSession 的原因</h2>
 *
 * <p>单格的全部状态（阶段、计数、坐标、节流、清理目标……）在 {@link PbBreakSession}；
 * 本类只做三件事：</p>
 * <ol>
 *   <li><b>注册表</b>：{@code 目标坐标 → 会话}，同坐标重复开工不会重复开账；</li>
 *   <li><b>场景队列</b>：破坏包 HEAD 时把 {@link PbScene} 入队，包发出后的 RETURN 取队首消费。
 *       单场景时就是「入队即出队」，行为与原来的单个 {@code pendingScene} 完全一致；</li>
 *   <li><b>对外 API</b>：{@code startBreak / tick / isBusy / reset / cancel / ...} 保持原签名，
 *       手动入口、批量队列、攻击守卫 mixin 一行都不用改。</li>
 * </ol>
 *
 * <h2>本轮在飞上限</h2>
 *
 * <p>本轮是纯结构改造，<b>行为必须与改造前完全一致</b>：注册表里最多只有一个活跃会话。
 * 因此 {@link #startBreak} 在已有活跃会话时仍然返回「上一次强制破坏还没结束」。
 * 真正的并行上限在调用方（{@link PbQueue}）的 {@code MAX_IN_FLIGHT}，本轮固定为 1；
 * 以后开并行只需改那里，并允许这里注册多个会话。</p>
 *
 * <h2>包序绝对不动的部分</h2>
 *
 * <p>{@code destroyBlock} HEAD 仍然只做「记录场景 + 断信号」，{@code startPrediction} RETURN
 * 仍然只做「放替换活塞」；本类只是把「一个字段」换成了「一个按顺序消费的队列」。</p>
 */
public final class PbBreaker
{
    /** 场景队列硬上限：堆积超过它说明 HEAD/RETURN 配对异常，宁可放弃本次放置也不放错位置。 */
    private static final int MAX_PENDING_SCENES = 4;

    private static final String LOG_TAG = "活塞强制破坏";

    /** 目标坐标 → 会话。本轮最多一个元素，但结构上已经是 Map。 */
    private static final Map<BlockPos, PbBreakSession> SESSIONS = new LinkedHashMap<>();
    /** 每个目标已失败过的活塞位：重试时强制换位/换朝向。 */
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

    /** 等待 RETURN 消费的破坏场景（按入队顺序消费）。 */
    private static final Deque<PbScene> PENDING_SCENES = new ArrayDeque<>();

    /** 断信号内部会再触发一次预测；这期间不能让那次 RETURN 提前消费场景。 */
    private static boolean inCutPower;

    private static boolean tickHandlerInstalled;

    private static String lastFailureReason;
    private static boolean lastOperationSuccessful;
    private static boolean lastOperationMayLeaveResidue;
    private static long lastOperationTotalTicks;

    private PbBreaker()
    {
    }

    // ==================================================================
    // 一、对外查询 / 开工 / 停止
    // ==================================================================

    /** 当前是否有活跃会话（旧语义：状态机不是 IDLE）。 */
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

    /** 当前是否有活跃会话（批量队列容量判断用，语义与 {@link #isBusy()} 相同）。 */
    public static boolean hasActiveSessions()
    {
        return isBusy();
    }

    /** 当前活跃会话数（本轮 0 或 1；并行时由数字控制上限）。 */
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

    /** 上一次会话从开工到结束的总 tick（批量耗时统计用；未开始过为 0）。 */
    public static long lastOperationTotalTicks()
    {
        return lastOperationTotalTicks;
    }

    /** 会话结束时回报结果（由 {@link PbBreakSession} 调用；保持旧静态字段语义）。 */
    static void recordFinished(boolean ok, String reason, boolean residue, long totalTicks)
    {
        lastOperationSuccessful = ok;
        lastOperationMayLeaveResidue = residue;
        lastOperationTotalTicks = totalTicks;
        lastFailureReason = ok ? null : reason;
    }

    /** 当前活跃会话的破块目标（高亮渲染只读；无会话返回 null）。 */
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

    /** 当前活跃会话的活塞位置（可选高亮用）。 */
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

    /** 当前活跃会话的拉杆位置（可选高亮用）。 */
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

    /** 当前阶段名（诊断日志用）。 */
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

    /**
     * 开始处理一格（对外签名与旧实现一致）。
     *
     * @return true = 已接管这一格
     */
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

        // 下面这几行只用于历史日志字段，已不再参与判定（2026-10-20 核对：TORCH 路线是受支持的，
        // 只是「不能秒破活塞时拒绝」，见 PbInstantBreak / PbBreakSession.startSession）。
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
            // 同坐标重复开工：幂等（不重复开账，也不改变已有会话）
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

    /** 请求取消所有会话（能清理的走清理）。重复调用只更新原因。 */
    public static void cancel(String reason)
    {
        for (PbBreakSession session : new ArrayList<>(SESSIONS.values()))
        {
            session.cancelSession(reason);
        }
    }

    /** 硬取消：丢弃全部内部状态、必要时恢复服务器视角。不做清理。 */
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

    // ==================================================================
    // 二、逐刻驱动
    // ==================================================================

    /**
     * 推进一刻。
     *
     * <p>本轮注册表里最多一个会话；循环写法是为了以后并行时不用再改这里。
     *
     * @return true = 这一刻有会话刚刚成功结束
     */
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

    /** 客户端 tick 回调（malilib TickHandler，首次开始时懒注册）。 */
    public static void onClientTick(Minecraft minecraft)
    {
        if (SESSIONS.isEmpty())
        {
            return;
        }

 tick(minecraft == null ? null : minecraft.player, minecraft == null ? null : minecraft.gameMode);
    }

    // ==================================================================
    // 三、mixin 钩子
    // ==================================================================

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

        // 断信号内部会再触发一次预测；这一小段窗口内 RETURN 必须什么都不做。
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

    /** 「正在挖本模组这一格的活塞」——给 mixin 在凭证缺失时做二次判据。 */
    public static boolean isMiningOurPiston(BlockPos pos)
    {
        PbBreakSession session = findSessionByPiston(pos);

        return session != null && session.isMiningPiston(pos);
    }

    /** 当前是否有已捕获、但还没被 RETURN 消费的场景。 */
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

    // ==================================================================
    // 四、tick 回调注册
    // ==================================================================

    /**
     * 在 mod 初始化时注册一次客户端 tick 回调。
     *
     * <p>为什么必须在初始化时而不是开工时：malilib 的 {@code TickHandler.onClientTick}
     * 是<b>直接遍历监听器列表</b>的；如果我们在「批量热键 / 队列 tick 回调」里再
     * {@code registerClientTickHandler}，就是在遍历过程中 modCount++ → 触发
     * {@code ConcurrentModificationException}（已实机崩溃）。所以注册只允许发生在
     * 不在 tick 迭代期间：由 {@code XTweakConfigs.Features} 的静态初始化调用本方法。</p>
     */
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
            // 注册失败只影响 tick 驱动；让 startBreak 的 ensure 返回 false 并给出明确原因。
            XtweakLog.warn(LOG_TAG, "注册 tick",
                    "注册强制破坏的客户端 tick 回调失败: {}", throwable.toString());
        }
    }

    /** 启动时已注册则返回 true；这里<b>绝不</b>再注册（原因见 {@link #registerTickHandler()}）。 */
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
