package ink.xiuming.xtweak.feature.piston;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 「活塞强制破坏」的<b>目标判定 + 放置方案搜索</b>。
 *
 * <h2>1. 什么方块能破</h2>
 *
 * <ul>
 *   <li>方块 id 在配置的白名单里（默认三项：基岩、末地传送门框架、强化深板岩）；</li>
 *   <li>至少有一个相邻空气面 —— 活塞头要能朝着空气伸出来，否则活塞根本动不了；</li>
 *   <li>在玩家的方块交互距离内（用与服务端同一个谓词，避免发出去被丢弃）。</li>
 * </ul>
 *
 * <h2>2. 放置方案是什么</h2>
 *
 * <p>破一格方块需要三样东西：</p>
 * <ol>
 *   <li><b>活塞</b>：贴在目标旁边，活塞头朝<b>空气</b>（能正常伸出）。它的位置必须与目标相邻，
 *       且伸出的那一格是空气、没有玩家站着；</li>
 *   <li><b>拉杆</b>：能把这台活塞充能（优先附着在目标方块上 —— 目标充能后会带动活塞；
 *       其次附着在活塞侧面）。拉杆不能放在活塞头伸出的那一格上；</li>
 *   <li>三者都要在交互距离内。</li>
 * </ol>
 *
 * <p>本类只做「算方案」，<b>不发包、不改世界</b>：输入目标 + 世界状态，输出一个
 * {@link Placement}（或失败原因）。真正的放置时序在 {@link PbBreaker} 的状态机里。</p>
 *
 * <h2>3. 复用已有的装置</h2>
 *
 * <p>如果目标旁边已经有一台「头朝空气」的活塞，就直接复用（不重复放活塞）；如果它旁边
 * 已经有拉杆，也直接复用（开着就用、关着就由状态机打开）。只有找不到时才规划新放置。
 * 这样玩家手动搭好的装置也能被识别，不会白费方块。</p>
 *
 * <h2>4. 为什么搜索顺序按「离玩家近」排</h2>
 *
 * <p>同样的目标往往有多个面可以放活塞。先试离玩家近的面，放置距离更短、被服务端拒绝的
 * 概率更低，也让「玩家站在某个位置上」这种阻挡尽早暴露出来。</p>
 */
public final class PbBlockFinder
{
    /**
     * 一个完整的放置方案。
     *
     * @param pistonPos      活塞所在格（要放活塞 / 已存在的活塞）
     * @param pistonFacing   活塞的 FACING（活塞头要朝这个方向伸出；初始装置里它指向空气）
     * @param leverPos       拉杆所在格
     * @param leverAttachDir 从拉杆格指向「它附着的方块」的方向（放置拉杆时决定点击面）
     * @param needPlacePiston 是否需要新放活塞（false = 复用已有的活塞）
     * @param needPlaceLever  是否需要新放拉杆（false = 复用已有的拉杆）
     * @param needPowerLever  是否需要把拉杆打开（新放的拉杆默认是关的；已有的可能是关的）
     */
    public record Placement(BlockPos pistonPos, Direction pistonFacing, BlockPos leverPos,
            Direction leverAttachDir, boolean needPlacePiston, boolean needPlaceLever, boolean needPowerLever,
            BlockPos supportPos, boolean needPlaceSupport, Block supportBlock)
    {
    }

    /** 需要临时放一块支撑方块时：支撑位 + 贴它的拉杆位。 */
    private record SupportSpot(BlockPos supportPos, LeverSpot lever)
    {
    }

    /**
     * 搜索回复：成功时 {@link #placement} 非 null；失败时 {@link #failure} 是一句可以直接
     * 展示给玩家的原因。
     */
    public record Search(Placement placement, String failure)
    {
        public boolean success()
        {
            return this.placement != null;
        }

        private static Search ok(Placement placement)
        {
            return new Search(placement, null);
        }

        private static Search fail(String reason)
        {
            return new Search(null, reason);
        }
    }

    /** 一个「可以放拉杆的空格」+ 它要附着的方向。 */
    public record LeverSpot(BlockPos pos, Direction attachDir)
    {
    }

    /** 白名单解析缓存：配置字符串变了才重新解析（字符串比较，开销可忽略）。 */
    private static String cachedWhitelistText;
    private static Set<Block> cachedWhitelist;

    private PbBlockFinder()
    {
    }

    // ==================================================================
    // 一、白名单
    // ==================================================================

    /** 这个方块状态在白名单里吗。 */
    public static boolean isWhitelisted(BlockState state)
    {
        return state != null && isWhitelisted(state.getBlock());
    }

    /** 这个方块在白名单里吗。 */
    public static boolean isWhitelisted(Block block)
    {
        return block != null && whitelist().contains(block);
    }

