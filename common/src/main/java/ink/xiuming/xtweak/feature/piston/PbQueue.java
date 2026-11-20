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

public final class PbQueue
{
    private static final String LOG_TAG = "活塞强制破坏";

    private static final int MAX_CONSECUTIVE_FAILURES = 5;

    private static final int MAX_SKIPS_PER_TICK = 32;

    private static final int MAX_IN_FLIGHT = 1;

    private static final long MAX_SCAN_VOLUME = 2_000_000L;

    private static final int MAX_DISTANCE_SORT_TARGETS = 100_000;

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


    public static boolean isBatching()
    {
        return batching;
    }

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
            return refuse("选区体积太大：" + volume + " 格超过扫描上限 " + MAX_SCAN_VOLUME
                    + " 格（这是防止卡死的体积保护，不是目标数量限制），请缩小选区");
        }

        String signalProblem = checkSignalSourceUsable(player, minecraft.level);

        if (signalProblem != null)
        {
            return refuse(signalProblem);
        }

        boolean filterApplied = PbFilter.appliesTo(mode) && PbFilter.axis().isOff() == false;
        List<Candidate> found = collectTargets(minecraft.level, region, mode);


        if (found.isEmpty())
        {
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

    private static String refuse(String reason)
    {
        XtweakLog.info(LOG_TAG, "PB 拒绝", "批量开始：{}", reason);

        return reason;
    }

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

    private static String checkBatchMaterials(LocalPlayer player, int targetCount)
    {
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
                PbBreaker.cancel(stopReason);
                currentStarted = false;

                return;
            }

            if (currentStarted)
            {
                onBlockFinished(player);
                currentStarted = false;
            }

            finishBatch(stopReason);

            return;
        }

        if (currentStarted)
        {
            if (PbBreaker.hasActiveSessions())
            {
                return;
            }

            onBlockFinished(player);
            currentStarted = false;
 tickCooldown = Math.max(tickCooldown,
                    Math.max(0, PersonalConfig.PistonForceBreak.TICK_INTERVAL.getIntegerValue()));

            if (stopRequested || retryPending || tickCooldown > 0)
            {
                return;
            }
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
                return;
            }

            BlockPos target = candidate.pos();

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


    private static void requestStop(String reason)
    {
        if (stopRequested)
        {
            return;
        }

        stopRequested = true;
        stopReason = reason;

    }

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

    private static boolean ensureTickHandler()
    {
        return tickHandlerInstalled;
    }
}
