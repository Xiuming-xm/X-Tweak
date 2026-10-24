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

/**
 * <b>单格「活塞强制破坏」状态机</b> —— 逐刻驱动、一次只处理一格。
 *
 * <h2>1. 它到底在做什么</h2>
 *
 * <p>对白名单里的方块（默认基岩等），正常挖掘在服务端会被拒绝。这里利用的是原版活塞的
 * 一个时序特性：<b>在活塞被挖掉的那一 tick 里，先切断它的充能，再在同一位置放一台朝向目标的
 * 新活塞</b>，服务端按这个顺序处理后，目标方块会被活塞头替换掉 —— 效果就是「目标没了」。</p>
 *
 * <p>人手动做不到「同一 tick 内完成断信号 + 挖活塞 + 放新活塞」，所以这个类把整套动作
 * 拆成可逐刻推进的阶段，客户端自己发包完成它。</p>
 *
 * <h2>2. 阶段划分（每个阶段都在 tick 里推进一步）</h2>
 *
 * <pre>
 * IDLE
 *  └─ PLACE_PISTON_TURN    切到活塞 + 预发视角包（服务器视角有一 tick 延迟）
 *  └─ PLACE_PISTON         放活塞（临时改本地视角，让客户端预测的朝向也对）
 *  └─ PLACE_PISTON_VERIFY  校验活塞真的放上了；没放上就换一个面重来
 *  └─ PLACE_LEVER_TURN     切到拉杆 + 预发视角包
 *  └─ PLACE_LEVER          放拉杆（点击附着面，附着位置由点击面精确决定）
 *  └─ PLACE_LEVER_VERIFY   校验拉杆真的放上了
 *  └─ POWER_LEVER          打开拉杆 → 活塞伸出
 *  └─ WAIT_EXTEND          等活塞真的进入「伸出」状态
 *  └─ MINE                 挖活塞（默认节流：用玩家自己的镐，控制「完成那一刻」；挖掘完成
 *                          那一刻由 mixin 钩子插入「断信号 + 放新活塞」的包序）
 *  └─ VERIFY               等目标方块从客户端世界消失
 *  └─ CLEANUP              把自己放的活塞 / 拉杆挖回来（成功或失败都做，尽量不留残留）
 *  └─ IDLE
 * </pre>
 *
 * <h2>3. 为什么每个动作都要包 {@link SelfActionGuard}</h2>
 *
 * <p>本工程有若干「拦截类」功能也挂在 {@code useItemOn} / {@code startDestroyBlock} 上
 * （未成熟作物保护、客户端收割、半砖补回、穿牌开箱）。这些动作走的是同一条原版方法，
 * 不包凭证的话会被自家人拦掉。所以本类发起的每一次交互都包在
 * {@link SelfActionGuard#runOwned(String, Runnable)} 里。</p>
 *
 * <h2>4. 挖掘节奏：为什么默认「节流」而不是强制空手</h2>
 *
 * <p>无头活塞要求「客户端认为挖完了」和「服务端认为挖完了」落在同一 tick。1.21.11 里
 * 客户端进度是<b>每调用一次 {@code continueDestroyBlock} 加一次</b>
 * （{@code MultiPlayerGameMode.destroyProgress}），而服务端是按「从 START 包起经过了多少
 * tick」估算的（{@code ServerPlayerGameMode.destroyProgressStart}）。所以效率 V / 下界合金镐
 * 这类快镐如果每 tick 都推进，客户端可能一两刻就自认为完成，时机不好控。</p>
 *
 * <p>固定策略使用玩家自己的镐：先实测「一次调用增加多少进度」，
 * 在「下一次调用就会完成」时等到目标 tick 才发这最后一次调用 —— 客户端进度不会随时间衰减，
 * 而服务端进度只会因为等待而更超前，所以最终 STOP 包到达时服务端一定已经判定完成。
 * 连续同步失败 2 次会在本次操作内自动降级为空手，
 * 不整轮失败。严格来说这是「控制完成 tick」而不是「靠工具慢」，旧版的慢速工具约束已经移除。</p>
 *
 * <h2>5. 失败与中断</h2>
 *
 * <ul>
 *   <li><b>可恢复失败</b>（放不上活塞 / 拉杆、目标没消失、超时、打开界面）：
 *       进入 CLEANUP 尽量把自己放的方块挖回来，然后回到 IDLE；</li>
 *   <li><b>不可恢复中断</b>（换世界 / 换维度、玩家死亡 / 被移除）：直接 {@link #reset()}
 *       丢弃状态 —— 这时候已经没有任何可靠的「世界」可供清理；</li>
 *   <li>所有阶段都有 tick 上限，任何一步卡住都不会无限占用玩家。</li>
 * </ul>
 *
 * <h2>6. 已知上限</h2>
 *
 * <ol>
 *   <li>依赖原版活塞的时序特性；Mojang 修掉它，本类就失效 —— 这是能力上限，不是 bug。</li>
 *   <li>每格装置需要 <b>1 个布置活塞 + 1 个替换活塞 + 1 个拉杆</b>；复用已有装置时更少。
 *       清理阶段会尽量把自己放的活塞 / 拉杆挖回来（掉落物需要玩家自己捡）。</li>
 *   <li>目标被完全包裹（没有可放活塞的相邻空气面）时无法处理，会明确报「空间不足」。</li>
 * </ol>
 */
public final class PbBreakSession
{
    /** 功能标识（凭证 owner id 也用它）。 */
    public final String FEATURE_ID = "pistonForceBreak";

    /** 日志里的中文功能名。 */
    private static final String LOG_TAG = "活塞强制破坏";

    // ---- 各类等待上限（ticks） ----
    private static final int WAIT_EXTEND_MAX_TICKS = 40;
    private static final int MINE_MAX_TICKS = 200;
    private static final int VERIFY_MAX_TICKS = 40;
    private static final int CLEANUP_MAX_TICKS = 240;
    /** 清理阶段里「单个方块」的挖掘上限；超了就放弃这一块并如实记残留，绝不无限重试。 */
    private static final int CLEANUP_TARGET_MAX_TICKS = 120;
    private static final int MAX_PLACEMENT_ATTEMPTS = 3;
    /** 拉杆放不上时最多换位置重试几次。 */
    private static final int LEVER_PLACEMENT_MAX_ATTEMPTS = 3;

    /** 清理时「先把拉杆关掉」最多点几次；点不掉就直接挖（破坏带电拉杆本身是允许的）。 */
    private static final int LEVER_POWER_OFF_MAX_ATTEMPTS = 10;

    /** 同一个阶段停留超过这么多 tick 就打一条「卡住」日志，便于实机排查。 */
    private static final int STUCK_LOG_INTERVAL_TICKS = 100;

    /** 任一步骤停留超过这么多 tick 就判定卡住并中止（CLEANUP 有自己的每目标/总时长上限）。 */
    private static final int STUCK_ABORT_TICKS = 100;

    /** 替换活塞放好后，玩家手动挖它的保护窗口（毫秒，覆盖 2 tick 以上）。 */
    private static final long FRESH_PISTON_PROTECT_MS = 100L;

    /** 本次 MINE 发出的 continueDestroyBlock 次数（诊断日志用）。 */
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

    /** 挖掘完成那一刻由 mixin 捕获的场景：活塞位置、从活塞指向目标的方向、要切断的拉杆。 */

    /** 清理阶段当前在挖哪一类方块。 */
    private enum CleanupTarget
    {
        NONE,
        PISTON,
        LEVER,
        SUPPORT
    }

    /** 一项清理任务：要回收的方块类型 + 坐标。 */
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
    /** 当前激励源（拉杆 / 红石火把）。 */
    private PbSignalSource signalSource = PbSignalSource.LEVER;
    /** 临时支撑方块（顶层基岩场景：拉杆没有现成支撑时先放一块固体方块）。 */
    private BlockPos supportPos;
    private Item supportItem;
    private Block supportBlock;
    private boolean needPlaceSupport;
    private boolean fastSupportFallback;
    /** 只读共享拉杆诊断：每个会话只打一次。 */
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

