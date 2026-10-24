package ink.xiuming.xtweak.feature.areafill;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FarmHotbarSupply;
import ink.xiuming.xtweak.feature.PlacementPackets;
import ink.xiuming.xtweak.feature.SelfActionGuard;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 一次范围填充任务：按格处理，优先可达格，够不到时暂停等待玩家走近。
 *
 * <p>投影打印机式「每 tick 多格」只用于放置和创造/秒破方块；服务端对普通方块
 * 只维护一个 destroyPos，因此普通方块仍然逐格挖。</p>
 */
public final class AreaFillTask
{
    private static final String LOG_TAG = "范围填充";

    private static final int SCAN_BUDGET = 4096;
    private static final int BREAK_TIMEOUT_TICKS = 200;
    private static final int AREA_FILL_OWNER = 0x4152464C;

    private final AreaFillSelection selection;
    private final ConfigEnums.AreaFillMode mode;
    private final ConfigEnums.AreaFillFillType fillType;
    private final AreaFillBlockTarget normalTarget;
    private final AreaFillBlockTarget mosaicA;
    private final AreaFillBlockTarget mosaicB;

    private final List<BlockPos> cells = new ArrayList<>();
    private final BitSet done;
    private int pass;
    private int index;
    private int completed;
    private int placed;
    private int broken;
    private int skipped;
    private int retries;

    private boolean paused;
    private boolean finished;
    private String stopReason;

    /** 收尾自查已跑过几轮（防止「够不到 → 再扫 → 还是够不到」无限循环）。 */
    private int verifyRounds;

    /** 收尾自查最多跑几轮。 */
    private static final int MAX_VERIFY_ROUNDS = 8;

    private BlockPos breakPos;
    private boolean breaking;
    private int breakTicks;
    private int breakRetry;
    private boolean instantBreak;
    private boolean waitingBreakConfirm;

    private BlockPos placePos;
    private AreaFillBlockTarget placeTarget;
    private int placeRetry;
    private int placeTicks;
    private boolean waitingPlaceConfirm;

    public AreaFillTask(AreaFillSelection selection, ConfigEnums.AreaFillMode mode,
            ConfigEnums.AreaFillFillType fillType, AreaFillBlockTarget normalTarget,
            AreaFillBlockTarget mosaicA, AreaFillBlockTarget mosaicB)
    {
        this.selection = selection;
        this.mode = mode;
        this.fillType = fillType;
        this.normalTarget = normalTarget;
        this.mosaicA = mosaicA;
        this.mosaicB = mosaicB;

        BlockPos min = selection.min();
        BlockPos max = selection.max();

        if (min != null && max != null)
        {
            for (int x = min.getX(); x <= max.getX(); x++)
            {
                for (int y = min.getY(); y <= max.getY(); y++)
                {
                    for (int z = min.getZ(); z <= max.getZ(); z++)
                    {
                        this.cells.add(new BlockPos(x, y, z));
                    }
                }
            }
        }

        this.done = new BitSet(this.cells.size());
    }

    public int total()
    {
        return this.cells.size();
    }

    public int completed()
    {
        return this.completed;
    }

    public int placed()
    {
        return this.placed;
    }

    public int broken()
    {
        return this.broken;
    }

    public int skipped()
    {
        return this.skipped;
    }

    public boolean paused()
    {
        return this.paused;
    }

    public boolean finished()
    {
        return this.finished;
    }

    public String stopReason()
    {
        return this.stopReason;
    }

    public int percent()
    {
        return this.cells.isEmpty() ? 100 : Math.min(100, this.completed * 100 / this.cells.size());
    }

    public ConfigEnums.AreaFillMode mode()
    {
        return this.mode;
    }

    public ConfigEnums.AreaFillFillType fillType()
    {
        return this.fillType;
    }