    /**
     * 解析当前白名单配置。
     *
     * <p>格式：逗号分隔的方块 id（{@code minecraft:bedrock} 或简写 {@code bedrock}），
     * 也接受分号 / 空白分隔。解析失败或找不到的 id 只记一条一次性日志、不加入白名单
     * —— 配置写错最多是「那个方块破不了」，绝不能让状态机抛异常。</p>
     */
    public static Set<Block> whitelist()
    {
        String text = PbSharedConfig.WHITELIST.getStringValue();

        if (text == null)
        {
            text = "";
        }

        if (text.equals(cachedWhitelistText) && cachedWhitelist != null)
        {
            return cachedWhitelist;
        }

        Set<Block> out = new LinkedHashSet<>();

        for (String raw : text.split("[,;\\s]+"))
        {
            String token = raw.trim();

            if (token.isEmpty())
            {
                continue;
            }

            Identifier id;

            try
            {
                id = token.indexOf(':') >= 0
                        ? Identifier.tryParse(token)
                        : Identifier.fromNamespaceAndPath("minecraft", token);
            }
            catch (RuntimeException e)
            {
                id = null;
            }

            if (id == null || BuiltInRegistries.BLOCK.containsKey(id) == false)
            {
                XtweakLog.once("pistonForceBreak.whitelist.unknown." + token, "活塞强制破坏", "白名单",
                        "白名单里的方块 id [{}] 不存在，已忽略", token);

                continue;
            }

            out.add(BuiltInRegistries.BLOCK.getValue(id));
        }

        cachedWhitelistText = text;
        cachedWhitelist = out;

        return out;
    }

    // ==================================================================
    // 二、基础判定
    // ==================================================================

    /** 六个面里至少有一个是空气（活塞头要有地方伸出来）。 */
    public static boolean hasAdjacentAir(Level level, BlockPos pos)
    {
        for (Direction dir : Direction.values())
        {
            if (level.getBlockState(pos.relative(dir)).isAir())
            {
                return true;
            }
        }

        return false;
    }

    /** 玩家是否在方块交互距离内（与服务端 {@code handleUseItemOn} 同一个谓词）。 */
    public static boolean isInReach(LocalPlayer player, BlockPos pos)
    {
        return player != null && pos != null && player.isWithinBlockInteractionRange(pos, 1.0D);
    }

    /** 放置 / 点击候选格是否在玩家当前交互距离内（与服务端同一个谓词，实时计算、不缓存）。 */
    private static boolean canInteract(LocalPlayer player, BlockPos pos)
    {
        return isInReach(player, pos);
    }

    /** 活塞头伸出的目标格必须能被让出来（空气或可替换），否则第一次就伸不出去。 */
    public static boolean canPistonHeadMoveInto(Level level, BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);