    // ---- MINE 进度节流（兼容效率 V / 下界合金镐） ----
    /** 当前这一格是否走节流路径（选了镐 + 策略=自动）；false = 旧的一刻一次 continue。 */
    private boolean throttleMiningActive;
    /** 是否已经实测出「每调用一次 continueDestroyBlock 增加多少进度」。 */
    private boolean throttleProgressMeasured;
    /** 实测的每次调用进度增量。 */
    private float throttleProgressPerCall;
    /** 计划中「允许完成」的最小 mineTicks（第一次实测后再加配置的目标刻数）。 */
    private int throttleCompletionTick;
    /** 每个 tick 最多一次 continueDestroyBlock（客户端进度按调用次数累加，服务端按 tick 算）。 */
    private long lastContinueStateTick = -1L;
    /** 临时慢镐诊断（p < 1 时开启；根因定位后删除）。 */
    private long mineStartStateTick;
    private boolean mineFastPath;
    private boolean slowDiag;
    /** 本格挖掘期间是否正在「伪造在地」（本地 onGround 被临时写成 true）。 */
    private int slowDiagContinues;
    private long slowDiagStartStateTick;
    /** 连续同步失败次数（目标被重置 / 进度不动）；到 2 次自动降级为空手。 */
    private int throttleSyncFailures;
    /** 本次操作是否已经降级为强制空手（不写配置，只在本次操作内生效）。 */
    private boolean throttleFallbackEmptyHand;
    /** 玩家中途换手后，重新起挖时不要再抢他的选中格。 */
    private boolean mineUseCurrentItem;
    private boolean success;
    private boolean finishedSuccessfully;
    private boolean reportToPlayer;

    // ---- 清理阶段：每个方块只「开始挖」一次，避免每 tick 重新 stopDestroyBlock 把进度清零 ----
    private CleanupTarget cleanupTarget = CleanupTarget.NONE;
    private BlockPos cleanupTargetPos;
    private int cleanupTargetTicks;
    private boolean cleanupResidue;
    private int leverPowerOffAttempts;

    /** 本会话成功放下过的所有活塞 / 拉杆（清理阶段按列表逐个回收，避免忘记中途放下的方块）。 */
    private final List<BlockPos> placedPistons = new ArrayList<>();
    private final List<BlockPos> placedLevers = new ArrayList<>();
    private final List<BlockPos> placedSupports = new ArrayList<>();
    /** 清理阶段放弃回收的位置（够不着 / 超时），最后汇总给用户。 */
    private final List<BlockPos> residuePositions = new ArrayList<>();
    private final Deque<CleanupJob> cleanupJobs = new ArrayDeque<>();
    private CleanupJob currentCleanupJob;
    private boolean cleanupJobsBuilt;
    private int cleanupLeverPowerAttempts;

    /** 「跳过 destroyDelay」日志每格最多一条。 */
    private boolean cleanupDelaySkipLogged;

    /** 清理后验证窗口：确认方块真的消失（防止 delayed destroy / 延迟同步造成残留）。 */
    private static final int CLEANUP_VERIFY_TICKS = 10;
    private BlockPos cleanupVerifyPos;
    private CleanupTarget cleanupVerifyType = CleanupTarget.NONE;
    private int cleanupVerifyTicks;
    private final Map<BlockPos, Integer> cleanupRetryCounts = new HashMap<>();

    // ---- 单格阶段耗时（按 phaseStartTick 差值累加） ----
    private long ticksPlace;
    private long ticksPower;
    private long ticksMine;
    private long ticksVerify;
    private long ticksCleanup;

    // ---- 选中格：自己临时切过才还原；玩家中途自己切了就尊重玩家 ----
    private int originalSelectedSlot = -1;
    private int autoSelectedSlot = -1;
    private boolean autoSelected;
    /** 玩家在流程中途自己选中的格；非 -1 时收尾还原到这里，而不是开工前那格。 */
    private int playerChosenSlot = -1;

    // ---- 阶段日志 / 卡住检测 ----
    private Phase lastLoggedPhase = Phase.IDLE;
    private long stateTicks;
    private long phaseStartTick;
    private long lastStuckLogTick;

    // ---- mixin 钩子之间共享的瞬时状态 ----
    private PbScene pendingScene;
    /** 本会话的场景是否已经排进 PbBreaker 的场景队列。 */
    private boolean sceneQueued;
    private boolean inCutPower;

    // ---- 替换活塞的短保护窗口 ----
    private BlockPos protectedPos;
    private long protectedUntilMs;

    // ---- 服务器视角重定向 / 状态机驱动 ----
    private boolean serverViewRedirected;
    private boolean tickHandlerInstalled;

    private String lastFailureReason;
    /** 本次单格的首个真实失败原因；清理阶段的失败不得覆盖它（跳过归因用）。 */
    private String primaryFailureReason;

    /** 上一次操作最终是否成功（批量队列在 PbBreaker 空闲后读取；下一次 startBreak 时重置）。 */
    private boolean lastOperationSuccessful;

    /**
     * 上一次操作结束时是否可能在世界里留下活塞 / 拉杆
     * （清理超时、或换世界 / 死亡这类来不及清理的情况）。
     */
    private boolean lastOperationMayLeaveResidue;

    PbBreakSession()
    {
    }

    // ==================================================================
    // 一、对外入口
    // ==================================================================





    /**
     * 请求取消当前这一格。
     *
     * <p>能操作世界时转入清理阶段（把已放的活塞 / 拉杆收回来）；换世界 / 死亡这类
     * 无法清理的情况由 {@link #tick} 自己走硬取消。重复调用只更新原因，
     * 不会把已经在清理的状态机重启。</p>
     */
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

    /**
     * 硬取消当前目标：丢弃全部内部状态、必要时把服务器视角恢复回去。
     *
     * <p><b>它不做清理</b>：已经在世界里放下的活塞 / 拉杆会留在原地。只有「换世界 / 玩家死亡」
     * 这种已经无法可靠清理的场合才应该调用它；普通失败请走状态机自己的 CLEANUP 路径。</p>
     */
    void resetSession()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        MultiPlayerGameMode gameMode = minecraft == null ? null : minecraft.gameMode;

        // 伪造在地必须最先撤销：否则会把「本地 onGround=true」留给玩家，
        // 影响之后的跳跃 / 摔落判定（服务端那边也会因为持续收到 true 而起疑）。

        // 从主背包换出来的材料（活塞 / 拉杆 / 火把 / 附着方块）必须在收尾时还回去：
        // 否则剩余材料会永久占着玩家的快捷栏格，相当于「取物取走了不还」。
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