    public void tick(Minecraft minecraft)
    {
        if (this.finished)
        {
            return;
        }

        LocalPlayer player = minecraft == null ? null : minecraft.player;
        ClientLevel level = minecraft == null ? null : minecraft.level;

        if (player == null || level == null || minecraft.gameMode == null)
        {
            this.finish("不在世界里");
            return;
        }

        FarmHotbarSupply.keepAlive(AREA_FILL_OWNER);

        if (this.breaking)
        {
            this.tickBreak(minecraft, player, level);
            return;
        }

        if (this.waitingBreakConfirm)
        {
            this.tickBreakConfirm(player, level);
            return;
        }

        if (this.waitingPlaceConfirm)
        {
            this.tickPlaceConfirm(player, level);
            return;
        }

        if (this.paused)
        {
            this.paused = false;
            this.index = 0;
        }

        int scanned = 0;
        int actions = 0;

        while (scanned < SCAN_BUDGET && actions < AreaFillConfig.PLACE_PER_TICK.getIntegerValue())
        {
            if (this.index >= this.cells.size())
            {
                if (this.mode == ConfigEnums.AreaFillMode.MOSAIC && this.pass == 0)
                {
                    this.pass = 1;
                    this.index = 0;
                    continue;
                }

                // 收尾自查：玩家中途移动会让「当时够不到」的格子被跳过；
                // 在「认为完成」之前再扫一遍，把还没达标、现在够得到的格子重新排队。
                if (this.verifyRounds < MAX_VERIFY_ROUNDS && this.verifyPending(player, level))
                {
                    this.verifyRounds++;
                    this.index = 0;
                    continue;
                }

                this.finish(null);
                return;
            }

            int cellIndex = this.index;
            BlockPos pos = this.cells.get(this.index);
            this.index++;
            scanned++;

            if (this.done.get(cellIndex))
            {
                continue;
            }

            AreaFillBlockTarget target = this.targetFor(pos, level);

            if (target == null)
            {
                // 本遍不处理这一奇偶（替换模式下则是「这个格子不是要被替换的方块」）：
                // 留给下一遍 / 直接跳过，绝不能在 done 里标掉。
                continue;
            }

            BlockState existing = level.getBlockState(pos);

            // 「破坏原有方块」与「替换模式」都是「先破坏、再放置」，所以「生存模式遇到
            // 不可破坏的方块就跳过」在这一处统一判掉：不发破坏包、不等待、不算失败，
            // 直接当作「这一格不用处理」继续扫下一格。
            // 判定刻意放在「够不够得到」之前 —— 这类格子即使现在还够不到也永远处理不成，
            // 不该留在 pending 里（否则收尾自查会把它算成「没做完」，任务停在 <100%）。
            // 创造模式不拦（判据见 skipIfUnbreakable）—— 创造本来就能一键挖掉基岩。
            if (this.needsBreaking(existing)
                    && this.skipIfUnbreakable(player, level, pos, existing, cellIndex))
            {
                continue;
            }

            if (player.isWithinBlockInteractionRange(pos, 1.0D) == false)
            {
                // 留给玩家走近后重新扫描；不在本 tick 计为完成。
                continue;
            }

            this.paused = false;

            boolean desiredAir = target.isAir();

            if (target.matches(existing))
            {
                this.markDone(cellIndex);
                continue;
            }

            // 替换模式：必须「先破坏再放」，所以不受「只填充空气」限制
            if (this.fillType == ConfigEnums.AreaFillFillType.AIR_ONLY
                    && this.mode != ConfigEnums.AreaFillMode.REPLACE)
            {
                if (desiredAir || existing.isAir() == false)
                {
                    this.markDone(cellIndex);
                    continue;
                }

                this.beginPlace(pos, target);
                actions++;

                if (this.finished)
                {
                    return;
                }

                if (this.waitingPlaceConfirm
                        && this.placeTarget != null
                        && this.placeTarget.matches(level.getBlockState(pos)))
                {
                    this.waitingPlaceConfirm = false;
                    this.placed++;
                    this.markDone(cellIndex);
                    this.placePos = null;
                    this.placeTarget = null;
                    continue;
                }

                return;
            }

            // 破坏原有方块：按格替换；目标空气时只破坏不放置。
            // 「替换模式」走的也是这段（它同样要「先破坏再放置」）；
            // 生存模式下不可破坏方块的跳过已在上面统一判掉。
            if (existing.isAir() == false)
            {
                this.beginBreak(pos, target, cellIndex);
                actions++;

                // 秒破（创造 / 急迫够高）时「破坏 + 放置」都会在本地预测里当场完成，
                // 那就当场标完成并继续 while 循环处理下一格 —— 这是「一 tick 处理多个方块」的关键：
                // 以前这里无条件 return，所以无论破得多快都只能一格一格走。
                if (this.instantBreak && this.placePos != null && this.placeTarget != null
                        && this.placeTarget.matches(level.getBlockState(this.placePos)))
                {
                    this.waitingPlaceConfirm = false;
                    this.placed++;
                    this.markDone(cellIndex);
                    this.placePos = null;
                    this.placeTarget = null;
                    continue;
                }

                return;
            }

            this.beginPlace(pos, target);
            actions++;

            if (this.finished)
            {
                return;
            }

            if (this.waitingPlaceConfirm
                    && this.placeTarget != null
                    && this.placeTarget.matches(level.getBlockState(pos)))
            {
                this.waitingPlaceConfirm = false;
                this.placed++;
                this.markDone(cellIndex);
                this.placePos = null;
                this.placeTarget = null;
                continue;
            }

            return;
        }

        if (scanned >= SCAN_BUDGET && actions == 0)
        {
            return;
        }

        if (this.index >= this.cells.size())
        {
            if (this.mode == ConfigEnums.AreaFillMode.MOSAIC && this.pass == 0)
            {
                this.pass = 1;
                this.index = 0;
            }
            else if (this.hasPendingReachable(player, level) == false)
            {
                this.paused = true;
            }
        }
        else if (actions == 0 && scanned == 0)
        {
            this.paused = true;
        }
    }