        return state.isAir() || state.canBeReplaced();
    }

    /**
     * 活塞头推向 {@code headPos} 时，<b>整条推动链</b>是否真的能推动。
     *
     * <h2>为什么不能只看头格是不是空气</h2>
     *
     * <p>旧实现只用 {@link #canPistonHeadMoveInto}（头格空气即可）。在下界顶层破基岩时
     * 这个判定会放过大量「看起来有空气面、实际推不动」的位置：</p>
     *
     * <ul>
     *   <li>头格站着<b>下界岩</b>（可推），但它后面就是目标基岩（不可推）⇒ 整条链卡死；</li>
     *   <li>头格前面是一串下界岩、总数超过原版上限 12 ⇒ 推不动；</li>
     *   <li>即使推得动，也会把沿途的下界岩整条平移 ⇒ 把周围结构推得乱七八糟。</li>
     * </ul>
     *
     * <p>所以这里改调 {@link PbPistonPushCheck#checkPushable}：把整条链算清楚，
     * 只要链上有目标方块、有不可推动方块、或者链太长，就<b>不认为这个位置可用</b>。
     * 这样规划阶段就会换下一个面 / 下一个位置，而不是真去放一台推不动的活塞。</p>
     *
     * @param level     世界
     * @param headPos   活塞头要伸进去的那一格
     * @param pushDir   活塞伸出方向
     * @param targetPos 破块目标（绝不允许被推动）
     * @return {@code null} = 可用；否则是不可用的原因
     */
    public static String checkPistonPushChain(Level level, BlockPos headPos, Direction pushDir, BlockPos targetPos)
    {
        if (level instanceof net.minecraft.client.multiplayer.ClientLevel clientLevel)
        {
            return PbPistonPushCheck.checkPushable(clientLevel, headPos, pushDir, targetPos);
        }

        // 非客户端世界（理论上不会走到）：退回「只判头格」的旧行为。
        return canPistonHeadMoveInto(level, headPos) ? null : "活塞头前方不是空气";
    }

    /**
     * 评估「拉杆附着面的支撑」时必须按方块<b>完全伸出后的形状</b>算。
     *
     * <p>原版活塞 {@code EXTENDED=true} 时正面形状会缩短（那段让给活塞头），所以贴在活塞侧面/正面的
     * 拉杆在活塞伸出后会失去支撑掉落。候选评估阶段就把活塞视为 {@code EXTENDED=true}，
     * 不 sturdy 的一律判为不可用；这样侧面会被自动排除，也兼容其它会变形的方块。</p>
     */
    public static boolean isSupportSturdyForLever(Level level, BlockPos supportPos, Direction face)
    {
        BlockState state = level.getBlockState(supportPos);

        if (state.is(Blocks.PISTON))
        {
            state = state.setValue(PistonBaseBlock.EXTENDED, true);
        }

        return state.isFaceSturdy(level, supportPos, face);
    }

    /** 拉杆是否直接贴在活塞本体上（只有这种连接能保证给活塞充能）。 */
    public static boolean isLeverAttachedToPiston(LeverSpot spot, BlockPos pistonPos)
    {
        return spot != null && spot.pos().relative(spot.attachDir()).equals(pistonPos);
    }

    /** 按坐标/附着方向判断拉杆是否直接贴在活塞上（状态机放好后复核用）。 */
    public static boolean isLeverAttachedToPiston(BlockPos leverPos, Direction attachDir, BlockPos pistonPos)
    {
        return leverPos != null && attachDir != null && pistonPos != null
                && leverPos.relative(attachDir).equals(pistonPos);
    }

    /**
     * 用户口径的拉杆位置合法性：
     * <ol>
     *   <li>必须给活塞供能：附着方块是活塞本体，或与活塞直接相邻的红石导体；</li>
     *   <li>不能占活塞头目标格；</li>
     *   <li>附着方块也不能是活塞头目标格 / 伸出路径上的方块。</li>
     * </ol>
     */
    public static boolean isLeverPlacementValid(Level level, BlockPos leverPos, Direction attachDir,
            BlockPos pistonPos, Direction pistonFacing)
    {
        if (level == null || leverPos == null || attachDir == null || pistonPos == null || pistonFacing == null)
        {
            return false;
        }

        BlockPos headPos = pistonPos.relative(pistonFacing);

        if (leverPos.equals(headPos) || leverPos.equals(pistonPos))
        {
            return false;
        }

        int manhattan = Math.abs(leverPos.getX() - pistonPos.getX())
                + Math.abs(leverPos.getY() - pistonPos.getY())
                + Math.abs(leverPos.getZ() - pistonPos.getZ());

        if (manhattan != 1)
        {
            return false;
        }

        BlockPos supportPos = leverPos.relative(attachDir);

        // 贴在活塞本体上不行：活塞伸出后侧面/正面会缩短，拉杆会掉。
        if (supportPos.equals(pistonPos) || supportPos.equals(headPos))
        {
            return false;
        }

        if (level.getBlockState(supportPos).is(Blocks.PISTON))
        {
            return false;
        }

        return isSupportSturdyForLever(level, supportPos, attachDir.getOpposite());
    }
    /** 从拉杆方块状态反推「拉杆格 → 附着方块」的方向。 */
    public static Direction leverAttachDirection(Level level, BlockPos leverPos)
    {
        BlockState state = level.getBlockState(leverPos);

        if (state.is(Blocks.LEVER) == false)
        {
            return null;
        }

        return switch (state.getValue(LeverBlock.FACE))
        {
            case FLOOR -> Direction.DOWN;
            case CEILING -> Direction.UP;
            case WALL -> state.getValue(LeverBlock.FACING).getOpposite();
        };
    }

    /** 玩家身体是否占着这一格（占着的话活塞放不下去 / 头伸不出来）。 */
    public static boolean playerIntersects(LocalPlayer player, BlockPos pos)
    {
        if (player == null || pos == null)
        {
            return false;
        }

        return player.getBoundingBox().intersects(new AABB(
                pos.getX(), pos.getY(), pos.getZ(),
                pos.getX() + 1.0D, pos.getY() + 1.0D, pos.getZ() + 1.0D));
    }

    // ==================================================================
    // 三、放置方案搜索
    // ==================================================================

    /**
     * 给目标方块找一个可用的装置方案。
     *
     * @param level             客户端世界
     * @param player            本地玩家（用来判断阻挡与距离排序）
     * @param target            要破的目标方块
     * @param failedPistonSlots 之前放活塞失败过的格子（本次搜索跳过它们，避免在同一个被挡的
     *                          位置反复失败）
     */
    public static Search findPlacement(Level level, LocalPlayer player, BlockPos target,
            Set<BlockPos> failedPistonSlots, PbSignalSource signalSource, List<Block> fastSupportBlocks)
    {
        if (level == null || target == null)
        {
            return Search.fail("世界或目标为空");
        }

        List<Direction> dirs = sortedDirections(level, player, target);

        // ---- 1) 复用目标旁边已有的、能正常伸出的活塞 ----
        for (Direction face : dirs)
        {
            BlockPos pistonPos = target.relative(face);
            BlockState state = level.getBlockState(pistonPos);

            if (state.is(Blocks.PISTON) == false)
            {
                continue;
            }

            Direction facing = state.getValue(PistonBaseBlock.FACING);

            // 活塞头要伸进空气才动得了。头正对着目标时，那一格是目标方块（不是空气），
            // 下面这一条会自然把它排除；头朝其它方向、且目标一侧不变时就是可复用的。
            if (canPistonHeadMoveInto(level, pistonPos.relative(facing)) == false)
            {
                continue;
            }

            if (canInteract(player, pistonPos) == false)
            {
                continue;
            }

            if (fastSupportBlocks.isEmpty() == false)
            {
                FastSupportSpot fast = findFastSupportSpot(level, player, target, pistonPos, facing, dirs, fastSupportBlocks);

                if (fast != null)
                {
                    return Search.ok(new Placement(pistonPos, facing, fast.leverPos(), fast.attachDir(),
                            false, true, true, fast.supportPos(), true, fast.supportBlock()));
                }
            }

            LeverSpot existing = findExistingLever(level, target, pistonPos);

            if (signalSource == PbSignalSource.LEVER && existing != null
                    && isLeverPlacementValid(level, existing.pos(), existing.attachDir(), pistonPos, facing)
                    && canInteract(player, existing.pos()))
            {
                boolean powered = level.getBlockState(existing.pos()).getValue(LeverBlock.POWERED);

                return Search.ok(new Placement(pistonPos, facing, existing.pos(), existing.attachDir(),
                        false, false, powered == false, null, false, null));
            }

            LeverSpot spot = findLeverSpot(level, target, pistonPos, facing, dirs);

            if (spot != null)
            {
                return Search.ok(new Placement(pistonPos, facing, spot.pos(), spot.attachDir(),
                        false, true, true, null, false, null));
            }
        }

        // ---- 2) 新放一台活塞 ----
        boolean sawNonLeverPower = false;
        boolean sawUsablePiston = false;

        for (Direction face : dirs)
        {
            BlockPos pistonSlot = target.relative(face);

            if (failedPistonSlots != null && failedPistonSlots.contains(pistonSlot))
            {
                continue;
            }

            if (level.getBlockState(pistonSlot).isAir() == false)
            {
                continue;
            }

            if (canInteract(player, pistonSlot) == false)
            {
                continue;
            }

            if (playerIntersects(player, pistonSlot))
            {
                continue;
            }

            for (Direction extend : dirs)
            {
                // 头朝目标 ⇒ 被目标挡住，伸不出去。
                if (extend == face.getOpposite())
                {
                    continue;
                }

                BlockPos headPos = pistonSlot.relative(extend);

                if (playerIntersects(player, headPos))
                {
                    continue;
                }

                // 整条推动链必须真的推得动（不是只看头格空气）：
                // 否则「头格是下界岩、后面是基岩」或「链超 12 格」都会让活塞推不出来，
                // 白放一台机器还顺手把周围方块推乱。
                if (checkPistonPushChain(level, headPos, extend, target) != null)
                {
                    continue;
                }

                if (canInteract(player, headPos) == false)
                {
                    continue;
                }

                sawUsablePiston = true;

                // 有现成拉杆能给它充能就直接复用。
                if (fastSupportBlocks.isEmpty() == false)
                {
                    FastSupportSpot fast = findFastSupportSpot(level, player, target, pistonSlot, extend, dirs, fastSupportBlocks);

                    if (fast != null)
                    {
                        return Search.ok(new Placement(pistonSlot, extend, fast.leverPos(), fast.attachDir(),
                                true, true, true, fast.supportPos(), true, fast.supportBlock()));
                    }
                }

                LeverSpot existing = findExistingLever(level, target, pistonSlot);

                if (signalSource == PbSignalSource.LEVER && existing != null
                        && isLeverPlacementValid(level, existing.pos(), existing.attachDir(), pistonSlot, extend)
                        && canInteract(player, existing.pos()))
                {
                    boolean powered = level.getBlockState(existing.pos()).getValue(LeverBlock.POWERED);

                    return Search.ok(new Placement(pistonSlot, extend, existing.pos(), existing.attachDir(),
                            true, false, powered == false, null, false, null));
                }

                LeverSpot spot = findLeverSpot(level, target, pistonSlot, extend, dirs);

                if (spot == null)
                {
                    continue;
                }

                if (canInteract(player, spot.pos()) == false
                        || canInteract(player, spot.pos().relative(spot.attachDir())) == false)
                {
                    continue;
                }

                // 附着方块已被红石粉 / 中继器 / 按钮等非拉杆源充能 ⇒ 这条充能路我们切不断，
                // 跳过这个位置（放上去也破不了，只会白费方块）。
                BlockPos attachBlock = spot.pos().relative(spot.attachDir());

                // 附着方块旁边的拉杆已经能充能它 ⇒ 直接复用那根拉杆（可能是斜向的）。
                BlockPos reuse = findLeverPowering(level, attachBlock);

                if (signalSource == PbSignalSource.LEVER && reuse != null && canInteract(player, reuse)
                        && isLeverPlacementValid(level, reuse, leverAttachDirection(level, reuse), pistonSlot, extend))
                {
                    boolean powered = level.getBlockState(reuse).getValue(LeverBlock.POWERED);

                    return Search.ok(new Placement(pistonSlot, extend, reuse, Direction.UP,
                            true, false, powered == false, null, false, null));
                }

                if (isPowered(level, attachBlock))
                {
                    sawNonLeverPower = true;

                    continue;
                }

                return Search.ok(new Placement(pistonSlot, extend, spot.pos(), spot.attachDir(),
                        true, true, true, null, false, null));
            }
        }

        String signalName = signalSource == PbSignalSource.TORCH ? "红石火把" : "拉杆";

        if (sawNonLeverPower)
        {
            return Search.fail(signalSource == PbSignalSource.TORCH
                    ? "位置已被其它红石源充能，红石火把模式无法切断，已跳过"
                    : "位置被红石充能，无法破（只能用拉杆充能）");
        }

        if (sawUsablePiston)
        {
            return Search.fail("找不到可用的" + signalName
                    + "位置（活塞相邻格需要可放置" + signalName + "的支撑面）");
        }

        return Search.fail("空间不足：找不到能放下「活塞 + " + signalName + "」的位置");
    }

    /**
     * 找「临时支撑方块」的位置：支撑格必须是空气/可替换、与活塞正交相邻（才能给活塞充能）、
     * 不在活塞头路径上；再在它旁边找一个不占活塞/活塞头的拉杆格。
     */
    private static SupportSpot findSupportSpot(Level level, LocalPlayer player, BlockPos target,
            BlockPos pistonPos, Direction pistonFacing, List<Direction> dirs)
    {
        BlockPos headPos = pistonPos.relative(pistonFacing);
        List<BlockPos> candidates = new ArrayList<>();

        for (Direction dir : dirs)
        {
            BlockPos pos = pistonPos.relative(dir);

            if (pos.equals(headPos) || pos.equals(target) || pos.equals(pistonPos))
            {
                continue;
            }

            candidates.add(pos);
        }

        for (Direction dir : dirs)
        {
            BlockPos pos = target.relative(dir);

            if (pos.equals(headPos) || pos.equals(pistonPos) || pos.equals(target))
            {
                continue;
            }

            int manhattan = Math.abs(pos.getX() - pistonPos.getX())
                    + Math.abs(pos.getY() - pistonPos.getY())
                    + Math.abs(pos.getZ() - pistonPos.getZ());

            if (manhattan == 1 && candidates.contains(pos) == false)
            {
                candidates.add(pos);
            }
        }

        for (BlockPos supportPos : candidates)
        {
            BlockState state = level.getBlockState(supportPos);

            if ((state.isAir() || state.canBeReplaced()) == false)
            {
                continue;
            }

            if (playerIntersects(player, supportPos) || canInteract(player, supportPos) == false)
            {
                continue;
            }

            for (Direction dir : dirs)
            {
                BlockPos leverSlot = supportPos.relative(dir);

                if (leverSlot.equals(pistonPos) || leverSlot.equals(headPos) || leverSlot.equals(supportPos))
                {
                    continue;
                }

                if (isFreeLeverSlot(level, leverSlot, pistonPos, headPos) == false)
                {
                    continue;
                }

                if (canInteract(player, leverSlot) == false)
                {
                    continue;
                }

                return new SupportSpot(supportPos, new LeverSpot(leverSlot, dir.getOpposite()));
            }
        }

        return null;
    }
    /** 规划失败时列出「目标旁边的活塞候选 + 每个候选的拉杆候选」，便于定位几何问题。 */
    public static String describeLeverCandidates(Level level, LocalPlayer player, BlockPos target)
    {
        List<Direction> dirs = sortedDirections(level, player, target);
        StringBuilder builder = new StringBuilder();
        int shown = 0;

        for (Direction face : dirs)
        {
            BlockPos pistonPos = target.relative(face);

            if (level.getBlockState(pistonPos).isAir() == false)
            {
                continue;
            }

            for (Direction extend : dirs)
            {
                if (extend == face.getOpposite())
                {
                    continue;
                }

                BlockPos headPos = pistonPos.relative(extend);

                // 同样要求整条推动链推得动（见 checkPistonPushChain 的说明）。
                if (checkPistonPushChain(level, headPos, extend, target) != null)
                {
                    continue;
                }

                LeverSpot spot = findLeverSpot(level, target, pistonPos, extend, dirs);

                if (spot == null)
                {
                    continue;
                }

                BlockPos supportPos = spot.pos().relative(spot.attachDir());

                if (builder.length() > 0)
                {
                    builder.append(" ｜ ");
                }

                builder.append('{').append(pistonPos.toShortString())
                        .append(" head=").append(headPos.toShortString())
                        .append(" lever=").append(spot.pos().toShortString())
                        .append(" attach=").append(spot.attachDir())
                        .append(" support=").append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(
                                level.getBlockState(supportPos).getBlock()))
                        .append('}');

                if (++shown >= 3)
                {
                    return builder.toString();
                }
            }
        }

        return builder.length() == 0 ? "无可用候选" : builder.toString();
    }
    /** 规划失败的几何诊断：逐方向列出方块 id，方便一眼看出是空间/支撑问题。 */
    public static String describeSurroundings(Level level, BlockPos target)
    {
        StringBuilder builder = new StringBuilder();

        for (Direction dir : Direction.values())
        {
            BlockPos pos = target.relative(dir);

            if (builder.length() > 0)
            {
                builder.append("; ");
            }

            builder.append(dir.getName()).append('=').append(pos.toShortString()).append(':')
                    .append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(
                            level.getBlockState(pos).getBlock()));
        }

        return builder.toString();
    }
    /** 六个方向按「离玩家距离」从近到远排序（玩家为空时按原顺序）。 */
    private static List<Direction> sortedDirections(Level level, LocalPlayer player, BlockPos target)
    {
        List<Direction> dirs = new ArrayList<>(List.of(Direction.values()));

        if (player == null)
        {
            return dirs;
        }

        Vec3 eye = player.getEyePosition();
        dirs.sort(Comparator.comparingDouble(dir -> eye.distanceToSqr(Vec3.atCenterOf(target.relative(dir)))));

        return dirs;
    }

    /**
     * 已有的、能给这台活塞充能的拉杆：先找贴着活塞的，再找贴着目标的。
     *
     * <p>返回的 {@code attachDir} 只在「复用拉杆、不需要放置」时没有意义，
     * 这里给一个占位值 {@link Direction#UP}，调用方不要拿它去点击。</p>
     */
    private static LeverSpot findExistingLever(Level level, BlockPos target, BlockPos pistonPos)
    {
        for (Direction dir : Direction.values())
        {
            BlockPos leverPos = pistonPos.relative(dir);

            if (level.getBlockState(leverPos).is(Blocks.LEVER))
            {
                return new LeverSpot(leverPos, Direction.UP);
            }
        }

        for (Direction dir : Direction.values())
        {
            BlockPos leverPos = target.relative(dir);

            if (level.getBlockState(leverPos).is(Blocks.LEVER))
            {
                return new LeverSpot(leverPos, Direction.UP);
            }
        }

        return null;
    }

    /** 某个方块旁边有没有拉杆（用来发现「斜向 / 非贴活塞」的充能拉杆）。 */
    private static BlockPos findLeverPowering(Level level, BlockPos blockPos)
    {
        for (Direction dir : Direction.values())
        {
            BlockPos leverPos = blockPos.relative(dir);

            if (level.getBlockState(leverPos).is(Blocks.LEVER))
            {
                return leverPos;
            }
        }

        return null;
    }

    /**
     * 给拉杆找一个可以放的空格。
     *
     * <h2>为什么优先级要按「方块会不会动」来排</h2>
     *
     * <p>拉杆必须附着在一个<b>稳定的方块</b>上。活塞虽然也是实心方块，但它在流程里会
     * 伸出 / 被挖掉 / 被替换：拉杆一旦贴在活塞（尤其是活塞头要伸出的那一面）上，
     * 通电瞬间就可能失去支撑而掉落，接着活塞没伸出去 —— 整个无头活塞时序直接失败。</p>
     *
     * <p>所以顺序是：</p>
     * <ol>
     *   <li><b>贴着目标方块</b>（目标离活塞最近、流程中在「拉电」那一刻之前不会被移动）；</li>
     *   <li><b>活塞周围的地面 / 独立方块</b> —— 和活塞直接相邻，给活塞供电最可靠；</li>
     *   <li><b>目标其它邻居</b> —— 稍远一点、但仍是不动的方块；</li>
     *   <li>平层场景：目标水平邻居的顶面（站在一层基岩上往下破时常见）；</li>
     *   <li>实在没地方，才允许贴在活塞上，而且<b>只允许背面</b>（绝不放在活塞头要伸出的方向）。</li>
     * </ol>
     *
     * <p>另外永远避开活塞头要伸出去的那一格（拉杆挡在那里活塞就伸不出来）。</p>
     */
    /**
     * 找拉杆位置（用户口径）：拉杆本身就是红石电源，只要它与活塞<b>正交相邻</b>就能直接充能，
     * 不需要支撑方块导电、也不需要支撑方块与活塞相邻。
     *
     * <p>约束只剩：<br>
     * - 拉杆格是空气、不占玩家、不是活塞头目标格；<br>
     * - 拉杆格与活塞正交相邻（6 个方向之一）；<br>
     * - 该格能找到一个 sturdy 的附着面（支撑方块任意稳定方块即可）；<br>
     * - 不把拉杆贴在活塞本体上（活塞伸出后侧面/正面会缩短，拉杆会掉）；<br>
     * - 附着方块不能是活塞头目标格/伸出路径。<br>
     * 优先级：FLOOR（下方实心）→ CEILING（上方实心）→ WALL，最后按方向顺序。</p>
     */
    private static LeverSpot findLeverSpot(Level level, BlockPos target, BlockPos pistonPos,
            Direction pistonFacing, List<Direction> dirs)
    {
        BlockPos headPos = pistonPos.relative(pistonFacing);

        Direction[] attachOrder = {
                Direction.DOWN, Direction.UP,
                Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
        };

        for (Direction leverDir : dirs)
        {
            BlockPos leverPos = pistonPos.relative(leverDir);

            if (leverPos.equals(headPos) || leverPos.equals(target) || leverPos.equals(pistonPos))
            {
                continue;
            }

            if (level.getBlockState(leverPos).isAir() == false)
            {
                continue;
            }

            if (playerIntersects(minecraftPlayer(), leverPos))
            {
                continue;
            }

            for (Direction attachDir : attachOrder)
            {
                BlockPos supportPos = leverPos.relative(attachDir);

                if (supportPos.equals(pistonPos) || supportPos.equals(headPos))
                {
                    continue;
                }

                if (level.getBlockState(supportPos).is(Blocks.PISTON))
                {
                    continue;
                }

                if (isSupportSturdyForLever(level, supportPos, attachDir.getOpposite()) == false)
                {
                    continue;
                }

                return new LeverSpot(leverPos, attachDir);
            }
        }

        return null;
    }
    /** 粘液块方案：拉杆格 L + 粘液块 S(L 的相邻空气格) + 拉杆贴 S 的方向。 */
    private record FastSupportSpot(BlockPos leverPos, BlockPos supportPos, Direction attachDir, Block supportBlock)
    {
    }

    /**
     * 找「粘液块支撑」：先找活塞正交相邻的拉杆格 L（空气、不在头路径），
     * 再在 L 的相邻格里找可放粘液块且能点击放置的 S。
     */
    private static FastSupportSpot findFastSupportSpot(Level level, LocalPlayer player, BlockPos target,
            BlockPos pistonPos, Direction pistonFacing, List<Direction> dirs, List<Block> supportBlocks)
    {
        BlockPos headPos = pistonPos.relative(pistonFacing);

        for (Direction leverDir : dirs)
        {
            BlockPos leverPos = pistonPos.relative(leverDir);

            if (leverPos.equals(headPos) || leverPos.equals(target) || leverPos.equals(pistonPos))
            {
                continue;
            }

            if (level.getBlockState(leverPos).isAir() == false) continue;
            if (playerIntersects(player, leverPos) || canInteract(player, leverPos) == false) continue;

            for (Direction supportDir : dirs)
            {
                BlockPos supportPos = leverPos.relative(supportDir);

                if (supportPos.equals(pistonPos) || supportPos.equals(headPos)
                        || supportPos.equals(target) || supportPos.equals(leverPos))
                {
                    continue;
                }

                BlockState state = level.getBlockState(supportPos);

                if ((state.isAir() || state.canBeReplaced()) == false) continue;
                if (state.is(Blocks.PISTON)) continue;
                if (playerIntersects(player, supportPos) || canInteract(player, supportPos) == false) continue;
                if (findSupportClickDirection(level, supportPos, leverPos) == null) continue;

                for (Block block : supportBlocks)
                {
                    Item item = block.asItem();

                    // 整个背包都算：状态机会在放置前自动从主背包把材料换到快捷栏
                    // （PbBreakSession.ensureMaterialInHand）。旧实现只认快捷栏，于是
                    // 「粘液块放在背包里」时加速模式会被静默判成「没料」。
                    if (countInInventory(player, item) < 1)
                    {
                        continue;
                    }

                    return new FastSupportSpot(leverPos, supportPos, supportDir, block);
                }
            }
        }

        return null;
    }

    /** 给粘液块找一个可点击的 sturdy 邻居；返回从支撑位指向该邻居的方向。 */
    public static Direction findSupportClickDirection(Level level, BlockPos supportPos, BlockPos avoidPos)
    {
        for (Direction dir : Direction.values())
        {
            BlockPos neighbor = supportPos.relative(dir);

            if (neighbor.equals(avoidPos)) continue;

            BlockState state = level.getBlockState(neighbor);

            if (state.isAir()) continue;

            if (state.isFaceSturdy(level, neighbor, dir.getOpposite()))
            {
                return dir;
            }
        }

        return null;
    }
    /** 解析「附着方块白名单」：无效 id 忽略，保持列表顺序。 */
    public static List<Block> configuredSupportBlocks()
    {
        List<Block> out = new ArrayList<>();

        for (String token : PbSharedConfig.SUPPORT_BLOCKS.getStrings())
        {
            Identifier id = Identifier.tryParse(token);

            if (id == null || BuiltInRegistries.BLOCK.containsKey(id) == false)
            {
                continue;
            }

            out.add(BuiltInRegistries.BLOCK.getValue(id));
        }

        return out;
    }

    /** 白名单里是否有任意一种方块在快捷栏（放置必须从快捷栏）。 */
    public static boolean hasAnySupportBlockInHotbar(LocalPlayer player)
    {
        for (Block block : configuredSupportBlocks())
        {
            if (countInHotbar(player, block.asItem()) > 0)
            {
                return true;
            }
        }

        return false;
    }
    /** 白名单里是否有任意一种方块在玩家背包里（快捷栏/副手/主背包）。 */
    public static boolean hasAnySupportBlock(LocalPlayer player)
    {
        for (Block block : configuredSupportBlocks())
        {
            if (countInInventory(player, block.asItem()) > 0)
            {
                return true;
            }
        }

        return false;
    }
    /** 公开的拉杆/火把位置搜索入口（状态机读到活塞真实朝向时复用）。 */
    public static LeverSpot findLeverSpotFor(Level level, LocalPlayer player, BlockPos target,
            BlockPos pistonPos, Direction pistonFacing)
    {
        return findLeverSpot(level, target, pistonPos, pistonFacing, sortedDirections(level, player, target));
    }

    /**
     * 找「临时支撑方块」的位置：支撑格必须是空气/可替换、与活塞正交相邻（才能给活塞充能）、
     * 不在活塞头路径上；再在它旁边找一个不占活塞/活塞头的拉杆格。
     */
    private static LeverSpot findLeverOnSupport(Level level, BlockPos supportPos, BlockPos pistonPos,
            BlockPos headPos, List<Direction> dirs)
    {
        for (Direction dir : dirs)
        {
            BlockPos leverSlot = supportPos.relative(dir);

            if (isFreeLeverSlot(level, leverSlot, pistonPos, headPos) == false)
            {
                continue;
            }

            // 附着面（从支撑方块指向拉杆的这一面）必须是实心的，否则原版放不上去。
            if (level.getBlockState(supportPos).isFaceSturdy(level, supportPos, dir) == false)
            {
                continue;
            }

            return new LeverSpot(leverSlot, dir.getOpposite());
        }

        return null;
    }

    /** 拉杆格是否可用：空气、不占活塞 / 活塞头 / 玩家位置。 */
    private static boolean isFreeLeverSlot(Level level, BlockPos leverSlot, BlockPos pistonPos, BlockPos headPos)
    {
        if (leverSlot.equals(pistonPos) || leverSlot.equals(headPos))
        {
            return false;
        }

        if (playerIntersects(minecraftPlayer(), leverSlot))
        {
            return false;
        }

        return level.getBlockState(leverSlot).isAir();
    }

    /** 当前本地玩家（拉杆选位时判阻挡用；为空时按不阻挡处理）。 */
    private static LocalPlayer minecraftPlayer()
    {
        var minecraft = net.minecraft.client.Minecraft.getInstance();

        return minecraft == null ? null : minecraft.player;
    }

    /**
     * 这个方块是否已经被某个红石源充能（任意信号 > 0）。
     *
     * <p>用它来判断「我们放拉杆前，这一片是不是已经有别的红石源在供电」。有的话
     * 这条充能路我们切不断，无头活塞特性就不可靠 —— 直接跳过这个位置。</p>
     */
    private static boolean isPowered(Level level, BlockPos pos)
    {
        // hasNeighborSignal 就是原版活塞自己用来判断「要不要伸出」的那个谓词，
        // 语义最贴切：六个方向里任意一个给这个位置供了非零信号。
        return level.hasNeighborSignal(pos);
    }

    // ==================================================================
    // 四、材料统计
    // ==================================================================

    /** 快捷栏（0~8）里某种物品的总数。 */
    public static int countInHotbar(LocalPlayer player, Item item)
    {
        if (player == null || item == null)
        {
            return 0;
        }

        Inventory inventory = player.getInventory();
        int count = 0;

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.is(item))
            {
                count += stack.getCount();
            }
        }

        return count;
    }

    /** 主背包（9~35）里某种物品的总数。 */
    public static int countInMainInventory(LocalPlayer player, Item item)
    {
        if (player == null || item == null)
        {
            return 0;
        }

        Inventory inventory = player.getInventory();
        int count = 0;

        for (int i = Inventory.getSelectionSize(); i < 36; ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.is(item))
            {
                count += stack.getCount();
            }
        }

        return count;
    }

    /** 副手（槽 40）里某种物品的数量。 */
    public static int countInOffhand(LocalPlayer player, Item item)
    {
        if (player == null || item == null)
        {
            return 0;
        }

        ItemStack stack = player.getInventory().getItem(Inventory.SLOT_OFFHAND);

        return stack.isEmpty() == false && stack.is(item) ? stack.getCount() : 0;
    }

    /** 快捷栏 + 主背包 + 副手的总数。 */
    /** 快捷栏里第一块「普通可放置固体方块」的物品（临时支撑用；优先完整方块）。 */
    public static Item findPlaceableSupportItem(LocalPlayer player)
    {
        if (player == null)
        {
            return null;
        }

        Inventory inventory = player.getInventory();

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            Item item = supportItemOf(inventory.getItem(i));

            if (item != null)
            {
                return item;
            }
        }

        return null;
    }

    /** 背包里可放置固体方块的数量（含快捷栏/副手/主背包，材料预检用）。 */
    public static int countSupportItems(LocalPlayer player)
    {
        if (player == null)
        {
            return 0;
        }

        int count = 0;
        Inventory inventory = player.getInventory();

        for (int i = 0; i < inventory.getContainerSize(); ++i)
        {
            if (supportItemOf(inventory.getItem(i)) != null)
            {
                count += inventory.getItem(i).getCount();
            }
        }

        return count;
    }

    private static Item supportItemOf(ItemStack stack)
    {
        if (stack == null || stack.isEmpty() || (stack.getItem() instanceof BlockItem) == false)
        {
            return null;
        }

        BlockItem blockItem = (BlockItem) stack.getItem();
        BlockState state = blockItem.getBlock().defaultBlockState();

        return state.isSolid() ? stack.getItem() : null;
    }

    public static int countInInventory(LocalPlayer player, Item item)
    {
        return countInHotbar(player, item) + countInMainInventory(player, item) + countInOffhand(player, item);
    }
}