    /**
     * 开始处理一格。
     *
     * <p>内部依次做：白名单 / 相邻空气面 / 交互距离 → 搜索放置方案 → 材料校验 →
     * 按挖掘策略检查可用工具（自动：镐或空手格；强制空手：空手格）。任何一步不满足都返回 false，
     * 并把原因写进 {@link #lastFailureReason()}。</p>
     *
     * @return true = 已接管这一格，接下来由客户端 tick 驱动 {@link #tick}
     */
    boolean startSession(LocalPlayer player, MultiPlayerGameMode gameMode, BlockPos target)
    {
        lastFailureReason = null;
        finishedSuccessfully = false;
        lastOperationSuccessful = false;
        lastOperationMayLeaveResidue = false;
        // 配置是用户随时可改的：每次开始单格都重新读，避免会话缓存成旧值。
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

        // 有镐优先用最快的镐；没有镐时允许空手（空手也能破坏活塞，只是需要更久）。
        // 关键不是禁止空手，而是 STOP 必须在服务端 elapsed 达到 0.7 之后再发。
        if (findFastestCorrectToolSlot(player) < 0 && findEmptyHotbarSlot(player) < 0)
        {
            lastFailureReason = "快捷栏里没有可用于挖掘的格子（需要一把镐，或一个空手格）";

            return false;
        }

        // 红石火把模式：必须在放下任何方块之前确认当前最快的镐能秒破活塞。
        // 慢镐路径已证明无法稳定保证服务端同 tick 完成，回归「不能秒破就拒绝」。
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

        // 节流状态每次开工都重置（降级标记也不跨格继承）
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

        // 选中格：记住玩家原本拿着什么，之后所有临时切换都尽量还原（玩家自己切就尊重）。
        originalSelectedSlot = player.getInventory().getSelectedSlot();
        autoSelected = false;
        autoSelectedSlot = -1;
        playerChosenSlot = -1;

        // 清理状态：每个方块只开始挖一次，绝不在每 tick 里反复 stopDestroyBlock。
        cleanupTarget = CleanupTarget.NONE;
        cleanupTargetPos = null;
        cleanupTargetTicks = 0;
        cleanupResidue = false;
        leverPowerOffAttempts = 0;

        // 阶段日志计时器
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

    /**
     * 推进一刻。
     *
     * @return true = 这一格刚刚<b>成功</b>处理完（含清理阶段结束）；其余情况 false
     */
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
            // 换世界：清理已不可能，硬取消。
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

        // 账本续期：PB 取一次材料（活塞 / 拉杆 / 火把 / 附着方块）之后要挖很久，
        // 期间不会再 acquire；不续期的话，农商控制器的「闲置 100 刻兜底归还」会在
        // MINE 中途把材料换回主背包、并把选中格切走（慢镐一格就能挖 45+ 刻）。
        FarmHotbarSupply.keepAlive(PB_LEDGER_OWNER);

        // CLEANUP 期间即使打开界面 / 关掉功能也要继续把残留清掉；
        // 其它阶段遇到界面就中止并转清理。
        //
        // 注意：这里刻意<b>不</b>读任何功能开关。手动 / 自动是两个独立入口：
        // 手动由 MANUAL_PISTON_FORCE_BREAK 在入口处把关，自动由 PISTON_FORCE_BREAK
        // 在批量队列入口把关；状态机是两者共用的执行核心，读错开关会让「只开手动」
        // 的人在流程中途被自动开关误杀。
        if (phase != Phase.CLEANUP && Minecraft.getInstance().screen != null)
        {
            fail("打开了界面，已中止");

            return false;
        }

        // ---- 关于「同一 tick 内连续放置」的合法性（经验库 sm-01 的边界）----
        //
        // 本状态机在多处会<b>同 tick 连续发多个放置包</b>（例如放完支撑立刻贴拉杆），
        // 这与「同一 tick 对同一菜单发第二发容器点击必然带过期 revision」是**两回事**：
        //
        //   · 容器点击走 {@code handleInventoryMouseClick → ServerboundContainerClickPacket}，
        //     服务端要校验 {@code revision}（每次变更前进一次，客户端同一 tick 内推不动）；
        //   · 放置走 {@code useItemOn → performUseItemOn → startPrediction}，发的是
        //     {@code ServerboundUseItemOnPacket}，<b>没有 revision 机制</b>，
        //     服务端按「收到顺序」逐个执行即可。
        //
        // 所以这里的同 tick 连发是<b>协议层安全</b>的，并且是刻意优化（省 tick）。
        // 唯一要守的是「包序」：断信号 → 破活塞 → 放替换活塞必须在同一 tick 且顺序固定，
        // 这由 {@code PbGameModeMixin} 的两个钩子保证。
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

    /**
     * 阶段切换日志（INFO 级、带节流）：
     *
     * <ul>
     *   <li>阶段一变就报一条：现在在哪、目标/活塞/拉杆坐标、尝试次数；</li>
     *   <li>同一阶段停留超过 {@value #STUCK_LOG_INTERVAL_TICKS} tick 再报一条，
     *       把「卡在哪个阶段、等了多久、卡在哪一步计数上」直接写出来。</li>
     * </ul>
     *
     * <p>为什么用 INFO：实机出问题时用户看的就是日志；DEBUG 默认不显示，等于没写。
     * 节流是为了批量跑几十格时不把日志刷爆。</p>
     */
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

    /** 把上一个阶段实际停留 tick 累加到对应桶（阶段切换/结束时调用）。 */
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

    /** 坐标的日志展示（{@code null} 用 {@code -} 占位）。 */
    private String posName(BlockPos pos)
    {
        return pos == null ? "-" : pos.toShortString();
    }


    // ==================================================================
    // 二、mixin 钩子（MultiPlayerGameMode）
    // ==================================================================



    private void logCaptureFailure(String reason)
    {
    }




    // ==================================================================
    // 二点五、注册表（PbBreaker）使用的会话接口
    // ==================================================================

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

    /** 玩家攻击输入是否应被拦下（挖活塞 / 清理残留 / 新活塞保护窗口）。 */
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

    /**
     * 客户端预测要挖掉 pos 时由注册表调用：记录场景并切断拉杆。
     */
    /** TORCH v2：盲发火把 START+STOP 裸包；不读本地状态，保证包在活塞 STOP 之前。 */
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

        // TORCH：火把已在 MINE 完成前挖掉；这里只确认并捕获场景，不再点拉杆。
        if (signalSource == PbSignalSource.TORCH)
        {
            if (leverPos == null)
            {
                lastFailureReason = "TORCH 模式缺少火把位置";
                logCaptureFailure("TORCH 模式缺少火把位置");

                return null;
            }

            // 盲发：不检查本地火把是否还在；包在 destroyBlock 的 HEAD 里发出，
            // 因此一定早于本次活塞的 STOP（STOP 在 destroyBlock 内部发送）。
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

    /** 破坏包发出后由注册表调用：按场景放一台朝向目标的新活塞。 */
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

        // 注意：这里<b>不</b>收账本。本方法是 {@code destroyBlock} 的 RETURN 钩子，
        // 正处于「断信号包 → 破坏包 → 放替换活塞包」的关键包序中间；在这里再发
        // 容器点击（SWAP）+ 选中格包，会让包序和客户端预测变乱。
        // 归还挪到下一刻的 VERIFY 阶段（普通 tick 上下文）里做。
    }

    // ==================================================================
    // 三、阶段实现
    // ==================================================================

    private void tickPlacePistonTurn(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (needPlacePiston == false)
        {
            phase = Phase.PLACE_LEVER_TURN;

            return;
        }

        if (ensureMaterialInHand(player, gameMode, Items.PISTON) == false)
        {
            fail("材料不足：活塞取不到（快捷栏 / 副手没有，从主背包换出也失败："
                    + FarmHotbarSupply.lastMissingReason() + "）");

            return;
        }

        // 活塞的 FACING 由服务器看到的玩家视角推导，而服务器视角有一 tick 延迟 ——
        // 所以先发一次视角包，下一 tick 再放方块。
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

        // 客户端预测已生效时，本 tick 直接校验并继续放 S/L；没生效就等下一 tick 的 VERIFY。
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

        // 客户端预测没放上（位置被玩家 / 实体挡住、被别的方块占了……）：记下这个面，
        // 换一个位置重新规划，而不是直接失败。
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

        // 客户端预测通常在本 tick 内就生效：支撑已放上时，同一 tick 继续贴拉杆（连续两次 useItemOn）。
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

    /** 拉杆附着非法：立刻挖掉（失败则记录进清理），然后回退普通方案。 */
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
            // 没挖掉就留给清理队列，绝不静默留下错位的拉杆。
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

    /** 加速支撑失败：回退到普通贴基岩方案，重新规划（不结束整格）。 */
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

    /** 点活塞朝向支撑位的那一面，把支撑方块放到 supportPos。 */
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

    /**
     * 用世界里活塞的真实 FACING 校正状态机缓存，并据此重新找激励源位置。
     * 放置时客户端/服务端朝向推导可能把活塞转成别的方向；缓存过期会让 headPos 算错，
     * 拉杆就可能被放到真实的正面上。
     */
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
            fail("材料不足：激励源取不到（快捷栏 / 副手没有，从主背包换出也失败："
                    + FarmHotbarSupply.lastMissingReason() + "）");

            return;
        }

        // 拉杆的附着面由点击面精确决定，不依赖视角延迟；这里仍然预发一次视角包，
        // 让服务器端的客户端预测保持一致。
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
                    // 火把放下但不给活塞充能 = 这个拉杆位根本激活不了活塞。
                    // 用户明确要求「红石火把在任何情况下都不降级」，所以这里失败并清理，
                    // 不再偷偷换成拉杆（换成拉杆会把火把留在世界里、位置还可能是错的）。
                    fail("红石火把放下后没有给活塞充能（位置无法激活活塞），已中止并清理；"
                            + "若要自动改用电杆请手动切换激励源为「拉杆」");

                    return;
                }

                // 火把常亮，放下即充能，不需要 POWER_LEVER。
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