    private AreaFillBlockTarget targetFor(BlockPos pos, ClientLevel level)
    {
        if (this.mode == ConfigEnums.AreaFillMode.NORMAL)
        {
            return this.normalTarget;
        }

        if (this.mode == ConfigEnums.AreaFillMode.REPLACE)
        {
            // 替换模式：只有「现在确实是"要被替换的方块"」的格子才处理；
            // 处理方式沿用原版那套「目标不匹配 ⇒ 先破坏再放置」，所以等于「拆掉旧的、放新的」。
            // 这里只比方块类型（不比朝向/上下半砖），因为要替换的往往是整批同类方块。
            if (this.mosaicB == null || this.mosaicA == null || level == null)
            {
                return null;
            }

            BlockState existing = level.getBlockState(pos);
            return existing.getBlock() == this.mosaicB.block() ? this.mosaicA : null;
        }

        boolean even = ((pos.getX() + pos.getY() + pos.getZ()) & 1) == 0;

        if (this.pass == 0)
        {
            return even ? this.mosaicA : null;
        }

        // 第二遍主要处理另一奇偶；第一遍没够到的剩余格也在这里补上。
        return even ? this.mosaicA : this.mosaicB;
    }

    private boolean hasPendingReachable(LocalPlayer player, ClientLevel level)
    {
        for (int i = 0; i < this.cells.size(); i++)
        {
            if (this.done.get(i) == false && player.isWithinBlockInteractionRange(this.cells.get(i), 1.0D))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * 当前「正在处理」的格子（破坏 / 放置进行中），给高亮用。
     *
     * <p>蓝色高亮的语义是「这一格正在被处理」，而不是「所有待处理的格子」。
     * 大面积选区如果把待处理格全画成蓝色，既看不清进度也糊视线。</p>
     */
    public java.util.List<BlockPos> currentWorkPositions()
    {
        java.util.List<BlockPos> out = new java.util.ArrayList<>(2);

        if (this.breakPos != null)
        {
            out.add(this.breakPos);
        }

        if (this.placePos != null && this.placePos.equals(this.breakPos) == false)
        {
            out.add(this.placePos);
        }

        return out;
    }

    /**
     * 收尾自查：是否还有「还没达标、但现在够得到」的格子。
     *
     * <p>替换模式里「本来就不该动」的格子（{@code targetFor} 返回 null）不算未完成，
     * 否则会永远重排队。</p>
     */
    private boolean verifyPending(LocalPlayer player, ClientLevel level)
    {
        for (int i = 0; i < this.cells.size(); i++)
        {
            if (this.done.get(i))
            {
                continue;
            }

            BlockPos pos = this.cells.get(i);

            if (this.targetFor(pos, level) == null)
            {
                continue;
            }

            if (player.isWithinBlockInteractionRange(pos, 1.0D))
            {
                return true;
            }
        }

        return false;
    }

    private void markDone(int cellIndex)
    {
        if (this.done.get(cellIndex) == false)
        {
            this.done.set(cellIndex);
            this.completed++;
        }
    }

    // ==================================================================
    // 「生存模式跳过不可破坏方块」判据
    // ==================================================================

    /**
     * 这个方块是不是「原版不可破坏」。
     *
     * <p>原版 {@code BlockState#getDestroySpeed(BlockGetter, BlockPos)} 有三种语义：
     * {@code > 0} 正常硬度、{@code = 0} 秒破（草/火把/花之类）、{@code < 0}
     * <b>不可破坏</b>。基岩 / 屏障 / 命令方块 / 末地传送门框架 / 结构空位 / 拼图方块
     * 等原版都是 -1，所以「硬度 &lt; 0」就是「空手、钻石镐、急迫 255 全都挖不动」。</p>
     *
     * <p><b>创造模式不适用这条判据</b>：创造本来就是一碰就碎基岩，
     * 若把这条判据无条件套上去，创造模式反而会「挖不动基岩」，与原版相反。
     * 创造/生存的分流见 {@link #shouldSkipUnbreakable}。</p>
     */
    private static boolean isUnbreakable(ClientLevel level, BlockPos pos, BlockState state)
    {
        return state != null && state.getDestroySpeed(level, pos) < 0.0F;
    }

    /**
     * 这一格要不要「因为生存模式挖不动」而跳过。
     *
     * <p>创造模式的判法<b>复用本文件已有的那一处</b>（{@link #beginBreak} 里决定「秒破」的
     * {@code player.getAbilities().instabuild}）：同一个判据同时决定「这一格能不能秒破」
     * 和「这一格要不要跳过」，不会出现「按秒破算、却被跳过」或反过来的矛盾。</p>
     *
     * <p>创造模式的挖速判定在客户端就是走 {@code instabuild} 分支
     * （{@code startDestroyBlock} 直接 {@code destroyBlock}），所以用它判「创造可以破坏」
     * 与真正发生的破坏行为完全一致。</p>
     *
     * @return true = 生存模式且方块不可破坏（这一格不处理）
     */
    private static boolean shouldSkipUnbreakable(LocalPlayer player, ClientLevel level, BlockPos pos, BlockState state)
    {
        if (player == null || level == null || state == null || state.isAir())
        {
            return false;
        }

        // 创造模式：不拦。创造能破坏基岩，行为保持原样。
        if (player.getAbilities().instabuild)
        {
            return false;
        }

        return isUnbreakable(level, pos, state);
    }

    /**
     * 这一格在「破坏原有方块」/「替换模式」下，是不是真的要先把原有方块挖掉。
     *
     * <p>「只填空气」模式（且不是替换模式）压根不会破坏任何东西，所以不套不可破坏方块的判据 ——
     * 那里的基岩和别的占位方块一样，只需要「这一格不处理」静静标完成，
     * 不必记进「跳过不可破坏方块」的统计里。</p>
     */
    private boolean needsBreaking(BlockState existing)
    {
        if (existing == null || existing.isAir())
        {
            return false;
        }

        // 与下半段那段「破坏原有方块」的条件保持一致：
        // 替换模式不受「只填充空气」限制；其它模式只有 fillType=REPLACE 才会挖。
        return this.fillType == ConfigEnums.AreaFillFillType.REPLACE
                || this.mode == ConfigEnums.AreaFillMode.REPLACE;
    }

    /**
     * 生存模式下遇到不可破坏的方块 ⇒ 跳过这一格（标完成 + 计数 + 记一条 DEBUG）。
     *
     * <p><b>跳过绝不能留下 pending</b>：本任务的状态机只按 {@code done} 位图推进 ——
     * 每格处理完必须走到 {@link #markDone}，否则收尾自查（{@link #verifyPending} /
     * {@link #hasPendingReachable}）会把这格反复排回队列，表现为「任务卡在 99% 不走」。
     * 这里用 {@code markDone} 而不是「失败重试」，就是让这一格和「本来已是目标方块」一样
     * 算作「不用处理」，{@code index} 继续往前扫。</p>
     *
     * <p>日志按<b>方块类型</b>做 {@code XtweakLog.once} 去重：一片 100×100 的基岩地板
     * 整个会话只打一条，不会每格刷屏；跳过的总格数由任务收尾的「跳过 N 格」体现。</p>
     *
     * @return true = 已跳过（调用方继续扫下一格）；false = 这一格照常处理
     */
    private boolean skipIfUnbreakable(LocalPlayer player, ClientLevel level, BlockPos pos,
            BlockState state, int cellIndex)
    {
        if (shouldSkipUnbreakable(player, level, pos, state) == false)
        {
            return false;
        }

        this.skipped++;
        this.markDone(cellIndex);
        XtweakLog.once("areaFill.unbreakable." + BuiltInRegistries.BLOCK.getKey(state.getBlock()),
                LOG_TAG, "跳过", "生存模式跳过不可破坏的方块 {}：不破坏、不等待（创造模式仍照旧破坏；"
                        + "本会话该方块只记这一次）", state.getBlock().getName().getString());
        return true;
    }

    /**
     * 放弃一个已经开始的挖掘动作（松手）。
     *
     * <p>原版 {@code MultiPlayerGameMode} 内部还存着「正在挖的目标 / 已经积累的进度」，
     * 只把我们自己的 {@code breaking} 标志置回去不够 —— 和 {@link #finish(String)}
     * 里那段收尾同一个口径。</p>
     */
    private static void abortDestroyBlock()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.gameMode == null)
        {
            return;
        }

        try
        {
            SelfActionGuard.runOwned("areaFill", () -> minecraft.gameMode.stopDestroyBlock());
        }
        catch (Throwable ignored)
        {
        }
    }

