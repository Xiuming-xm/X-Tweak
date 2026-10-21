package ink.xiuming.xtweak.feature.piston;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 「活塞强制破坏」的<b>批量队列</b>：把当前选区里所有白名单方块逐格交给
 * {@link PbBreaker} 处理。
 *
 * <h2>1. 队列怎么建</h2>
 *
 * <ol>
 *   <li>取当前模式求出的区域（{@link PbRegions#forMode}），拿到它的包围盒；</li>
 *   <li>安全闸：包围盒体积不能超过扫描上限（防止一个巨大选区把客户端卡死；这不是
 *       「目标数量上限」——目标数没有上限，框多少处理多少）；</li>
 *   <li>逐格筛：区域谓词命中 ∩ 坐标过滤通过（仅 MiniHUD / 投影）∩ 白名单方块；</li>
 *   <li>按<b>离玩家由近到远</b>排序（目标特别多时跳过排序、按扫描顺序处理）。</li>
 * </ol>
 *
 * <h2>2. 为什么按「由近到远」而不是坐标由小到大</h2>
 *
 * <p>批量破坏是长时间、逐格的动作，每格还会短暂重定向视角、拦一下攻击输入。
 * 按距离排序时，玩家先看到身边的目标被处理，进度可感知、也方便随时走开 / 补料；
 * 按坐标排序则会先把某个角落清空，玩家看到的多半是「远处莫名其妙在动」。
 * 同样距离的格按 y 从高到低，保证「一层层往下」的观感。</p>
 *
 * <h2>3. 驱动规则（为什么这么严）</h2>
 *
 * <ul>
 *   <li>同一时刻只把<b>一格</b>交给 {@link PbBreaker}，并且必须等它 {@code isBusy() == false}
 *       才取下一格 —— 状态机是单例的，两格同时跑会互相踩状态与视角；</li>
 *   <li>每格之前用 {@link PistonForceBreak#shouldProcess(BlockPos)} 复核一次（纯判定，
 *       无副作用）：排队期间玩家可能改了坐标过滤 / 关了功能 / 区域变了，不能拿建队时的结论硬跑；</li>
 *   <li>单格开始失败（空间不足 / 距离远 / 材料够不着……）只记日志并<b>跳过</b>，不中断整批；
 *       但「真的破过、却失败」连续超过 {@value #MAX_CONSECUTIVE_FAILURES} 格就停下来报告 ——
 *       这通常说明环境根本不适合破（例如拉杆被红石干扰），继续硬跑只会浪费材料；</li>
 *   <li>每格之间等配置的「每格间隔」刻：连续破格会不断重定向视角、拦攻击输入，太快观感很差。</li>
 * </ul>
 *
 * <h2>4. 开始前校验（任何一条不满足都不开工）</h2>
 *
 * <p>功能开关 / 模式不是手动 / 没有别的批量在跑 / 区域可求值 / 扫描体积不超限 /
 * 激励源前提（红石火把要求能秒破活塞）/ 坐标过滤没有把目标裁空 / 材料按「格数 × 2 活塞 +
 * 格数 × 1 拉杆」的保守上限够用（按整个背包算，主背包里的材料状态机会自动换出来）。
 * 所有拒绝原因都是可以直接展示给玩家的中文句子。</p>
 *
 * <h2>5. 停止与中断</h2>
 *
 * <ul>
 *   <li><b>手动停止</b>：让 {@link PbBreaker} 走它的清理流程（把当前格已放的活塞 / 拉杆收回来），
 *       清理完再汇总；</li>
 *   <li><b>功能被关 / 打开界面</b>：先停当前格并走清理，再汇总；</li>
 *   <li><b>换世界 / 换维度 / 玩家死亡</b>：这些情况下已经无法可靠清理，直接
 *       {@link PbBreaker#reset()} 并汇总（如实报告可能留下的残留格数）。</li>
 * </ul>
 */
public final class PbQueue
{
    private static final String LOG_TAG = "活塞强制破坏";

    /** 连续多少格「真的破过但失败」就停下整批（开始失败只算跳过，不计入这里）。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 5;

    /** 一 tick 最多连续跳过多少格（跳过不发任何动作，但仍设上限防止单 tick 卡顿）。 */
    private static final int MAX_SKIPS_PER_TICK = 32;

    /**
     * 同时在飞的目标数上限。
     *
     * <p><b>本轮固定为 1</b>：行为必须与「一次只破一格」的旧实现完全一致。
     * 以后开并行时只需要把这个常量改成 2~4，并让 {@link #findReadyTarget()}
     * 允许多个会话同时在飞；PbBreaker 注册表与场景队列已经是多实例结构。</p>
     */
    private static final int MAX_IN_FLIGHT = 1;

    /**
     * 包围盒扫描上限（格数）。
     *
     * <p>角点允许 ±30 000 000，三轴相乘可以到 10^22 量级 —— 真的去遍历会卡死客户端。
     * 这里给一个远大于正常用法、又不会让一次 tick 卡住的硬上限；超了就让玩家缩小选区。</p>
     */
    private static final long MAX_SCAN_VOLUME = 2_000_000L;

    /**
     * 超过这个候选数就不再按「离玩家远近」排序（改为按选区扫描顺序处理）。
     *
     * <p>排序不是功能上限 —— 只是几十万个目标排序会明显卡顿；跳过排序仍然全部处理。</p>
     */
    private static final int MAX_DISTANCE_SORT_TARGETS = 100_000;

    /** 排队中的一个候选（记录时就算好距离，排序时不再重复算）。 */
    private record Candidate(BlockPos pos, double distanceSq, int retries)
    {
    }

    private static final List<Candidate> targets = new ArrayList<>();

    private static boolean batching;
    private static int nextIndex;
    private static int successCount;
    private static int failureCount;
    private static int skipCount;
    private static int residueCount;
    private static int consecutiveFailures;
    private static int tickCooldown;
    private static boolean currentStarted;
    private static BlockPos currentTarget;
    private static int currentTargetRetries;
    private static int retryCount;
    private static int leverReuseCapableCount;
    private static int leverReusePlannedCount;
    private static boolean retryPending;
    private static int retryCooldown;
    private static final Map<String, Integer> skipReasonCounts = new LinkedHashMap<>();
    private static final String[] SKIP_CODES = {
            "NOT_WHITELIST", "NO_AIR_FACE", "UNREACHABLE", "NO_SPACE", "NO_MATERIAL",
            "BUSY", "STUCK", "NO_SUPPORT", "NO_LEVER_SPOT", "TORCH_CUT_FAILED", "PISTON_NOT_EXTENDED", "SLOW_TOOL_NOT_INSTANT", "LEVER_MISSING", "TORCH_REQUIRES_INSTANT", "NOT_READY", "OUT_OF_REGION", "FILTERED", "OTHER"
    };
    private static final String[][] SKIP_TEXT = {
            {"NOT_WHITELIST", "不在破坏白名单里"},
            {"NO_AIR_FACE", "四周没有空气面（活塞头无处可伸）"},
            {"UNREACHABLE", "玩家够不着（超出交互距离）"},
            {"NO_SPACE", "找不到能放活塞/拉杆的位置"},
            {"NO_MATERIAL", "活塞或拉杆不够"},
            {"NO_SUPPORT", "找不到能给活塞充能的拉杆支撑位"},
            {"RETRY_EXHAUSTED", "已重试到上限仍失败，跳过"},
            {"NO_LEVER_SPOT", "找不到可用的拉杆位置（相邻空气格没有 sturdy 支撑面）"},
            {"TORCH_CUT_FAILED", "火把没有在破坏活塞前消失，本格已中止清理"},
            {"PISTON_NOT_EXTENDED", "活塞真实朝向的头格不可用/没有伸出"},
            {"SLOW_TOOL_NOT_INSTANT", "当前工具无法秒破活塞，已跳过"},
            {"LEVER_MISSING", "慢速挖掘需要拉杆但快捷栏没有"},
            {"TORCH_REQUIRES_INSTANT", "红石火把模式需要能秒破活塞"},
            {"BUSY", "状态机正忙"},
            {"STUCK", "阶段停留超时中止"},
            {"NOT_READY", "选区/模式暂不可用"},
            {"OUT_OF_REGION", "不在当前选区内"},
            {"FILTERED", "被坐标过滤排除"},
            {"OTHER", "其它原因"}
    };
    private static String lastSkipCode;
    private static int consecutiveSkipSame;
    private static long totalBlockTicks;
    private static long fastestBlockTicks = Long.MAX_VALUE;
    private static long slowestBlockTicks;
    private static int timedBlockCount;
    private static boolean stopRequested;
    private static String stopReason;

    private static ClientLevel recordedLevel;
    private static ResourceKey<Level> recordedDimension;

    private static boolean tickHandlerInstalled;

    private PbQueue()
    {
    }

    // ==================================================================
    // 一、对外查询 / 开始 / 停止
    // ==================================================================

    /** 当前是否有一批正在跑。 */
    public static boolean isBatching()
    {
        return batching;
    }

    /**
     * 开始一批。
     *
     * @return {@code null} = 已开始；否则是给玩家看的拒绝原因
     */
    public static String start(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (batching)
        {
            return refuse("已经有一批在跑");
        }

        if (XTweakConfigs.Features.PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            return refuse("功能开关没开");
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (player == null || gameMode == null || minecraft == null || minecraft.level == null)
        {
            return refuse("还不在世界里");
        }

        if (PbBreaker.isBusy())
        {
            return refuse("上一格还没处理完（先等它结束或先停止）");
        }

        PbMode mode = PistonForceBreak.currentMode();
        PbRegions.Region region = PbRegions.forMode(mode);

        if (region == null)
        {
            return refuse(regionUnavailableReason(mode));
        }

        long volume = region.volume();


        if (volume > MAX_SCAN_VOLUME)
        {
            // 这不是「目标数量上限」，而是防止三轴相乘到 10^22 把客户端卡死的扫描保护。
            return refuse("选区体积太大：" + volume + " 格超过扫描上限 " + MAX_SCAN_VOLUME
                    + " 格（这是防止卡死的体积保护，不是目标数量限制），请缩小选区");
        }

        // ---- 激励源前提检查（放火把之前就拒绝）----
        //
        // 放在扫描选区之前：选区可能有几十万格，先扫完再拒绝纯属浪费，而且玩家等半天
        // 等到的还是一句「模式不适用」。红石火把要求「能秒破活塞」，拉杆没有额外前提。
        String signalProblem = checkSignalSourceUsable(player, minecraft.level);

        if (signalProblem != null)
        {
            return refuse(signalProblem);
        }

        boolean filterApplied = PbFilter.appliesTo(mode) && PbFilter.axis().isOff() == false;
        List<Candidate> found = collectTargets(minecraft.level, region, mode);


        if (found.isEmpty())
        {
            // 空选区（没选中投影 / 投影太大 / 投影里没有白名单方块 …）的精确原因在求解处
            // 已经算好并存在 Region.label 里；直接透传，别用下面这条通用文案盖掉它。
            if (region.isEmptyRegion())
            {
                return refuse(region.label());
            }

            return refuse(filterApplied
                    ? "坐标过滤后没有目标（选区里没有白名单方块）"
                    : "选区里没有白名单方块，无法开始");
        }

        String materialProblem = checkBatchMaterials(player, found.size());

        if (materialProblem != null)
        {
            return refuse(materialProblem);
        }

        if (ensureTickHandler() == false)
        {
            return refuse("无法注册客户端 tick 回调");
        }

        analyzeSharedLever(minecraft.level, player, found);
        targets.clear();
        targets.addAll(found);
        batching = true;
        nextIndex = 0;
        successCount = 0;
        failureCount = 0;
        skipCount = 0;
        residueCount = 0;
        consecutiveFailures = 0;
 tickCooldown = 0;
        currentStarted = false;
        currentTarget = null;
        currentTargetRetries = 0;
        retryCount = 0;
        PbBreaker.clearAllFailedPistons();
        leverReuseCapableCount = 0;
        leverReusePlannedCount = 0;
        retryPending = false;
        retryCooldown = 0;
        totalBlockTicks = 0L;
        fastestBlockTicks = Long.MAX_VALUE;
        slowestBlockTicks = 0L;
        timedBlockCount = 0;
        skipReasonCounts.clear();
        lastSkipCode = null;
        consecutiveSkipSame = 0;
        stopRequested = false;
        stopReason = null;
        recordedLevel = minecraft.level;
        recordedDimension = minecraft.level.dimension();


        showActionBar(player, Component.translatable(
                "xtweak.message.pistonForceBreakBatchProgress", 0, targets.size(), 0, 0));

        return null;
    }

    /** 统一拒绝出口：批量开始/扫描各阶段被拒绝时都留一条 INFO，动作栏提示会消失，日志不会。 */
    private static String refuse(String reason)
    {
        XtweakLog.info(LOG_TAG, "PB 拒绝", "批量开始：{}", reason);

        return reason;
    }

    /** 请求停止（异步：状态机可能要先把当前格的残留清掉）。 */
    public static void stop()
    {
        if (batching == false || stopRequested)
        {
            return;
        }

        stopRequested = true;
        stopReason = "已手动停止";

        LocalPlayer player = Minecraft.getInstance() == null ? null : Minecraft.getInstance().player;

        if (player != null)
        {
            showActionBar(player, Component.translatable(
                    "xtweak.message.pistonForceBreakBatchStopping"));
        }
    }

    // ==================================================================
    // 二、建队：区域遍历 / 坐标过滤 / 白名单 / 排序
    // ==================================================================

    /**
     * 遍历区域包围盒，收集候选方块并按「由近到远」排序。
     *
     * <p>用可变 {@link BlockPos.MutableBlockPos} 扫描、只把命中的格复制成不可变对象，
     * 避免为大选区里的每个空格都分配一个 BlockPos。</p>
     *
     * <p>目标数量<b>没有配置上限</b>：用户明确要求「框了多少就按顺序破多少」。
     * 这里只在候选数特别多时跳过距离排序（仍然全部处理，只是按区域扫描顺序），
     * 避免为几十万个目标排序白白卡一顿。</p>
     */
    /**
     * 只读离线规划：建队时对每个目标算一次 pistonPos/leverPos，按 leverPos 分组，
     * 估算「共享拉杆」能压缩多少格。不放置、不改状态，仅打汇总日志。
     */
    private static void analyzeSharedLever(ClientLevel level, LocalPlayer player, List<Candidate> found)
    {
        Map<BlockPos, Integer> levers = new LinkedHashMap<>();
        int planned = 0;

        for (Candidate candidate : found)
        {
            PbBlockFinder.Search search;

            try
            {
                search = PbBlockFinder.findPlacement(level, player, candidate.pos(), null, PbSignalSource.LEVER, java.util.List.of());
            }
            catch (RuntimeException e)
            {
                continue;
            }

            if (search.success() == false)
            {
                continue;
            }

            ++planned;
            levers.merge(search.placement().leverPos(), 1, Integer::sum);
        }

        if (planned == 0 || levers.isEmpty())
        {

            return;
        }

        int[] dist = new int[4];
        int max = 0;

        for (int served : levers.values())
        {
            ++dist[Math.min(3, served - 1)];
            max = Math.max(max, served);
        }

        double average = planned / (double) levers.size();

    }
    private static List<Candidate> collectTargets(ClientLevel level, PbRegions.Region region, PbMode mode)
    {
        List<Candidate> found = new ArrayList<>();
        BlockPos min = region.min();
        BlockPos max = region.max();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        boolean filterApplied = PbFilter.appliesTo(mode);

        Vec3 eye = Minecraft.getInstance().player == null
                ? Vec3.ZERO
                : Minecraft.getInstance().player.getEyePosition();

        for (int x = min.getX(); x <= max.getX(); ++x)
        {
            for (int y = min.getY(); y <= max.getY(); ++y)
            {
                for (int z = min.getZ(); z <= max.getZ(); ++z)
                {
                    cursor.set(x, y, z);

                    if (region.contains(cursor) == false)
                    {
                        continue;
                    }

                    if (filterApplied && PbFilter.passes(cursor) == false)
                    {
                        continue;
                    }

                    if (PbBlockFinder.isWhitelisted(level.getBlockState(cursor)) == false)
                    {
                        continue;
                    }

                    BlockPos pos = cursor.immutable();
                    found.add(new Candidate(pos, eye.distanceToSqr(Vec3.atCenterOf(pos)), 0));
                }
            }
        }

        // 目标特别多时不再排序（排序本身要花时间与内存）；处理顺序仍确定，且不设上限。
        if (found.size() <= MAX_DISTANCE_SORT_TARGETS)
        {
            found.sort(Comparator.comparingDouble(Candidate::distanceSq)
                    .thenComparing((a, b) -> Integer.compare(b.pos().getY(), a.pos().getY())));
        }
        else
        {
        }

        return found;
    }

    /** 区域求值为 null 时的原因：只区分「没装」与「装了但读取器加载失败」。 */
    private static String regionUnavailableReason(PbMode mode)
    {
        return switch (mode)
        {
            case LITEMATICA -> PbCompat.hasLitematica()
                    ? "已安装投影（Litematica），但选区读取器加载失败（可能版本不匹配）"
                    : "未安装投影（Litematica），投影选区模式不可用";
            case CORNER -> "角点选区无效";
        };
    }

    /**
     * 材料整批预检。
     *
     * <p>按需求做<b>保守上限</b>估算：每格 2 活塞（布置 1 + 替换 1）+ 1 拉杆。清理阶段会把
     * 自己放的活塞 / 拉杆挖回来，所以<b>实际净消耗通常更低</b>；这里宁可先拦住也不要
     * 破到一半没料。</p>
     *
     * <p><b>2026-10-20：不再要求材料先在快捷栏 / 副手。</b>状态机现在会直接从主背包把材料
     * 换到快捷栏（见 {@code PbBreakSession.ensureMaterialInHand}），所以这里只按<b>整个背包</b>
     * 的数量判够不够；「有没有空的快捷栏格可以承接换出」由单格开始前那一层判
     * （那时能给出更准确的每格原因）。</p>
     *
     * @return {@code null} = 材料够；否则是给玩家看的拒绝原因
     */
    private static String checkBatchMaterials(LocalPlayer player, int targetCount)
    {
        // 只要求「够一格就开工」：2 活塞 + 1 拉杆；后续材料不足会在单格开始前优雅停止整批。
        long needPistons = 2L;
        long needSignals = 1L;
        int totalPistons = PbBlockFinder.countInInventory(player, Items.PISTON);
        PbSignalSource source = PbSharedConfig.SIGNAL_SOURCE.getOptionListValue() instanceof PbSignalSource s
                ? s : PbSignalSource.LEVER;
        net.minecraft.world.item.Item signal = source == PbSignalSource.TORCH
                ? Items.REDSTONE_TORCH : Items.LEVER;
        String signalName = source == PbSignalSource.TORCH ? "红石火把" : "拉杆";
        int totalLevers = PbBlockFinder.countInInventory(player, signal);

        if (source == PbSignalSource.LEVER && PbSharedConfig.FAST_SUPPORT.getBooleanValue())
        {
            if (PbBlockFinder.configuredSupportBlocks().isEmpty())
            {
                return "材料不足：加速模式已开启，但「附着方块白名单」为空";
            }

            if (PbBlockFinder.hasAnySupportBlock(player) == false)
            {
                return "材料不足：加速模式至少需要 1 个白名单方块（任意一种即可，当前背包里没有）";
            }

            if (PbBlockFinder.hasAnySupportBlockInHotbar(player) == false)
            {
                XtweakLog.debug(LOG_TAG, "PB 材料", "附着方块不在快捷栏，逐格时自动从主背包换出");
            }
        }

        if (totalPistons < needPistons || totalLevers < needSignals)
        {
            return "材料不足：至少需要 2 个活塞 + 1 个" + signalName + "才能开工（当前 "
                    + totalPistons + " 活塞 + " + totalLevers + " " + signalName + "，目标 " + targetCount + " 格）";
        }

        // 「承接格」预检：材料只在主背包时，从背包换出需要一个<b>空的快捷栏格</b>当落脚点
        // （FarmHotbarSupply 只挑空格，绝不顶掉玩家手上的东西）。一个空格都没有的话，
        // 批量会在每一格开始前报一次「材料不足」，不如开工前直接说清楚。
        boolean needsHotbarSlot = PbBlockFinder.countInHotbar(player, Items.PISTON)
                + PbBlockFinder.countInOffhand(player, Items.PISTON) < needPistons
                || PbBlockFinder.countInHotbar(player, signal)
                + PbBlockFinder.countInOffhand(player, signal) < needSignals;

        if (needsHotbarSlot)
        {
            int emptyHotbarSlots = 0;

            for (int i = 0; i < net.minecraft.world.entity.player.Inventory.getSelectionSize(); ++i)
            {
                if (player.getInventory().getItem(i).isEmpty())
                {
                    ++emptyHotbarSlots;
                }
            }

            if (emptyHotbarSlots < 1)
            {
                return "材料不足：主背包里有材料，但快捷栏没有空格承接从背包换出（腾出一格再试）";
            }
        }

        return null;
    }

    /**
     * 激励源本身是否可用。
     *
     * <p>红石火把模式要求当前最快的镐能在配置刻数内挖掉活塞（默认 8 tick）。
     * 无头活塞需要「断火把 / 挖活塞 / 放替换活塞」在同一服务端 tick 完成；
     * 慢镐让客户端预测与服务端 elapsed 错位，无法稳定做到，因此直接拒绝，
     * 不再尝试慢速节流路径。拉杆模式不受此限制。</p>
     *
     * @return 可用返回 {@code null}；否则是给玩家看的拒绝原因
     */
    private static String checkSignalSourceUsable(LocalPlayer player, ClientLevel level)
    {
        if (PbSharedConfig.SIGNAL_SOURCE.getOptionListValue() == PbSignalSource.TORCH)
        {
            String refusal = PbInstantBreak.torchRefusalReason(player, level);

            if (refusal != null)
            {
                return refusal;
            }
        }

        return null;
    }

    // ==================================================================
    // 三、逐刻驱动
    // ==================================================================

    /** malilib 客户端 tick 回调（首次开始时懒注册）。 */
    public static void onClientTick(Minecraft minecraft)
    {
        if (batching == false)
        {
            return;
        }

        LocalPlayer player = minecraft == null ? null : minecraft.player;
        MultiPlayerGameMode gameMode = minecraft == null ? null : minecraft.gameMode;
        ClientLevel level = minecraft == null ? null : minecraft.level;

        if (player == null || gameMode == null || level == null)
        {
            finishBatch("已中断（不在世界里）");

            return;
        }

        if (level != recordedLevel
                || (recordedDimension != null && recordedDimension.equals(level.dimension()) == false))
        {
            // 换世界 / 换维度：清理已不可能，硬取消，别把状态带进新世界。
            PbBreaker.reset();
            finishBatch("换世界或换维度");

            return;
        }

        if (player.isRemoved() || player.isDeadOrDying())
        {
            PbBreaker.reset();
            finishBatch("玩家死亡或已移除");

            return;
        }

        if (XTweakConfigs.Features.PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            requestStop("功能被关闭");
        }

        // 打开界面时停止：单格状态机遇到界面会中止当前格，批量如果继续跑只会
        // 一格接一格地「开始 → 中止 → 清理」，白费材料与时间。
        if (minecraft.screen != null)
        {
            requestStop("打开了界面");
        }

        if (retryPending && currentStarted == false)
        {
            if (retryCooldown > 0)
            {
                --retryCooldown;

                if (retryCooldown > 0)
                {
                    return;
                }
            }

            retryPending = false;

            if (PbBreaker.startBreak(player, gameMode, currentTarget))
            {
                currentStarted = true;
                ++currentTargetRetries;

                XtweakLog.debug(LOG_TAG, "PB 重试", "目标={} 第 {}/{} 次原地重试成功",
                        currentTarget.toShortString(), currentTargetRetries, maxRetries());

                return;
            }

            String reason = PbBreaker.lastFailureReason();
            String code = skipCodeForReason(reason);

            if (isMaterialShortage(reason))
            {
                XtweakLog.warn(LOG_TAG, "PB 材料", "材料不足，停止批量：{}", reason);
                finishBatch("材料不足，已停止");

                return;
            }

            boolean deterministic = isDeterministicFailure(code);

            if (deterministic == false && currentTargetRetries < maxRetries())
            {
                ++currentTargetRetries;
                ++retryCount;
                retryPending = true;
                retryCooldown = Math.max(4, PersonalConfig.PistonForceBreak.TICK_INTERVAL.getIntegerValue());

                XtweakLog.debug(LOG_TAG, "PB 重试", "目标={} 第 {}/{} 次原地重试（原因：{}）",
                        currentTarget.toShortString(), currentTargetRetries, maxRetries(), reason);

                return;
            }

            ++skipCount;
            recordSkipCode(currentTarget, "RETRY_EXHAUSTED",
                    "已重试 " + currentTargetRetries + " 次仍失败，跳过（最后原因：" + reason + "）");

            currentTarget = null;
            currentTargetRetries = 0;
 tickCooldown = Math.max(4, PersonalConfig.PistonForceBreak.TICK_INTERVAL.getIntegerValue());

            return;
        }

        if (stopRequested)
        {
            if (PbBreaker.isBusy())
            {
                // 让当前格走清理流程；重复调用只更新原因，不会重启状态机。
                PbBreaker.cancel(stopReason);
                currentStarted = false;

                return;
            }

            if (currentStarted)
            {
                // 停止请求到达时上一格恰好已经结束：先把它记进统计，再汇总。
                onBlockFinished(player);
                currentStarted = false;
            }

            finishBatch(stopReason);

            return;
        }

        if (currentStarted)
        {
            // 会话还在跑就等；本轮最多一个会话，跑完的空档在这里结算。
            if (PbBreaker.hasActiveSessions())
            {
                return;
            }

            onBlockFinished(player);
            currentStarted = false;
 tickCooldown = Math.max(tickCooldown,
                    Math.max(0, PersonalConfig.PistonForceBreak.TICK_INTERVAL.getIntegerValue()));

            // 正常完成：若没有停止/重试/用户配置的间隔，本 tick 直接开始下一格，不再空等一刻。
            if (stopRequested || retryPending || tickCooldown > 0)
            {
                return;
            }
            // 否则继续往下走：activeSessionCount 已为 0，会进入 pick/startBreak。
        }

        if (PbBreaker.activeSessionCount() >= MAX_IN_FLIGHT)
        {
            return;
        }

        if (tickCooldown > 0)
        {
            --tickCooldown;

            return;
        }

        int skippedThisTick = 0;

        while (true)
        {
            if (nextIndex >= targets.size())
            {
                finishBatch(null);

                return;
            }

            Candidate candidate = findReadyTarget();

            if (candidate == null)
            {
                // 名额不够（本轮只可能是容量上限，不会在半路发生）：等下一刻。
                return;
            }

            BlockPos target = candidate.pos();

            // 复核：排队期间坐标过滤 / 功能 / 区域可能已经变了。
            if (PistonForceBreak.shouldProcess(target) == false)
            {
                ++skipCount;
                recordSkip(target, skipCodeForTarget(target));

                continue;
            }

            if (PbBreaker.startBreak(player, gameMode, target))
            {
                currentStarted = true;
                currentTarget = target;
                currentTargetRetries = candidate.retries();


                return;
            }

            // 开始失败：几何类确定性失败直接跳过；时序/服务端类失败原地重试同一格。
            int attempt = candidate.retries();
            String reason = PbBreaker.lastFailureReason();
            String code = skipCodeForReason(reason);

            if (isMaterialShortage(reason))
            {
                XtweakLog.warn(LOG_TAG, "PB 材料", "材料不足，停止批量：{}", reason);
                finishBatch("材料不足，已停止");

                return;
            }

            if (isDeterministicFailure(code) == false && attempt < maxRetries())
            {
                currentTarget = target;
                currentTargetRetries = attempt + 1;
                retryPending = true;
                retryCooldown = Math.max(4, PersonalConfig.PistonForceBreak.TICK_INTERVAL.getIntegerValue());
                ++retryCount;

                XtweakLog.debug(LOG_TAG, "PB 重试", "目标={} 第 {}/{} 次原地重试（开始失败：{}）",
                        target.toShortString(), currentTargetRetries, maxRetries(), reason);

                return;
            }

            ++skipCount;

            if (isDeterministicFailure(code))
            {
                recordSkip(target, code);
            }
            else
            {
                recordSkipCode(target, "RETRY_EXHAUSTED",
                        "已重试 " + attempt + " 次仍失败，跳过（最后原因：" + reason + "）");
            }

            if (++skippedThisTick >= MAX_SKIPS_PER_TICK)
            {
 tickCooldown = 1;

                return;
            }
        }
    }

    /**
     * 取下一个「就绪」的目标；没有名额 / 没目标时返回 null。
     *
     * <p>本轮名额固定 1（{@link #MAX_IN_FLIGHT}），所以行为与旧实现「一次一个」完全一致；
     * 以后开并行只改 {@link #MAX_IN_FLIGHT} 与这里的并发判断即可，筛选、跳过、材料校验、
     * 包序都不需要动。</p>
     */
    private static Candidate findReadyTarget()
    {
        if (PbBreaker.activeSessionCount() >= MAX_IN_FLIGHT)
        {
            return null;
        }

        if (nextIndex >= targets.size())
        {
            return null;
        }

        Candidate candidate = targets.get(nextIndex);
        ++nextIndex;

        return candidate;
    }

    private static String skipCodeForTarget(BlockPos target)
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft == null ? null : minecraft.level;
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (XTweakConfigs.Features.PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            return "NOT_READY";
        }

        if (level == null || player == null || target == null)
        {
            return "OTHER";
        }

        if (PistonForceBreak.shouldProcess(target) == false)
        {
            PbMode mode = PistonForceBreak.currentMode();
            PbRegions.Region region = PbRegions.forMode(mode);

            if (region == null)
            {
                return "NOT_READY";
            }

            if (region.contains(target) == false)
            {
                return "OUT_OF_REGION";
            }

            if (PbFilter.appliesTo(mode) && PbFilter.passes(target) == false)
            {
                return "FILTERED";
            }

            return "NOT_READY";
        }

        if (PbBlockFinder.isWhitelisted(level.getBlockState(target)) == false)
        {
            return "NOT_WHITELIST";
        }

        if (PbBlockFinder.hasAdjacentAir(level, target) == false)
        {
            return "NO_AIR_FACE";
        }

        if (PbBlockFinder.isInReach(player, target) == false)
        {
            return "UNREACHABLE";
        }

        return "OTHER";
    }

    private static String skipCodeForReason(String reason)
    {
        if (reason == null)
        {
            return "OTHER";
        }

        if (reason.contains("白名单")) return "NOT_WHITELIST";
        if (reason.contains("空气面") || reason.contains("伸不出来")) return "NO_AIR_FACE";
        if (reason.contains("距离") || reason.contains("够不着") || reason.contains("交互距离")) return "UNREACHABLE";
        if (reason.contains("空间") || reason.contains("放不") || reason.contains("位置")) return "NO_SPACE";
        if (reason.contains("TORCH_REQUIRES_INSTANT") || reason.contains("红石火把模式需要能秒破活塞"))
        {
            return "TORCH_REQUIRES_INSTANT";
        }

        if (reason.contains("材料") || reason.contains("活塞不") || reason.contains("拉杆不")) return "NO_MATERIAL";
        if (reason.contains("LEVER_MISSING")) return "LEVER_MISSING";
        if (reason.contains("SLOW_TOOL_NOT_INSTANT")) return "SLOW_TOOL_NOT_INSTANT";
        if (reason.contains("PISTON_NOT_EXTENDED") || reason.contains("活塞没有伸出") || reason.contains("头格")) return "PISTON_NOT_EXTENDED";
        if (reason.contains("TORCH_CUT_FAILED") || reason.contains("火把没有")) return "TORCH_CUT_FAILED";
        if (reason.contains("拉杆位置") || reason.contains("NO_LEVER_SPOT")) return "NO_LEVER_SPOT";
        if (reason.contains("支撑") || reason.contains("充能")) return "NO_SUPPORT";
        if (reason.contains("还没结束") || reason.contains("上一格") || reason.contains("忙")) return "BUSY";
        if (reason.contains("卡住") || reason.contains("超时")) return "STUCK";

        return "OTHER";
    }

    private static void recordSkip(BlockPos target, String code)
    {
        recordSkipCode(target, code, skipText(code));
    }

    private static void recordSkipCode(BlockPos target, String code, String detail)
    {
        skipReasonCounts.merge(code, 1, Integer::sum);

        if (code.equals("PISTON_NOT_EXTENDED"))
        {
            XtweakLog.debug(LOG_TAG, "PB 跳过", "目标={} 原因=[PISTON_NOT_EXTENDED] {}",
                    target.toShortString(), detail);
        }

        if (code.equals(lastSkipCode))
        {
            ++consecutiveSkipSame;
        }
        else
        {
            lastSkipCode = code;
            consecutiveSkipSame = 1;
        }

        if (consecutiveSkipSame == 3 || (consecutiveSkipSame > 3 && consecutiveSkipSame % 5 == 0))
        {
            XtweakLog.warn(LOG_TAG, "PB 跳过", "连续 {} 格都因 [{}] 跳过，可能选区/材料/站位有问题",
                    consecutiveSkipSame, code);
        }
    }

    /** 单格材料不足：不是这一格的问题，是整批没料了，应优雅停止批量而不是跳过。 */
    private static boolean isMaterialShortage(String reason)
    {
        if (reason == null)
        {
            return false;
        }

        return reason.contains("材料不足")
                || reason.contains("活塞不够")
                || reason.contains("拉杆不够")
                || reason.contains("激励源不够")
                || reason.contains("附着方块不够")
                || reason.contains("承接")
                || reason.contains("活塞在背包里")
                || reason.contains("拉杆在背包里")
                || reason.contains("激励源在背包里");
    }
    /** 几何/材料类确定性失败：原地重试没有意义，直接跳过。 */
    private static boolean isDeterministicFailure(String code)
    {
        return switch (code)
        {
            case "NOT_WHITELIST", "NO_AIR_FACE", "UNREACHABLE", "NO_SPACE", "NO_MATERIAL",
                    "NO_SUPPORT", "NO_LEVER_SPOT", "TORCH_CUT_FAILED", "SLOW_TOOL_NOT_INSTANT", "LEVER_MISSING", "TORCH_REQUIRES_INSTANT", "NOT_READY", "OUT_OF_REGION", "FILTERED" -> true;
            default -> false;
        };
    }

    private static int maxRetries()
    {
        return Math.max(0, Math.min(10, PbSharedConfig.MAX_RETRIES.getIntegerValue()));
    }

    private static String skipText(String code)
    {
        // NO_SPACE / NO_LEVER_SPOT 的文案依赖当前激励源，不能写死“活塞/拉杆”。
        if ("NO_SPACE".equals(code))
        {
            String signal = PbSharedConfig.SIGNAL_SOURCE.getOptionListValue() == PbSignalSource.TORCH
                    ? "红石火把" : "拉杆";
            return "找不到能放活塞/" + signal + "的位置";
        }

        if ("NO_LEVER_SPOT".equals(code))
        {
            return PbSharedConfig.SIGNAL_SOURCE.getOptionListValue() == PbSignalSource.TORCH
                    ? "找不到可用的红石火把位置（活塞相邻格没有可放置面）"
                    : "找不到可用的拉杆位置（相邻空气格没有 sturdy 支撑面）";
        }

        for (String[] pair : SKIP_TEXT)
        {
            if (pair[0].equals(code))
            {
                return pair[1];
            }
        }

        return "其它原因";
    }

    private static void logSkipSummary()
    {
        if (skipCount <= 0)
        {
            return;
        }

        StringBuilder builder = new StringBuilder();

        for (String code : SKIP_CODES)
        {
            if (builder.length() > 0)
            {
                builder.append(" ｜ ");
            }

            builder.append('[').append(code).append("] x")
                    .append(skipReasonCounts.getOrDefault(code, 0));
        }

        XtweakLog.info(LOG_TAG, "PB 结果", "本批跳过 {} 格：{}", skipCount, builder);
    }
    /** 一格处理结束后记账 / 报进度 / 判断是否该停下。 */
    /** 只读共享拉杆诊断计数（由 PbBreakSession 在规划成功时调用）。 */
    static void recordLeverReuseDiagnostic(boolean capable)
    {
        ++leverReusePlannedCount;

        if (capable)
        {
            ++leverReuseCapableCount;
        }
    }

    private static void onBlockFinished(LocalPlayer player)
    {
        // 失败重试：单格处理失败时不立刻统计为失败，而是重新排队（计数存在队列项里）；
        // 超过「失败重试次数」才作为 RETRY_EXHAUSTED 跳过。手动模式不走这条路径。
        if (PbBreaker.lastOperationSuccessful() == false && currentTarget != null
                && stopRequested == false)
        {
            String reason = PbBreaker.lastFailureReason();
            String code = skipCodeForReason(reason);

            if (isDeterministicFailure(code) == false && currentTargetRetries < maxRetries())
            {
                ++currentTargetRetries;
                ++retryCount;
                retryPending = true;
                retryCooldown = Math.max(4, PersonalConfig.PistonForceBreak.TICK_INTERVAL.getIntegerValue());

                XtweakLog.debug(LOG_TAG, "PB 重试", "目标={} 第 {}/{} 次原地重试（单格失败：{}）",
                        currentTarget.toShortString(), currentTargetRetries, maxRetries(), reason);

                return;
            }

            ++skipCount;

            if (isDeterministicFailure(code))
            {
                recordSkip(currentTarget, code);
            }
            else
            {
                recordSkipCode(currentTarget, "RETRY_EXHAUSTED",
                        "已重试 " + currentTargetRetries + " 次仍失败，跳过（最后原因：" + reason + "）");
            }

            currentTarget = null;
            currentTargetRetries = 0;

            return;
        }

        if (PbBreaker.lastOperationSuccessful())
        {
            ++successCount;
            consecutiveFailures = 0;

            if (currentTarget != null)
            {
                PbBreaker.clearFailedPistons(currentTarget);
            }
        }
        else
        {
            ++failureCount;
            ++consecutiveFailures;

            if (PbBreaker.lastOperationMayLeaveResidue())
            {
                ++residueCount;
            }
        }

        currentTarget = null;
        currentTargetRetries = 0;

        long blockTicks = PbBreaker.lastOperationTotalTicks();

        if (blockTicks > 0)
        {
            totalBlockTicks += blockTicks;
            fastestBlockTicks = Math.min(fastestBlockTicks, blockTicks);
            slowestBlockTicks = Math.max(slowestBlockTicks, blockTicks);
            ++timedBlockCount;
        }

        int done = successCount + failureCount;


        showActionBar(player, Component.translatable(
                "xtweak.message.pistonForceBreakBatchProgress",
                done, targets.size(), successCount, failureCount));

        if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES)
        {
            requestStop("连续失败 " + consecutiveFailures + " 格，已停止");
        }
    }

    // ==================================================================
    // 四、收尾 / 消息
    // ==================================================================

    private static void requestStop(String reason)
    {
        if (stopRequested)
        {
            return;
        }

        stopRequested = true;
        stopReason = reason;

    }

    /** 结束一批：播报汇总并清空内部状态。 */
    private static void finishBatch(String reason)
    {
        LocalPlayer player = Minecraft.getInstance() == null ? null : Minecraft.getInstance().player;

        if (player != null)
        {
            Component message = reason == null
                    ? Component.translatable("xtweak.message.pistonForceBreakBatchSummary",
                            targets.size(), successCount, failureCount, skipCount, residueCount)
                    : Component.translatable("xtweak.message.pistonForceBreakBatchStopped",
                            reason, targets.size(), successCount, failureCount, skipCount, residueCount);

            player.displayClientMessage(message, true);
        }

        XtweakLog.info(LOG_TAG, "PB 结果",
                "批量结束：原因={} 目标={} 成功={} 失败={} 跳过={} 重试={} 可能残留={}",
                reason == null ? "完成" : reason,
                targets.size(), successCount, failureCount, skipCount, retryCount, residueCount);



        logSkipSummary();

        if (timedBlockCount > 0)
        {
            XtweakLog.info(LOG_TAG, "PB 耗时", "本批 {} 格，平均 {} tick/格（最快 {}、最慢 {}）",
                    timedBlockCount, totalBlockTicks / timedBlockCount,
                    fastestBlockTicks, slowestBlockTicks);
        }

        if (residueCount > 0)
        {
            // 残留必须是「看得见」的：动作栏会消失，但日志和这一条额外提示要留在用户眼前。
            XtweakLog.warn(LOG_TAG, "PB 结果", "批量结束仍有 {} 个方块可能残留，请手动回收（坐标见清理日志）", residueCount);

            if (player != null)
            {
                player.displayClientMessage(Component.literal(
                        "活塞强制破坏：可能残留 " + residueCount + " 个方块，请手动回收（坐标见日志）"), true);
            }
        }

        batching = false;
        targets.clear();
        nextIndex = 0;
        successCount = 0;
        failureCount = 0;
        skipCount = 0;
        residueCount = 0;
        consecutiveFailures = 0;
 tickCooldown = 0;
        currentStarted = false;
        currentTarget = null;
        currentTargetRetries = 0;
        retryPending = false;
        retryCooldown = 0;
        stopRequested = false;
        stopReason = null;
        recordedLevel = null;
        recordedDimension = null;
    }

    private static void showActionBar(LocalPlayer player, Component message)
    {
        if (player != null)
        {
            player.displayClientMessage(message, true);
        }
    }

    // ==================================================================
    // 五、tick 回调注册
    // ==================================================================

    /**
     * 在 mod 初始化时注册一次批量队列的客户端 tick 回调。
     *
     * <p>和 {@code PbBreaker.registerTickHandler()} 同一个原因：malilib 的 TickHandler
     * 在迭代监听器列表，回调里再注册会 ConcurrentModificationException。批量开始可能由热键
     * 或队列 tick 触发，所以必须提前注册。</p>
     */
    public static void registerTickHandler()
    {
        if (tickHandlerInstalled)
        {
            return;
        }

        try
        {
            TickHandler.getInstance().registerClientTickHandler(PbQueue::onClientTick);
 tickHandlerInstalled = true;
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_TAG, "注册 tick",
                    "注册批量队列的客户端 tick 回调失败: {}", throwable.toString());
        }
    }

    /** 启动时已注册则返回 true；这里不再注册。 */
    private static boolean ensureTickHandler()
    {
        return tickHandlerInstalled;
    }
}