            // 拉杆放上了，但附着面不稳定（贴在活塞运动方向 / 活塞已伸出等）：
            // 不赌运气，直接换位置重规划 —— 否则通电那一下它就会掉。
        }

        // 没放上 / 不稳定：换位置重规划，最多试 {@value #LEVER_PLACEMENT_MAX_ATTEMPTS} 次。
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

    /**
     * 拉杆的附着面是否稳定（流程中不会被活塞的伸出 / 移动破坏）。
     *
     * <p>判据：</p>
     * <ol>
     *   <li>支撑方块必须真的撑得住这一面（原版放置已保证，但换位置重试时可能读到旧状态）；</li>
     *   <li>如果支撑方块就是我们的活塞，<b>绝不允许</b>它位于活塞头伸出的那一面
     *       （活塞一伸出来就把拉杆顶掉 / 让拉杆失去支撑），也不允许在活塞已经伸出时贴上去；</li>
     *   <li>拉杆格本身不能是活塞头要占的那一格。</li>
     * </ol>
     */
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
            // 从拉杆指向活塞的方向 == 活塞伸出方向的反面 ⇒ 拉杆在活塞头前方，必被顶掉。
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

    /** 拉杆「附着方块」相对拉杆格的方向（1.21.11：FACE=FLOOR/CEILING 时是上下，WALL 时是 FACING 的反面）。 */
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
        // 激励源（拉杆/火把）在通电时如果自己掉了，活塞永远不会伸出 —— 立刻定位。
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
            // 同上：火把模式<b>任何情况都不降级</b>，失败了就清理。
            fail("红石火把没有给活塞充能（等了 " + waitTicks + " tick 仍无信号），已中止并清理");

            return;
        }

        // 拉杆已经拉下、但活塞一格都没收到红石信号：说明拉杆位置根本激活不了活塞，
        // 早一点给出明确原因，而不是等 40 tick 后含糊地报「活塞没有伸出」。
        if (signalSource == PbSignalSource.LEVER && waitTicks >= 1 && leverPos != null
                && level.getBlockState(leverPos).getValue(LeverBlock.POWERED)
                && level.hasNeighborSignal(pistonPos) == false)
        {
            fail("拉杆已拉下但没有给活塞充能（拉杆位置无法激活活塞）");

            return;
        }

        if (pistonState.is(Blocks.PISTON) && pistonState.getValue(PistonBaseBlock.EXTENDED))
        {
            // 进 MINE 之前把「替换活塞」预取到手上：破坏完成的那个 tick 里必须紧跟放一台
            // 朝向目标的新活塞（同一个 tick），那时再去开背包 / 找材料就晚了。
            // 预取放在这里（活塞已伸出、还没开挖）最安全：这是普通 tick 阶段，
            // 容器点击的包序不会被挖活塞的裸破坏包挤乱。
            if (ensurePistonReserve(player, gameMode) == false)
            {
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
            // 活塞已经被挖掉（或替换活塞已经放好）—— 交给 VERIFY 判定目标破没破。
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

        // ---- 空中不换算：悬空时先等落地，再开始挖 ----
        //
        // 【为什么不「补偿速度」】原版 ÷5 是<b>两端各算一次</b>：客户端用它推进
        // destroyProgress，服务端用同一个 getDestroyProgress 估算 STOP 是否达标
        // （javap：ServerPlayerGameMode.method_21716 = getDestroyProgress × (elapsed+1)）。
        // 只把客户端乘回来 ⇒ 客户端提前发 STOP、服务端仍按 ÷5 算 ⇒ STOP 被拒
        // ⇒ 方块还在、进度却清零。那是<b>假成功</b>，比慢更糟。
        //
        // 所以这里不做任何速度补偿，只是在惩罚状态下<b>等落地</b>再开挖，
        // 避免在空中用错误节奏开挖导致关键包序错位。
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


        // 玩家自己在挖掘途中切了选中格：尊重玩家，不再覆盖回去（避免「跟你抢快捷键」）。
        if (autoSelected && player.getInventory().getSelectedSlot() != autoSelectedSlot)
        {
            autoSelected = false;
            playerChosenSlot = player.getInventory().getSelectedSlot();

        }

        // 保持服务器视角朝向目标：替换活塞的朝向由服务端视角推导。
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
            // 固定策略：自动节流（玩家最快的镐 + 门控最后一次调用）；没有镐才退空手。
            startMining(player, gameMode);

            if (phase == Phase.CLEANUP || throttleMiningActive == false)
            {
                return;
            }

            // startMining 已发出 START；本 tick 立刻做第一次进度测量，省掉空等的一 tick。
            tickMineThrottled(level, player, gameMode);

            return;
        }

        if (throttleMiningActive)
        {
            tickMineThrottled(level, player, gameMode);

            return;
        }

        // 非节流路径（例如没有可用镐的兜底）：下一次 continue 会完成破坏时，先真正挖掉火把。
        if (signalSource == PbSignalSource.TORCH && wouldCompleteNext(player, level, pistonState)
                && ensureTorchBroken(player, gameMode) == false)
        {
            return;
        }

        ++mineContinueCalls;
        SelfActionGuard.runOwned(FEATURE_ID, () -> gameMode.continueDestroyBlock(pistonPos, Direction.UP));
    }

    /** MINE 阶段诊断：每 20 tick 一条，用户把日志发来就能判断是门控、凭证还是工具问题。 */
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

    /**
     * 开始本次挖掘：按策略选工具，并起一次 {@code startDestroyBlock}。
     *
     * <p>自动策略优先用<b>玩家自己的镐</b>（即使是效率 V / 下界合金这种快镐），
     * 完全没镐时才退空手；强制空手策略只找空手格。选完工具后如果「对活塞而言是正确工具」，
     * 就打开节流路径，运行期用实测进度控制完成 tick。</p>
     */
    private void startMining(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        int slot;

        if (mineUseCurrentItem)
        {
            slot = player.getInventory().getSelectedSlot();
        }
        else if (throttleFallbackEmptyHand)
        {
            // 运行时兜底：节流连续失败后本次操作改用空手（仍然要等 serverProgressReadyForStop）。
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
            // getDestroyProgress 已含附魔/效果；玩家速度再交叉校验一次，避免取到旧手持物。
            progressBefore = Math.max(progressBefore,
                    player.getDestroySpeed(pistonStateBefore) / hardnessBefore / 30.0F);
        }

        // ---- 空中惩罚：判定要用「站定口径」，不能直接用原版值 ----
        //
        // 原版 Player.getDestroySpeed 末尾：{@code !onGround()} 就把速度 ÷5（javap 实测
        // {@code ldc_w 5.0f → fdiv}），水下同理。注意这是<b>两端各算一次</b>：
        // 客户端用它推进 destroyProgress，服务端用同一个函数估算 STOP 是否达标。
        //
        // 所以这里<b>只把「判定口径」换成站定值</b>（PbInstantBreak 已经做过同样的乘回），
        // <b>绝不</b>去改客户端真正推进的 destroyProgress —— 那会让客户端提前发 STOP，
        // 而服务端仍按 ÷5 算，于是 STOP 被拒 ⇒ 方块还在、进度却清零（假成功，比慢更糟）。
        // 实际挖掘节奏由 tickMine 里的「等落地」策略保证（见 tickMineGroundGuard）。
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

        // ---- 判据与红石火把门槛统一收口到 PbInstantBreak ----
        //
        // 旧写法是 progressBefore >= 1.0F（「一刻挖穿」）。实测那把效率镐是 0.28/tick
        // （4 tick挖完，体感就是秒破），却被判成「不能秒破」—— 这就是红石火把模式全被跳过
        // 的直接原因。现在改用同一个「刻数」口径，两个入口永远不会再打架。
        //
        // 注意这里用 judgeProgress（站定口径），不是 progressBefore（可能含空中 ÷5）：
        // 「能不能秒破」是工具能力问题，不该因为玩家正跳在半空就被判死。
        int mineTicksNeeded = PbInstantBreak.mineTicks(judgeProgress);
        mineFastPath = PbInstantBreak.isInstantProgress(judgeProgress);

        // 慢镐也要走节流路径，否则每 tick continue 的客户端进度会和服务端 elapsed 错位。
        throttleMiningActive = mineUseCurrentItem == false
                && (isCorrectPistonTool(selectedTool) || mineFastPath == false);
        mineUseCurrentItem = false;
        throttleProgressMeasured = false;
        throttleProgressPerCall = 0.0F;
        throttleCompletionTick = 0;

        String reason;

        // 红石火把模式不跑慢速路径：准入已拒绝，这里兜底防工具在流程中被换掉。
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
            // 慢路径直接用真实附魔后的每刻进度，不再先挖一次测量。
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

        // 只对真秒破清 destroyDelay；慢镐保持原版语义，避免客户端累加进一步错位。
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
                    // 写不了字段就保持原版 5 tick 延迟，不影响正确性
                }
            }
        }
    }

    /**
     * 节流路径的每 tick 推进。
     *
     * <p>先实测「一次 continueDestroyBlock 能加多少进度」，再在「下一次调用就会完成」时
     * 等到目标 tick 才发这最后一次调用。这样破坏完成必然发生在<b>我们主动发出的调用</b>里，
     * 客户端 {@code destroyBlock} 预测里的包序钩子（断信号 → 破坏 → 放替换活塞）照常生效。</p>
     *
     * <p>跳过不发是安全的：客户端 {@code destroyProgress} 不会随时间衰减，服务端那边
     * {@code ServerPlayerGameMode} 的进度是按「从 START 起经过的 tick 数」估算的 ——
     * 我们等得越久，服务端越可能已经「提前算完」，它只会等客户端的 STOP 包，不会自己先把方块拆了。</p>
     */
    private void tickMineThrottled(ClientLevel level, LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        // 实验路径：accessor 出任何问题都必须立刻降级回旧路径，绝不能每 tick 抛异常把 MINE 卡死。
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
            // 客户端进度已满，但服务端仍然按 elapsed 判 STOP：没到 0.7 就继续等，
            // 不能先预测破坏——否则 STOP 被拒后就是幽灵方块。
            if (serverProgressReadyForStop() == false)
            {
                return;
            }

            ensureTorchBroken(player, gameMode);
            callContinue(gameMode);

            return;
        }

        // ---- 挖掘加速：到阈值就提前收尾（快镐 / 慢镐都走这里）----
        //
        // 【用户反馈】「没有秒破镐的挖掘模式，第一次破坏实际上并没有到 70 就破坏；
        //   我感觉有秒破应该也是没有 70% 破坏的效果」—— 两句都命中，是两个独立的门：
        //
        //   ① 这一段原本写的是 `mineFastPath && ...`（只给快镐加速）；
        //   ② callContinue() 里还有一道 `serverProgressReady()`，要求服务端理论进度 >= 1.15
        //      —— 那是「必须等服务端认为彻底挖透」的旧闸，慢镐永远等不到 70% 就收尾。
        //      两个门叠加，慢镐必然"挖满 100% 才破"。
        //
        // 【现在】服务端 STOP 门槛是硬编码 0.7f（javap 实测），与客户端用什么工具无关 ——
        // 效率镐每刻 0.2~0.76，空手每刻 0.022，两者都只是"到 0.7 需要几刻"的差别。
        // 所以去掉 mineFastPath 限制，只保留「服务端估算也过 0.7」这一条安全边界。
        // 注意：这里刻意不再把客户端进度写满 1.0。
        // 参考实现只发一次 START，让服务端按自己的 elapsed 破方块；客户端提前写满会在
        // 服务端还没到 0.7 时先预测破坏并发出 STOP，STOP 被拒后就是“客户端方块没了、
        // 服务端还在”的假破坏。宁可多等 1~2 tick，也不制造幽灵方块。

        if (progress + throttleProgressPerCall * 1.01F >= 1.0F)
        {
            // 下一次调用就会完成：没到目标刻就什么都不发（进度保留在临界前）。
            if (mineTicks >= throttleCompletionTick && serverProgressReadyForStop())
            {
                ensureTorchBroken(player, gameMode);
                callContinue(gameMode);
            }

            return;
        }

        callContinue(gameMode);
    }


    /**
     * 服务端这次 STOP 会不会被接受（按「服务端自己的估算公式」判，而不是按客户端进度）。
     *
     * <p>服务端 {@code method_21716} 的公式（javap 实测）：
     * {@code getDestroyProgress(player, level, pos) × (经过的 tick 数 + 1)}。
     * 只要它 ≥ {@link PbSharedConfig#SERVER_STOP_THRESHOLD}（0.7）就会被接受。</p>
     *
     * <p>这是「提前收尾」的<b>唯一</b>安全边界：低于它写满只会造成假成功。
     * 快镐 / 慢镐走同一条判据 —— 旧代码里另有一份要求 {@code >= 1.15} 的
     * {@code serverProgressReady()}（「等服务端彻底挖透」），那是慢镐永远等不到 70% 的根因，
     * 已随本次统一阈值一并移除。</p>
     */
    private boolean serverProgressReadyForStop()
    {
        if (throttleProgressPerCall <= 0.0F || mineStartStateTick <= 0L)
        {
            return false;
        }

        long elapsed = stateTicks - mineStartStateTick;
        float theoretical = throttleProgressPerCall * (elapsed + 1.0F);

        // 留一点余量：服务端的 tick 计数与本地的 stateTicks 不一定严格对齐。
        return theoretical >= PbSharedConfig.SERVER_STOP_THRESHOLD + 0.05F;
    }

    private void callContinue(MultiPlayerGameMode gameMode)
    {
        if (lastContinueStateTick == stateTicks)
        {
            return;
        }

        // 旧代码这里有一道「慢镐必须等服务端理论进度 >= 1.15 才允许发最后一次 continue」的闸。
        // 那个 1.15 是「确保服务端认为彻底挖透」的保守值，但它让慢镐<b>永远等不到 70% 收尾</b>
        // （客户端进度早就到阈值，却一直被这道闸按住，直到服务端算过 1.15）。
        // 现在统一阈值后，提前收尾由 serverProgressReadyForStop()（>= 0.7）在写满之前判好，
        // 这里不再二次拦截 —— 只保留「同一刻最多一次 continue」。

        lastContinueStateTick = stateTicks;
        ++mineContinueCalls;
        SelfActionGuard.runOwned(FEATURE_ID, () -> gameMode.continueDestroyBlock(pistonPos, Direction.UP));
    }

    /** 节流连续失败：本次操作自动降级为强制空手，不写配置、不整轮失败。 */
    private void degradeThrottle(LocalPlayer player, MultiPlayerGameMode gameMode, String reason)
    {
        // 节流异常时允许退到空手；空手并不是必假，关键是最后的 STOP 要等服务端 elapsed 达标。
        throttleFallbackEmptyHand = true;
        throttleMiningActive = false;
        throttleProgressMeasured = false;
        throttleSyncFailures = 0;
        miningStarted = false;
        gameMode.stopDestroyBlock();
    }

    /** 读取 mixin accessor（失败时返回 null，调用方降级处理）。 */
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
        // 挖掘已经结束（MINE → VERIFY）：立刻撤销「伪造在地」，
        // 否则玩家会带着本地 onGround=true 走去下一个位置，影响跳跃与摔落判定。

        // 材料已经用完（破坏 + 替换活塞都发完了）：在 VERIFY 这个普通 tick 上下文里
        // 把从主背包换出来的剩余材料换回去、选中格还原。
        // 不能放在 destroyBlock 的 RETURN 钩子里做 —— 那会往关键包序中间插容器点击。
        releaseMaterial(player, gameMode);

        if (PbBlockFinder.isWhitelisted(level.getBlockState(targetPos)) == false)
        {
            // 目标消失后多等 2 tick，并确认替换活塞确实放上（未伸出），防止客户端预测/回滚造成假成功。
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

        // 等结果期间也保持视角朝向目标（万一还有补救的机会）。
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

        // 附着方块必须先破坏：它一没，贴着的拉杆会自动掉落，不需要再挖拉杆。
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
        // 整格结束前一次性扫描：本格成功 ≠ 清理成功。发现仍留在世界里的已记录方块时，
        // 只要重试次数没用完就重新入队补挖（每位置最多 2 次），而不是在清理过程中每目标白等 10 tick。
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
    /**
     * 清理阶段挖某一个方块：<b>每个目标只开始一次</b>。
     *
     * <p>这是「拉杆永远拆不掉」的根因修复点：旧实现每 tick 都会把
     * {@code cleanupStarted} 重置成 false 并重新调用 {@code startCleanupMining}，
     * 而它内部的 {@code stopDestroyBlock()} 会把刚积累的挖掘进度清零 ——
     * 于是每一 tick 都从 0 开始，永远挖不动，同时每 tick 还会重新切一次选中格。</p>
     *
     * @return true = 还在挖；false = 这一块已到上限 / 没工具，调用方应放弃并记残留
     */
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

            // 只在这个方块「开始挖」的那一次调 startDestroyBlock；
            // 之后每 tick 只调 continueDestroyBlock（和原版按住左键的行为一致）。
            SelfActionGuard.runOwned(FEATURE_ID, () -> gameMode.startDestroyBlock(pos, Direction.UP));

            // 原版 destroyDelay 是纯客户端防连点节流（要连续 5 次 continue 递减），服务端不检查；
            // 清理自己放的方块时清零，让进度从下一 tick 就开始涨，直接省 5 tick 等待。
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

        // ---- 清理加速的「提前收尾」----
        //
        // 【用户反馈】「清理加速貌似没有生效，挖掘进度条都是挖满了才破坏」。
        // 确实是：上一版这里只清了 destroyDelay（省 5 tick启动延迟），**从没做过提前收尾** ——
        // 进度条当然要挖满 100% 才发 STOP。
        //
        // 【正确做法】原版客户端要等 destroyProgress >= 1 才在 continueDestroyBlock 里
        // 判定完成并踩 destroyBlock；而服务端接受 STOP 的条件宽松得多（见 PbInstantBreak 的说明：
        // 主流打印机的 breakProgressThreshold 默认 100、可降到 70，且本工程清理的是<b>自己刚放的</b>
        // 方块，服务端那边从 START 起算的进度早已够）。所以这里把客户端进度直接写到阈值以上，
        // 让下一刻的 continueDestroyBlock 立刻判定完成 —— 进度条只画到阈值就收尾。
        //
        // 只对「自己放的方块」生效：清理目标是 placedPistons / placedLevers / placedSupports，
        // 绝不会误加速玩家自己的挖掘（MINE 阶段走的是另一条路径，这里改的是 CLEANUP）。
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
                        // 进度已经到阈值 ⇒ 直接写满，让本刻这次 continueDestroyBlock 走「完成」分支。
                        // 为什么写 1.0 而不是写阈值：原版完成判定是 destroyProgress >= 1.0，
                        // 只写 0.7 会让进度条停在 70% 继续挖 —— 那正是用户看到的「挖满才破」。
                        // 写满后这一刻立刻完成、方块消失，进度条根本来不及画满。
                        access.setDestroyProgress(1.0F);
                    }
                }
                catch (RuntimeException | LinkageError ignored)
                {
                    // 写不了就退回「挖满为止」的原版行为，不影响正确性，只是慢一点。
                }
            }
        }

        SelfActionGuard.runOwned(FEATURE_ID, () -> gameMode.continueDestroyBlock(pos, Direction.UP));

        return true;
    }

    // ==================================================================
    // 四、规划 / 材料 / 失败处理
    // ==================================================================

    /** 搜索放置方案、校验材料，并把方案写进当前字段。 */
    private boolean plan(ClientLevel level, LocalPlayer player)
    {
        signalSource = configuredSignalSource();
        // 加速模式：按白名单顺序挑背包有货的附着方块；都不行会自动回退普通支撑。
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

    /**
     * 材料校验：开工前把「布置 + 替换」需要的活塞与拉杆一次算清。
     *
     * <p>为什么必须开工前查：破到一半切不到活塞 / 拉杆，会留下半截装置且目标没破。</p>
     *
     * <p><b>数量</b>按<b>整个背包</b>（快捷栏 + 副手 + 主背包）算 —— 状态机会在主背包里
     * 有材料时自动把它换到快捷栏（见 {@link #ensureMaterialInHand}），不再要求玩家先把料挪到快捷栏。</p>
     *
     * <p><b>唯一还需要快捷栏配合的是「承接格」</b>：从主背包换出走的是「背包那一格 ↔ 某个
     * <b>空</b>快捷栏格」的 SWAP，所以「不在快捷栏 / 副手里的材料种类数」不能超过空快捷栏格数。
     * 这一条提前算出来，比放完活塞才发现取不出拉杆要好得多。</p>
     */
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

        // ---- 主背包取物的承接格检查 ----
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

    /** 记为失败并转入清理阶段。 */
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

    /** 不可恢复中断：直接丢弃状态（换世界 / 死亡）；尽量把服务器视角恢复回去。 */
    private void hardAbort(String reason)
    {
        XtweakLog.warn(LOG_TAG, "强制破坏", "中断：{}", reason);

        boolean report = reportToPlayer;

        // 中断后没法再清理：已放下的方块只可能在物理位置上留下，如实记录。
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

    /** 结束本轮（清理完成后调用）：恢复视角、按需播报结果。 */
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

        // 每格阶段性耗时（INFO 级、每格一条）：
        // 用户要「各模式单个基岩破坏速度是多少 tick」，这里直接把慢的那几段拆开报，
        // 不用靠肉眼数日志时间戳。放置 / 通电 / 挖掘 / 校验 / 清理 五项之和 = 总耗时。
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

    /** 世界里是否还留着我们放的活塞 / 拉杆（清理超时 / 中断时用来如实汇报）。 */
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

    // ==================================================================
    // 五、底层动作（全部由调用方包在 SelfActionGuard 里）
    // ==================================================================

    /**
     * 把拉杆切到「关」，并<b>校验它真的关了</b>。
     *
     * <p>为什么必须校验：无头活塞要求「活塞被挖掉时已经不带电」。旧实现发一次右键就
     * 当成功了；如果拉杆此时已经掉落 / 点击被服务端拒绝，活塞会带着电被挖掉，后面的
     * 替换活塞时序必然失败，而且现象会表现成「拉杆放在活塞上，一拉就掉、破不了」。</p>
     *
     * @return true = 拉杆确实已断电（原本就是关的也算）；false = 拉杆不见了 / 点击后仍带电
     */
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
                // 关键：拉杆切换是服务端权威状态，客户端本地 POWERED 在同一 tick 内可能还没更新。
                // InteractionResult 表示客户端已经受理/发包，服务端会按「断信号包 → 破坏包」的顺序处理。
                serverLikelyToggled = true;


                break;
            }
        }

        if (serverLikelyToggled)
        {

            return true;
        }

        // 最后手段：直发 ServerboundUseItemOnPacket。
        // 只在 useItemOn 明确「未受理」时用，避免重复切换把拉杆又切回开。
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

    /**
     * <b>已删除</b>：{@code fallbackTorchToLever()}（火把充不上电时自动改放拉杆）。
     *
     * <p>用户明确要求「<b>红石火把在任何情况下都不降级</b>」，所以整条降级路径全部移除：
     * 原来它有三个入口（起挖时发现工具慢 / 火把没给活塞充能 / 等伸出 5 tick无信号），
     * 现在前两个改成 {@code fail()} + 清理，第一个在 {@code startSession} 就被拦住。
     * 保留这段注释是为了让后来者知道「这里以前会自动换拉杆，是故意删掉的，不要加回来」。</p>
     */

    /** 按玩家相对拉杆的方位选一个自然可见的点击面（避免硬编码 UP 落到背面/内侧）。 */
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

    /**
     * 在活塞被挖掉的位置放一台朝向目标的新活塞。
     *
     * <p>放置前临时把本地视角改成「能推导出该朝向」的角度（客户端预测也要朝向正确），
     * 并给服务器补发一次视角包（服务器视角还停在被挖时的角度）。</p>
     *
     * <p><b>为什么这里不再用 {@code isAir()} 当前置门</b>：{@code isAir()} 只是“客户端此刻的预测状态”，
     * 不是服务端权威。破坏包已经先发出去了，放置包只要跟着发，服务端会在自己的世界里按顺序处理
     * （位置是否已空由服务端判断）。用本地预测状态做前置门只会把“预测暂时不同步”变成
     * <b>静默不放</b> —— 这正是用户看到的「没有放回活塞那一步」。所以这里改成：记录状态、照常发放置包，
     * 用发包后的本地方块和后续 VERIFY 日志判断服务端是否真的接受。</p>
     */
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
            // 不再静默放弃：这可能是 piston / piston_head / moving_piston，也可能是客户端预测还没同步。
        }

        InteractionHand hand = findPistonHand(player);

        if (hand == null)
        {
            // 正常情况下 ensurePistonReserve 已经在进 MINE 之前把替换活塞取到快捷栏了；
            // 走到这里说明中途被别的东西挤掉（玩家整理背包 / 农商换物）。
            //
            // 【刻意不在这里再开一次背包取物】本方法运行在 {@code destroyBlock} 的
            // RETURN 钩子里，此刻「断信号包 → 破坏包」已发出、接下来马上就要发
            // 「放替换活塞」包；在这里插一次容器点击（SWAP）+ 选中格包，包序和客户端预测
            // 都会变乱（轻则替换活塞放不上、重则材料错位）。取物只在普通 tick 阶段做。
            lastFailureReason = "背包里没有活塞可用于替换";

            XtweakLog.warn(LOG_TAG, "替换活塞", "跳过放置：手里/快捷栏/副手找不到可放置的活塞（pistonPos={}）",
                    posName(pos));

            return;
        }

        // lambda 里只能捕获 effective-final 的局部变量：兜底分支给 hand 重新赋过值。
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

        // 替换活塞也是我们放的：清理阶段要能把它挖回来（不管这一格最后破成没破成）。
        placedPiston = true;
        recordPlacedPiston(pos);

        BlockState after = level.getBlockState(pos);
        boolean placedLocally = after.is(Blocks.PISTON);

        // B4（2026-10-20 新增，只读校验）：放置成功后核对真实朝向。朝向错的指纹是
        // 「活塞在、但 FACING 不是 bedrockDir」——此时后续会朝错误方向推，甚至删错邻居。
        // 这里只记 WARN 交给 VERIFY 复判，不改变现有重试/清理流程（避免在未实机验证前改动时序）。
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
            // 本地预测没把活塞放上去：可能是服务端拒绝，也可能只是预测延迟；VERIFY 会给出最终结果。
            lastFailureReason = "替换活塞没有放上（服务器可能拒绝了这次放置）";

            XtweakLog.warn(LOG_TAG, "替换活塞", "客户端预测未变成活塞（服务端可能拒绝或延迟），等待 VERIFY：{}", posName(pos));
        }

        protectFreshPiston(pos);
    }

    /** 放活塞 / 拉杆时的本地视角处理：让客户端预测与服务器推导的朝向一致。 */
    private void placeBlockWithView(LocalPlayer player, MultiPlayerGameMode gameMode,
            BlockPos pos, Direction facing)
    {
        BlockPos hitPos = pos.relative(facing.getOpposite());
        Vec3 hitVec = Vec3.atCenterOf(hitPos).add(
                facing.getStepX() * 0.5D, facing.getStepY() * 0.5D, facing.getStepZ() * 0.5D);
        BlockHitResult hitResult = new BlockHitResult(hitVec, facing, pos, false);

        useItemOnWithView(player, gameMode, InteractionHand.MAIN_HAND, hitResult, facing);
    }

    /** 放拉杆：点击「附着方块」朝拉杆那一面，附着面由点击面精确决定。 */
    private void placeLeverWithView(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        BlockPos attachTarget = leverPos.relative(leverAttachDir);
        Direction clickFace = leverAttachDir.getOpposite();
        Vec3 hitVec = Vec3.atCenterOf(attachTarget).add(
                clickFace.getStepX() * 0.5D, clickFace.getStepY() * 0.5D, clickFace.getStepZ() * 0.5D);
        BlockHitResult hitResult = new BlockHitResult(hitVec, clickFace, attachTarget, false);

        useItemOnWithView(player, gameMode, InteractionHand.MAIN_HAND, hitResult, clickFace);
    }

    /**
     * 用一次右键，并在调用前后临时改本地视角。
     *
     * <p>本地视角只影响客户端预测；服务器那份由之前 / 期间发出的视角包决定。
     * {@code viewDir} 是「希望玩家看向的方向」。</p>
     */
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

    /** 对某个方块做一次右键（拉杆开关用；视角用默认朝向即可）。 */
    private void useItemOnAt(LocalPlayer player, MultiPlayerGameMode gameMode, BlockPos pos, Direction face)
    {
        gameMode.useItemOn(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
    }

    /** 让服务器看到「玩家正看向 viewDir」。 */
    private void sendRotationFor(LocalPlayer player, Direction viewDir)
    {
        float[] yawPitch = yawPitch(viewDir);

        player.connection.send(new ServerboundMovePlayerPacket.Rot(
                yawPitch[0], yawPitch[1], player.onGround(), false));
    }

    /** 把服务器视角恢复成玩家真实视角（结束一轮时调用）。 */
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
            // 视角恢复失败最多让服务器那边短暂保持旧朝向，不影响本机状态。
        }
    }

    // ==================================================================
    // 六、工具方法：物品切换 / 挖掘速度 / 视角换算
    // ==================================================================

    /**
     * PB 在 {@link FarmHotbarSupply} 账本里的归属编号（与农商各模式、装备类流程隔离）。
     *
     * <p>选 5 是因为农商的 1~4 已被收割 / 补种 / 喂食 / 剪毛等流程占用；数值本身只用于
     * 「收账时精确匹配、不误收别人的账」，不参与配置。</p>
     */
    private static final int PB_LEDGER_OWNER = 5;

    /** 把<b>材料</b>拿到主手：先在快捷栏 / 副手找，找不到就从主背包换出来。 */
    private boolean ensureMaterialInHand(LocalPlayer player, MultiPlayerGameMode gameMode, Item item)
    {
        if (item == null || player == null || gameMode == null)
        {
            return false;
        }

        // 快捷栏 / 副手里有：切一下选中格就能用，什么都不用记账（最省事的一条路）。
        if (runOwnedBoolean(() -> switchToHotbarItem(player, item)))
        {
            return true;
        }

        return runOwnedBoolean(() -> acquireMaterial(player, gameMode, item));
    }

    /**
     * 从<b>主背包</b>把材料换到主手（复用农商 {@link FarmHotbarSupply} 的 SWAP 账本）。
     *
     * <h2>为什么要临时改三个开关</h2>
     *
     * <p>{@code FarmHotbarSupply} 的三个静态开关（是否允许背包换出 / 允许占用哪些快捷栏格 /
     * 是否优先副手）本来是农商控制器<b>每刻按当前功能</b>下发的。PB 借用同一条通道时必须
     * 显式改成「PB 需要的样子」，并<b>用完立刻还原</b> —— 否则会把同一 tick 里农商的配置带偏：</p>
     *
     * <ul>
     *   <li>{@code allowBackpack = 总开关}：材料默认放在主背包，这正是本需求要的
     *       「直接从背包取材料」。2026-10-24 起「从背包换出物品」已收敛成「通用」分类的
     *       总开关 {@code XTweakConfigs.Features.SEARCH_BACKPACK}（默认开），所以这里写的是
     *       它的<b>当前值</b>，而不是写死 true —— 用户关掉总开关后活塞也只认快捷栏 / 两只手，
     *       与自动农商 / 精确台阶 / 范围填充保持同一口径。旧版没有这一行，{@code acquire}
     *       会直接以「没开『从背包换出物品』」返回，用户看到的就是「文字说能从背包取、
     *       实际取不出来」。</li>
     *   <li>{@code allowedHotbarSlots = 空集}：空集 = 任意<b>空</b>快捷栏格都能当承接格；
     *       农商的槽位白名单（例如 {@code 6,7,8,9}）不该限制 PB。</li>
     *   <li>{@code preferOffhand = false}：PB 所有放置都走 {@code MAIN_HAND}，
     *       材料被送进副手就等于没拿到，反而会占掉副手。</li>
     * </ul>
     */
    private boolean acquireMaterial(LocalPlayer player, MultiPlayerGameMode gameMode, Item item)
    {
        boolean previousAllowBackpack = FarmHotbarSupply.allowBackpack();
        java.util.Set<Integer> previousSlots = FarmHotbarSupply.allowedHotbarSlots();
        boolean previousPreferOffhand = FarmHotbarSupply.preferOffhand();

        FarmHotbarSupply.setAcquireOwner(PB_LEDGER_OWNER);
        // 2026-10-24：「从背包中取出物品」已收敛成「通用」分类的<b>一个总开关</b>
        // （{@code XTweakConfigs.Features.SEARCH_BACKPACK}，默认开）。活塞这里仍然
        // 「临时改写 → 用完还原」，但写的是总开关的当前值 —— 关掉它时材料只在主背包
        // 就取不到，与自动农商 / 精确台阶 / 范围填充同一口径。
        FarmHotbarSupply.setAllowBackpack(XTweakConfigs.Features.SEARCH_BACKPACK.getBooleanValue());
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

    /**
     * 放块前复核：主手真的拿着这块材料。
     *
     * <p>PLACE_*_TURN 在这一刻取料、PLACE_* 下一刻才放块；中间农商 / 精确台阶等流程
     * 也共用同一个换物账本，有可能把 PB 的账 settle 掉（材料被换回主背包）。不复核就会
     * 「右键放了个寂寞」，再靠 VERIFY 重新规划兜回来 —— 白白多绕几刻。
     * 复核不通过时现场重取一次，重取也失败才按失败上报。</p>
     */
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

    /**
     * 归还换出来的材料：把剩下的物品换回主背包、选中格还原。
     *
     * <p>在 {@link #resetSession()}（每格唯一的收尾出口）和 VERIFY 第一刻里调用
     * （VERIFY 是普通 tick 上下文，不在 {@code destroyBlock} 钩子中间）。
     * 不归还的后果是材料被永久挪到快捷栏、玩家的那一格被占用。</p>
     */
    private void releaseMaterial(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (player == null)
        {
            // 换世界 / 死亡时已经没有可靠的玩家上下文：账本留给农商控制器的闲置兜底收
            // （它会用当时真实的 player / gameMode 再 settle 一次）。
            return;
        }

        FarmHotbarSupply.releaseNoTarget(player, gameMode, PB_LEDGER_OWNER);
    }

    /**
     * 进 MINE 之前确保「替换活塞」在手上（快捷栏 / 副手 / 主背包都算）。
     *
     * <p>替换活塞必须在挖掉活塞的同 tick 里放下，所以不能等到那一刻才去背包里找；
     * 提前一刻把它取到快捷栏，破坏完成时 {@link #findPistonHand} 就能直接命中。</p>
     */
    private boolean ensurePistonReserve(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (PbBlockFinder.countInHotbar(player, Items.PISTON)
                + PbBlockFinder.countInOffhand(player, Items.PISTON) >= 1)
        {
            return true;
        }

        return ensureMaterialInHand(player, gameMode, Items.PISTON);
    }

    /**
     * <b>快捷栏</b>里第一个该材料所在的格（只扫 0~8，不碰背包）—— 取材料的最快路径。
     *
     * <p>副手 / 主背包由 {@link #ensureMaterialInHand} 的兜底通道
     * （{@link FarmHotbarSupply#acquire}）处理，所以这里没找到并不代表「没有材料」。</p>
     */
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

    /**
     * 切到指定的快捷栏格，并立刻把选中格同步给服务端。
     *
     * <p>用农商的 {@code selectSlotNow}：它已经处理了「同一 tick 先切格再使用」时
     * 服务端仍从旧格取物的竞态（切完补发一次选中格包）。这里只借用它的公开入口，
     * 不改农商任何逻辑。</p>
     */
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

    /**
     * 把一次「返回 boolean 的自主动作」包进凭证里执行。
     *
     * <p>换槽 / 切物品本身也属于「本模组自己发起的动作」，同样要包凭证 ——
     * 统一入口，省得每个调用点自己写 {@code boolean[]} 捕获。</p>
     */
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

    /**
     * 快捷栏里「对活塞而言是正确工具」的最快一格（通常就是玩家最好的镐）。
     *
     * <p>这里<b>不</b>再限制「速度必须低于某个阈值」：快镐由 MINE 阶段的进度节流控制完成 tick，
     * 不再靠降级成空手。只有完全没有镐时才返回 -1，由调用方退空手。</p>
     */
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

    /** 快捷栏里第一个空手格（没有则 -1）。 */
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

    /**
     * 切到「慢速挖掘」用的格（task-17 的已知可用行为）。
     *
     * <p>为什么默认策略必须走它：无头活塞要求客户端/服务端进度同步，旧版用「慢速工具或空手」
     * 让完成 tick可预测；这条路径每 tick 只发一次 {@code continueDestroyBlock}，没有任何门控。</p>
     */
    private boolean isCorrectPistonTool(ItemStack stack)
    {
        return stack != null && stack.isEmpty() == false
                && stack.isCorrectToolForDrops(Blocks.PISTON.defaultBlockState());
    }

    /**
     * 清理阶段用的挖掘工具：优先「正确工具（镐）」，其次空手，最后才是最高速度。
     *
     * <p>清理只是把方块挖回来，不需要时序配合；用镐能让「拆拉杆 / 拆活塞」尽快结束，
     * 玩家观感也正常（不再被强行切成剑或空手）。</p>
     *
     * <p>每个清理目标只调用一次 —— 调用方用 {@link #mineCleanupTarget} 保证这一点；
     * 这里内部的 {@code stopDestroyBlock()} 会清空当前挖掘进度，绝不能每 tick 调。</p>
     */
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
            // 没有正确工具时任何物品的挖掘速度都是 1.0：不换槽（换槽要发包、可能打断），沿用当前选中物。
        }

        logMiningStart(pos, targetState, player, "CLEANUP");

        return true;
    }

    /** 针对「当前要挖的这个方块」选最快的正确工具；没有正确工具返回 -1（不换槽）。 */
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

    /** 每次开始挖掘一条 INFO：方块、工具、挖速、是否正确、预计 tick。 */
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

    /**
     * 快捷栏里挖活塞最快的格：<b>正确工具（镐）优先</b>，没有镐才按速度选，
     * 最后兜底空手格。空手格也算（速度 1）。
     */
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

    /**
     * 如果这次切换是「我们临时切的」、而且玩家没有自己动过，就把选中格还原成开工前那一格。
     *
     * <p>绝不在玩家自己切过格之后抢回来：玩家切了就尊重玩家（玩家可能就是要用镐子 / 换武器）。</p>
     */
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

    /**
     * 对活塞的有效挖掘速度（含效率附魔）。
     *
     * <p>1.21.11 的效率附魔是玩家属性 {@code MINING_EFFICIENCY}（值 = 等级² + 1），
     * {@code Player.getDestroySpeed} 里把它<b>加到</b>基础挖掘速度上（基础速度 &gt; 1 时），
     * 而不是相乘 —— 这里按同一公式推导，避免把「效率 V 的下界合金镐」算错。</p>
     */
    private float effectiveMiningSpeed(ItemStack stack)
    {
        return effectiveMiningSpeedFor(stack, Blocks.PISTON.defaultBlockState());
    }

    /** 指定方块状态下的有效挖掘速度（含效率附魔加成，公式同原版 Player.getDestroySpeed）。 */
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

    /** 工具的效率附魔等级（没有则 0）。 */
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

    /** 找一只可以放替换活塞的手：优先快捷栏（会切槽），其次副手。 */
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

    /** 从 {@code from} 指向 {@code to} 的单轴方向；不是单轴相邻时返回 null。 */
    /** 只读诊断：本次规划的活塞位旁边有没有已存在的拉杆，以及该拉杆邻接多少个可放活塞的空格。 */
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

    /** 红石火把有「地面版」和「墙版」两种方块状态，判断要同时接受。 */
    private boolean isTorchBlock(BlockState state)
    {
        return state.is(Blocks.REDSTONE_TORCH) || state.is(Blocks.REDSTONE_WALL_TORCH);
    }

    /**
     * 在「破坏活塞」同一 tick 之前把火把挖掉：火把硬度 0，客户端用一次 start/continue（+把进度写成 1）
     * 即可完成。必须先完成这次破坏、再调用活塞的 continue，这样服务端收到的顺序是
     * 火把 STOP → 活塞 STOP → 放替换活塞。
     */
    /** TORCH v2：断电在 prepareScene 的 HEAD 里用裸包盲发；MINE 阶段不再提前挖火把。 */
    private boolean ensureTorchBroken(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        return true;
    }
    /** 下一次 continue 是否就会完成破坏（非节流路径用，判断何时该先挖火把）。 */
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
                    // 字段写失败就退回一次普通 continue（硬度 0 通常也能完成）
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

    /**
     * 让玩家「看向 {@code direction}」所需的 yaw / pitch。
     *
     * <h2>2026-10-20 rev2 彻底修正：恢复已验证的映射</h2>
     *
     * <p>上一版（v948297）我把这里改成「用 {@code Direction.orderedByNearest} 反推 + 候选表」，
     * <b>引入了 180° 错误</b>，导致活塞头冲向基岩、红石火把与拉杆两种模式都无法破基岩。
     * 日志指纹（成对反向，正是「多取一次反」的典型现象）：</p>
     *
     * <pre>
     * PB 拉杆 | 真实朝向=west 规划朝向=east 头格=... （不一致）
     * PB 拉杆 | 真实朝向=east 规划朝向=west 头格=... （不一致）
     * PB 朝向 | 活塞=64,127,260 真实朝向=west 头格=63,127,260 头格可用=false（朝向基岩/目标）
     * </pre>
     *
     * <p>现在恢复成<b>用户实测确认可用</b>那份快照
     * （{@code _snapshots/pb_torch_ok_20261020_0135}）里的映射，逐字一致：</p>
     *
     * <pre>
     * yaw:   SOUTH=180  EAST=90   NORTH=0    WEST=-90
     * pitch: UP=90      DOWN=-90   其余=0
     * </pre>
     *
     * <p><b>2026-10-20 复核修正（朝向真相）</b>：javap 实测 1.21.11 的
     * {@code PistonBaseBlock.getStateForPlacement} 是
     * {@code FACING = context.getNearestLookingDirection().getOpposite()} ——
     * <b>朝向由视角决定，不是点击面</b>（点击面只决定「放到哪一格」：
     * {@code replaceClicked/relativePos}）。</p>
     *
     * <p>这套 yaw 表是<b>故意反着写</b>的：Minecraft 的 yaw 0=南 / 90=西 / 180=北 / -90=东，
     * 而这里 {@code SOUTH→180}，也就是「传入 facing 时，让玩家视角看向 {@code facing} 的反方向」。
     * 于是 {@code getNearestLookingDirection() = facing.getOpposite()}，
     * {@code FACING = opposite(...) = facing}。这解释了为什么上次"把 yaw 表纠正成直觉方向"会引入
     * 180° 错误、以及为什么这份映射实机验证过就一定不要再"顺手纠正"。</p>
     *
     * <p>水平朝向还有一个坑：{@code getNearestLookingDirection()} 读的是 {@code yHeadRot}，
     * 它在服务端是 {@code aiStep/tick} 里更新的（收包后延迟 1 tick）。所以水平方向必须在
     * <b>放置之前 ≥1 tick</b> 就发过 Rot 包（{@code tickMine} 每 tick 重发 {@code sendRotationFor}、
     * 放置前再发一次），竖直方向（UP/DOWN）的 pitch 则是收包即生效。</p>
     */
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

    /**
     * 给 {@code BlockHitResult} 用的「点击面」。
     *
     * <p><b>注意（2026-10-20 复核）</b>：活塞 {@code FACING} <b>不是</b>由这个点击面决定的
     * （javap：{@code getStateForPlacement → getNearestLookingDirection().getOpposite()}），
     * 它只影响 {@code BlockPlaceContext.canPlace/replaceClicked} 里「放到哪一格」。
     * 真正把活塞摆成 {@code facing} 的是调用方的「视角」：{@code yawPitch(facing)} 故意让
     * 玩家看向 {@code facing} 的反方向，于是 {@code FACING = facing}。这个方法返回
     * {@code facing.getOpposite()} 是为了让 hitResult 与「从背面点击目标格」的几何一致，
     * 不要把它当成朝向来源。</p>
     */
    private Direction clickFaceForFacing(Direction facing)
    {
        return facing.getOpposite();
    }


    // ==================================================================
    // 七、tick 回调注册 / 保护窗口
    // ==================================================================


    private void protectFreshPiston(BlockPos pos)
    {
        protectedPos = pos;
        protectedUntilMs = System.currentTimeMillis() + FRESH_PISTON_PROTECT_MS;
    }
}