    private void beginBreak(BlockPos pos, AreaFillBlockTarget target, int cellIndex)
    {
        this.breakPos = pos;
        this.breaking = true;
        this.breakTicks = 0;
        this.breakRetry = 0;
        this.instantBreak = false;

        LocalPlayer player = Minecraft.getInstance().player;
        ClientLevel level = Minecraft.getInstance().level;

        if (player == null || level == null || Minecraft.getInstance().gameMode == null)
        {
            this.finish("不在世界里");
            return;
        }

        BlockState state = level.getBlockState(pos);

        // 兜底：tick 那边进入前已经判过一次，这里再判一次是为了让「开始挖」这个动作
        // 自己就带着约束 —— 绝不能在生存模式对不可破坏方块发起挖掘，
        // 否则只会白等 BREAK_TIMEOUT_TICKS 再走重试，最后才标记跳过。
        if (this.skipIfUnbreakable(player, level, pos, state, cellIndex))
        {
            this.breaking = false;
            this.breakPos = null;
            return;
        }

        float progress = state.getDestroyProgress(player, level, pos);
        boolean creative = player.getAbilities().instabuild;

        if (creative || progress >= 1.0F)
        {
            this.instantBreak = true;
            SelfActionGuard.runOwned("areaFill", () ->
                    Minecraft.getInstance().gameMode.startDestroyBlock(pos, Direction.UP));
            this.breakTicks = 1;

            // 秒破（创造模式 / 急迫等级够高）时 startDestroyBlock 会在本地直接把方块变成空气，
            // 那就没必要再等下一 tick 的「破坏确认」—— 少等这一 tick，等于每 tick 都能推进一格。
            // 用户实测「急迫 256 也还是一格一格有间隔」就是被这里的确认等待拖的。
            if (level.getBlockState(pos).isAir())
            {
                this.breaking = false;
                this.waitingBreakConfirm = false;
                this.onBreakSuccess(player, level);
                return;
            }

            this.waitingBreakConfirm = true;
            this.breaking = false;
            return;
        }

        this.switchToBestTool(player, state);
        SelfActionGuard.runOwned("areaFill", () ->
                Minecraft.getInstance().gameMode.startDestroyBlock(pos, Direction.UP));
        this.breakTicks = 1;
    }

    private void tickBreak(Minecraft minecraft, LocalPlayer player, ClientLevel level)
    {
        if (this.breakPos == null)
        {
            this.breaking = false;
            this.finish("破坏目标丢失");
            return;
        }

        BlockPos pos = this.breakPos;
        BlockState state = level.getBlockState(pos);

        if (state.isAir())
        {
            this.onBreakSuccess(player, level);
            return;
        }

        // 挖掘途中才变成「生存 + 不可破坏」（中途切回生存 / 方块更新把目标换成了基岩）：
        // 立刻松手并跳过这一格，别空等 BREAK_TIMEOUT_TICKS 再走重试。
        // 此刻这一格就是 index-1（与本文件其它「破坏进行中」的收尾口径一致）。
        if (this.skipIfUnbreakable(player, level, pos, state, this.index - 1))
        {
            this.breaking = false;
            this.breakPos = null;
            abortDestroyBlock();
            return;
        }

        if (++this.breakTicks > BREAK_TIMEOUT_TICKS)
        {
            this.retryBreak(player, "挖掘超时");
            return;
        }

        SelfActionGuard.runOwned("areaFill", () ->
                minecraft.gameMode.continueDestroyBlock(pos, Direction.UP));
    }

    private void tickBreakConfirm(LocalPlayer player, ClientLevel level)
    {
        if (this.breakPos == null)
        {
            this.waitingBreakConfirm = false;
            this.finish("破坏目标丢失");
            return;
        }

        if (level.getBlockState(this.breakPos).isAir())
        {
            this.waitingBreakConfirm = false;
            this.onBreakSuccess(player, level);
            return;
        }

        if (++this.breakTicks > 20)
        {
            this.waitingBreakConfirm = false;
            this.retryBreak(player, "秒破后方块仍在");
        }
    }

    private void retryBreak(LocalPlayer player, String reason)
    {
        // 重试前再确认一次：生存模式下本来就挖不动的方块，重试多少轮都没用 ——
        // 直接跳过这一格（不占 breakRetry，免得白转 RETRIES 轮）。
        ClientLevel level = Minecraft.getInstance().level;

        if (this.breakPos != null && level != null
                && this.skipIfUnbreakable(player, level, this.breakPos,
                        level.getBlockState(this.breakPos), this.index - 1))
        {
            this.breaking = false;
            this.waitingBreakConfirm = false;
            this.breakPos = null;
            this.breakRetry = 0;
            abortDestroyBlock();
            return;
        }

        this.breakRetry++;

        if (this.breakRetry > AreaFillConfig.RETRIES.getIntegerValue())
        {
            this.skipped++;
            this.markDone(this.index - 1);
            this.breaking = false;
            this.breakPos = null;
            this.breakRetry = 0;
            return;
        }

        BlockPos pos = this.breakPos;
        this.breaking = true;
        this.waitingBreakConfirm = false;
        this.breakTicks = 0;

        if (pos != null && Minecraft.getInstance().gameMode != null)
        {
            SelfActionGuard.runOwned("areaFill", () ->
                    Minecraft.getInstance().gameMode.startDestroyBlock(pos, Direction.UP));
        }
    }

    private void onBreakSuccess(LocalPlayer player, ClientLevel level)
    {
        BlockPos pos = this.breakPos;
        this.breaking = false;
        this.waitingBreakConfirm = false;
        this.breakPos = null;
        this.broken++;

        if (pos == null)
        {
            this.finish("破坏位置丢失");
            return;
        }

        // 替换模式：这个格子刚被破坏成空气，再按「当前方块类型」筛选就永远不匹配了，
        // 所以这一路直接用当初选定的「替换用方块」。
        AreaFillBlockTarget target = this.mode == ConfigEnums.AreaFillMode.REPLACE
                ? this.mosaicA
                : this.targetFor(pos, level);

        if (target == null || target.isAir())
        {
            this.markDone(this.index - 1);
            return;
        }

        this.beginPlace(pos, target);
    }

    private void beginPlace(BlockPos pos, AreaFillBlockTarget target)
    {
        this.placePos = pos;
        this.placeTarget = target;
        this.placeRetry = 0;
        this.placeTicks = 0;
        this.waitingPlaceConfirm = false;
        this.tryPlaceNow();
    }

    private void tryPlaceNow()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        ClientLevel level = minecraft == null ? null : minecraft.level;

        if (player == null || level == null || minecraft.gameMode == null || this.placePos == null || this.placeTarget == null)
        {
            this.finish("不在世界里");
            return;
        }

        if (this.placeRetry > AreaFillConfig.RETRIES.getIntegerValue())
        {
            this.skipped++;
            this.markDone(this.index - 1);
            this.placePos = null;
            this.placeTarget = null;
            return;
        }

        ItemStack material = this.placeTarget.itemStack();

        if (material.isEmpty())
        {
            this.finish("目标方块没有对应物品");
            return;
        }

        Item item = material.getItem();
        FarmHotbarSupply.setAcquireOwner(AREA_FILL_OWNER);
        // 2026-10-24：从背包取建材也吃「通用」分类的「从背包中取出物品」总开关，
        // 关掉后就只用快捷栏里已有的材料（与自动农商同一口径）。
        FarmHotbarSupply.setAllowBackpack(XTweakConfigs.Features.SEARCH_BACKPACK.getBooleanValue());
        FarmHotbarSupply.setAllowedHotbarSlots(java.util.Set.of());
        FarmHotbarSupply.setPreferOffhand(false);
        int result = FarmHotbarSupply.acquire(player, minecraft.gameMode, item);

        if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            this.waitingPlaceConfirm = true;
            this.placeTicks = 0;
            return;
        }

        if (result == FarmHotbarSupply.RESULT_MISSING)
        {
            this.finish("材料不足");
            return;
        }

        Direction face = this.placeFace(this.placeTarget);
        net.minecraft.world.phys.BlockHitResult hit = PlacementPackets.atEmpty(this.placePos, face);

        float oldYaw = player.getYRot();
        float oldPitch = player.getXRot();
        float oldHeadYaw = player.yHeadRot;
        Direction targetFacing = this.placeTarget.facing();
        boolean rotate = targetFacing != null;

        if (rotate)
        {
            float yaw = targetFacing.getAxis().isHorizontal()
                    ? yawForDirection(targetFacing.getOpposite()) : 0.0F;
            float pitch = targetFacing == Direction.UP ? 90.0F
                    : targetFacing == Direction.DOWN ? -90.0F : 0.0F;

            player.setYRot(yaw);
            player.setYHeadRot(yaw);
            player.setXRot(pitch);

            if (player.connection != null)
            {
                player.connection.send(new ServerboundMovePlayerPacket.Rot(
                        yaw, pitch, player.onGround(), false));
            }
        }

        InteractionResult interaction;

        try
        {
            interaction = PlacementPackets.useItemOnOwned("areaFill", minecraft.gameMode,
                    player, InteractionHand.MAIN_HAND, hit);
        }
        finally
        {
            if (rotate)
            {
                player.setYRot(oldYaw);
                player.setYHeadRot(oldHeadYaw);
                player.setXRot(oldPitch);
            }
        }

        this.waitingPlaceConfirm = true;
        this.placeTicks = 0;

        if (interaction.consumesAction() == false)
        {
            this.placeRetry++;
        }
    }

    private void tickPlaceConfirm(LocalPlayer player, ClientLevel level)
    {
        if (this.placePos == null || this.placeTarget == null)
        {
            this.waitingPlaceConfirm = false;
            return;
        }

        if (this.placeTarget.matches(level.getBlockState(this.placePos)))
        {
            this.waitingPlaceConfirm = false;
            this.placed++;
            this.markDone(this.index - 1);
            this.placePos = null;
            this.placeTarget = null;
            return;
        }

        if (++this.placeTicks > 20)
        {
            this.waitingPlaceConfirm = false;
            this.placeRetry++;
            this.tryPlaceNow();
        }
    }

    private Direction placeFace(AreaFillBlockTarget target)
    {
        if (target.block() instanceof net.minecraft.world.level.block.SlabBlock)
        {
            return target.desiredState().getValue(net.minecraft.world.level.block.SlabBlock.TYPE)
                    == net.minecraft.world.level.block.state.properties.SlabType.TOP ? Direction.DOWN : Direction.UP;
        }

        if (target.block() instanceof net.minecraft.world.level.block.StairBlock)
        {
            return target.desiredState().getValue(net.minecraft.world.level.block.StairBlock.HALF)
                    == net.minecraft.world.level.block.state.properties.Half.TOP ? Direction.DOWN : Direction.UP;
        }

        if (target.axis() != null)
        {
            return switch (target.axis())
            {
                case Y -> Direction.UP;
                case X -> Direction.EAST;
                case Z -> Direction.NORTH;
            };
        }

        return Direction.UP;
    }

    private static float yawForDirection(Direction direction)
    {
        return switch (direction)
        {
            case SOUTH -> 180.0F;
            case EAST -> 90.0F;
            case NORTH -> 0.0F;
            case WEST -> -90.0F;
            default -> 0.0F;
        };
    }

    private void switchToBestTool(LocalPlayer player, BlockState state)
    {
        int best = -1;
        float bestSpeed = -1.0F;

        for (int i = 0; i < 9; i++)
        {
            ItemStack stack = player.getInventory().getItem(i);

            if (stack.isEmpty() || stack.isCorrectToolForDrops(state) == false)
            {
                continue;
            }

            float speed = stack.getDestroySpeed(state);

            if (speed > bestSpeed)
            {
                bestSpeed = speed;
                best = i;
            }
        }

        if (best >= 0)
        {
            FarmHotbarSupply.selectSlotNow(player, best);
        }
    }

    public void requestStop(String reason)
    {
        if (this.finished == false)
        {
            this.stopReason = reason;
        }
    }

    public void finish(String reason)
    {
        if (this.finished)
        {
            return;
        }

        this.finished = true;
        this.stopReason = reason == null ? this.stopReason : reason;

        LocalPlayer player = Minecraft.getInstance().player;
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && minecraft.gameMode != null)
        {
            try
            {
                SelfActionGuard.runOwned("areaFill", () -> minecraft.gameMode.stopDestroyBlock());
            }
            catch (Throwable ignored)
            {
            }
        }

        MultiPlayerGameModeHolder.release(player);
        AreaFill.onTaskFinished(this);
    }

    public List<BlockPos> renderPositions(LocalPlayer player, int max)
    {
        List<BlockPos> out = new ArrayList<>();

        for (int i = 0; i < this.cells.size() && out.size() < max; i++)
        {
            if (this.done.get(i) == false)
            {
                out.add(this.cells.get(i));
            }
        }

        return out;
    }

    /** 小工具：避免把 FarmHotbarSupply 的收账散落在任务里。 */
    private static final class MultiPlayerGameModeHolder
    {
        private static void release(LocalPlayer player)
        {
            Minecraft minecraft = Minecraft.getInstance();

            if (player != null && minecraft != null && minecraft.gameMode != null)
            {
                FarmHotbarSupply.releaseNoTarget(player, minecraft.gameMode, AREA_FILL_OWNER);
            }
        }
    }
}
