package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;

import fi.dy.masa.malilib.event.TickHandler;
import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class PreciseSlabBreaking
{
    public static final String FEATURE_ID = "preciseSlabBreaking";

    private static final String FEATURE = "精确台阶破坏";

    private static final String ONCE_NO_SLAB = FEATURE_ID + ".noSlab";

    private static final String ONCE_NO_SHAPE = FEATURE_ID + ".noShape";

    private static final String ONCE_EATEN = FEATURE_ID + ".rightClickEaten";

    private static final Direction[] HORIZONTAL =
            { Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST };

    private enum Phase
    {
        IDLE,
        WAIT_BLOCK,
        PLACE,
        SETTLE
    }


    private static BlockPos targetPos;

    private static SlabType wantedHalf;

    private static Item restoreItem;

    private static Block originalBlock;

    private static ClientLevel recordedLevel;

    private static ResourceKey<Level> recordedDimension;

    private static int breakSelectedSlot = -1;

    private static int waitedTicks;

    private static Phase phase = Phase.IDLE;

    private static boolean tickHandlerInstalled;

    private PreciseSlabBreaking()
    {
    }


    public static void onDestroyStart(Minecraft minecraft, BlockPos pos, Direction direction)
    {
        if (SelfActionGuard.isOwned())
        {
            return;
        }

        if (minecraft == null || pos == null)
        {
            return;
        }

        if (XTweakConfigs.Features.PRECISE_SLAB_BREAKING.getBooleanValue() == false)
        {
            return;
        }

        if (isModifierHeld(minecraft, (ConfigEnums.ModifierKey)
                PersonalConfig.PreciseSlabBreaking.MODIFIER.getOptionListValue()) == false)
        {
            return;
        }

        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;

        if (level == null || player == null)
        {
            return;
        }

        BlockState state = level.getBlockState(pos);

        if ((state.getBlock() instanceof SlabBlock) == false
                || state.getValue(SlabBlock.TYPE) != SlabType.DOUBLE)
        {
            return;
        }

        HitResult hit = minecraft.hitResult;

        if (!(hit instanceof BlockHitResult blockHit))
        {
            return;
        }

        if (blockHit.getBlockPos().equals(pos) == false)
        {
            return;
        }

        SlabType want = wantedHalfFor(blockHit, pos);
        Item item = state.getBlock().asItem();

        if (item == null)
        {
            return;
        }

        if (targetPos != null && targetPos.equals(pos) == false)
        {
            XtweakLog.debug(FEATURE, "记录意图",
                    "上一次的补砖意图（{}）被新的破坏目标顶掉，已丢弃", targetPos.toShortString());
        }

        ensureTickHandler();

        targetPos = pos.immutable();
        wantedHalf = want;
        restoreItem = item;
        originalBlock = state.getBlock();
        recordedLevel = level;
        recordedDimension = level.dimension();
        breakSelectedSlot = player.getInventory().getSelectedSlot();
        waitedTicks = 0;
        phase = Phase.WAIT_BLOCK;

        XtweakLog.debug(FEATURE, "记录意图",
                "瞄到双半砖 {}（面 {}，命中 y 分数 {}），准备补 {}，物品 {}，原槽位 {}",
                pos.toShortString(), direction, hitFraction(blockHit, pos), want, item, breakSelectedSlot);
    }


    private static boolean isModifierHeld(Minecraft minecraft, ConfigEnums.ModifierKey modifier)
    {
        if (modifier == null || modifier == ConfigEnums.ModifierKey.NONE)
        {
            return true;
        }

        Window window = minecraft == null ? null : minecraft.getWindow();

        if (window == null)
        {
            return false;
        }

        if (modifier == ConfigEnums.ModifierKey.SHIFT)
        {
            return isEitherKeyDown(window, InputConstants.KEY_LSHIFT, InputConstants.KEY_RSHIFT);
        }

        if (modifier == ConfigEnums.ModifierKey.CONTROL)
        {
            return isEitherKeyDown(window, InputConstants.KEY_LCONTROL, InputConstants.KEY_RCONTROL);
        }

        if (modifier == ConfigEnums.ModifierKey.ALT)
        {
            return isEitherKeyDown(window, InputConstants.KEY_LALT, InputConstants.KEY_RALT);
        }

        return false;
    }

    private static boolean isEitherKeyDown(Window window, int keyA, int keyB)
    {
        try
        {
            return InputConstants.isKeyDown(window, keyA) || InputConstants.isKeyDown(window, keyB);
        }
        catch (Exception e)
        {
            return false;
        }
    }

    private static SlabType wantedHalfFor(BlockHitResult hit, BlockPos pos)
    {
        Direction face = hit.getDirection();
        boolean aimedLower;

        if (face == Direction.DOWN)
        {
            aimedLower = true;
        }
        else if (face == Direction.UP)
        {
            aimedLower = false;
        }
        else
        {
            aimedLower = hitFraction(hit, pos) < 0.5D;
        }

        return aimedLower ? SlabType.TOP : SlabType.BOTTOM;
    }

    private static double hitFraction(BlockHitResult hit, BlockPos pos)
    {
        return hit.getLocation().y - pos.getY();
    }


    public static void onClientTick(Minecraft minecraft)
    {
        if (phase == Phase.IDLE || targetPos == null)
        {
            return;
        }

        LocalPlayer player = minecraft == null ? null : minecraft.player;
        MultiPlayerGameMode gameMode = minecraft == null ? null : minecraft.gameMode;
        ClientLevel level = minecraft == null ? null : minecraft.level;

        if (XTweakConfigs.Features.PRECISE_SLAB_BREAKING.getBooleanValue() == false)
        {
            discard("功能已关闭");
            return;
        }

        if (player == null || gameMode == null || level == null)
        {
            discard(null);
            return;
        }

        if (level != recordedLevel
                || (recordedDimension != null && recordedDimension.equals(level.dimension()) == false))
        {
            discard("换世界或换维度");
            return;
        }

        if (player.isRemoved() || player.isDeadOrDying())
        {
            discard("玩家已死亡或已移除");
            return;
        }

        int timeout = PersonalConfig.PreciseSlabBreaking.TIMEOUT.getIntegerValue();
        ++waitedTicks;

        if (waitedTicks > timeout)
        {
            XtweakLog.once(FEATURE_ID + ".timeout", FEATURE, "补砖",
                    "等了 {} 刻还没等到方块消失，本次补砖已放弃（位置：{}）", timeout, targetPos.toShortString());
            discard(null);
            return;
        }

        BlockPos pos = targetPos;
        BlockState now = level.getBlockState(pos);

        if (now.getBlock() == originalBlock && now.getValue(SlabBlock.TYPE) == SlabType.DOUBLE)
        {
            return;
        }

        if (now.canBeReplaced() == false)
        {
            XtweakLog.once(FEATURE_ID + ".occupied", FEATURE, "补砖",
                    "位置 {} 已经被 {} 占用，本次补砖放弃", pos.toShortString(), now.getBlock());
            discard(null);
            return;
        }

        phase = Phase.PLACE;
        attemptPlace(gameMode, player, level, pos, timeout);
    }


    private static void attemptPlace(MultiPlayerGameMode gameMode, LocalPlayer player,
            ClientLevel level, BlockPos pos, int timeout)
    {
        Item item = restoreItem;

        if (item == null)
        {
            discard(null);
            return;
        }

        FarmHotbarSupply.setAllowBackpack(ink.xiuming.xtweak.feature.SupplySettings.backpackEnabled());
        int acquired = FarmHotbarSupply.acquireHotbar(player, gameMode, stack -> stack.is(item));

        if (acquired == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            return;
        }

        if (acquired == FarmHotbarSupply.RESULT_MISSING)
        {
            if (waitedTicks >= timeout)
            {
                XtweakLog.once(ONCE_NO_SLAB, FEATURE, "补砖",
                        "快捷栏里没有同类台阶，本次补砖已放弃（双半砖已被正常拆掉，掉落物留在世界里）");
                discard(null);
            }

            return;
        }

        try
        {
            ItemStack stack = player.getInventory().getSelectedItem();
            List<BlockHitResult> hits = chooseHits(level, player, stack, pos, wantedHalf);

            if (hits.isEmpty())
            {
                XtweakLog.once(ONCE_NO_SHAPE, FEATURE, "补砖",
                        "位置 {} 造不出任何合法右键形状（不在交互距离内，或目标格已不可替换），本次补砖放弃",
                        pos.toShortString());
                return;
            }

            boolean placedOk = false;

            for (int i = 0; i < hits.size(); ++i)
            {
                BlockHitResult hit = hits.get(i);

                if (PlacementPackets.isHitVecAcceptable(hit) == false)
                {
                    XtweakLog.warn(FEATURE, "补砖", "候选取舍：hitVec 不合法，跳过（{}）",
                            PlacementPackets.describe(level, hit));
                    continue;
                }

                BlockState before = level.getBlockState(pos);

                if (before.getBlock() instanceof SlabBlock)
                {
                    break;
                }

                if (before.canBeReplaced() == false)
                {
                    break;
                }

                PlacementPackets.useItemOnOwned(FEATURE_ID, gameMode, player, InteractionHand.MAIN_HAND, hit);

                BlockState after = level.getBlockState(pos);

                if (after.getBlock() instanceof SlabBlock && after.getValue(SlabBlock.TYPE) == wantedHalf)
                {
                    placedOk = true;

                    XtweakLog.debug(FEATURE, "补砖",
                            "已对 {} 补回 {}（物品 {}，{}，第 {} 个候选）",
                            pos.toShortString(), wantedHalf, item,
                            PlacementPackets.describe(level, hit), i + 1);

                    break;
                }

                XtweakLog.debug(FEATURE, "补砖",
                        "第 {} 个候选没成（{}，现在是 {}），换下一个",
                        i + 1, PlacementPackets.describe(level, hit), after.getBlock());
            }

            if (placedOk == false)
            {
                BlockState after = level.getBlockState(pos);

                XtweakLog.once(ONCE_EATEN, FEATURE, "补砖",
                        "所有候选右键都发出去了，但 {} 仍没有出现想要的半砖（现在是 {}）："
                                + "多半是目标格已被别的方块占住 / 服务端拒绝了这次放置，本次补砖放弃",
                        pos.toShortString(), after.getBlock());
            }
        }
        catch (RuntimeException e)
        {
            XtweakLog.warn(FEATURE, "补砖",
                    "useItemOn 抛异常（服务端可能拒绝了这次右键），本次补砖放弃: {}", e.toString());
        }
        finally
        {
            phase = Phase.SETTLE;

            if (PersonalConfig.PreciseSlabBreaking.RESTORE_TOOL.getBooleanValue())
            {
                FarmHotbarSupply.release(player, gameMode);
            }
            else if (FarmHotbarSupply.hasOpenLedger())
            {
                XtweakLog.debug(FEATURE, "收尾",
                        "子设置「完成后切回原工具」为关：保留补砖用的台阶在手上，不换回原工具");
            }

            discard(null);
        }
    }

    private static List<BlockHitResult> chooseHits(ClientLevel level, LocalPlayer player, ItemStack stack,
            BlockPos pos, SlabType want)
    {
        List<BlockHitResult> ok = new ArrayList<>(4);

        if (!(stack.getItem() instanceof BlockItem blockItem))
        {
            return ok;
        }

        Block block = blockItem.getBlock();

        for (BlockHitResult candidate : candidates(level, player, pos, want))
        {
            BlockPlaceContext context =
                    new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, candidate);

            if (context.getClickedPos().equals(pos) == false || context.canPlace() == false)
            {
                continue;
            }

            BlockState placed = block.getStateForPlacement(context);

            if (placed == null
                    || (placed.getBlock() instanceof SlabBlock) == false
                    || placed.getValue(SlabBlock.TYPE) != want)
            {
                continue;
            }

            ok.add(candidate);
        }

        return ok;
    }

    private static List<BlockHitResult> candidates(ClientLevel level, LocalPlayer player, BlockPos pos, SlabType want)
    {
        List<BlockHitResult> out = new ArrayList<>(8);

        if (want == SlabType.BOTTOM)
        {
            addVerticalCandidate(out, level, pos, Direction.UP);
            addSideCandidates(out, level, pos, 0.25D);
            addAirCandidate(out, level, player, pos, Direction.UP);
        }
        else
        {
            addVerticalCandidate(out, level, pos, Direction.DOWN);
            addSideCandidates(out, level, pos, 0.75D);
            addAirCandidate(out, level, player, pos, Direction.DOWN);
        }

        return out;
    }

    private static void addAirCandidate(List<BlockHitResult> out, ClientLevel level, LocalPlayer player,
            BlockPos pos, Direction face)
    {
        if (isAirPlaceable(level, player, pos) == false)
        {
            return;
        }

        out.add(PlacementPackets.atEmpty(pos, face));
    }

    private static boolean isAirPlaceable(ClientLevel level, LocalPlayer player, BlockPos pos)
    {
        if (level == null || player == null || pos == null)
        {
            return false;
        }

        if (level.getBlockState(pos).canBeReplaced() == false)
        {
            return false;
        }

        return player.isWithinBlockInteractionRange(pos, 1.0D);
    }

    private static void addVerticalCandidate(List<BlockHitResult> out, ClientLevel level, BlockPos pos,
            Direction dir)
    {
        BlockPos neighbour = pos.relative(dir.getOpposite());

        if (isUsableNeighbour(level, neighbour) == false)
        {
            return;
        }

        double y = dir == Direction.UP ? pos.getY() : pos.getY() + 1.0D;

        out.add(new BlockHitResult(new Vec3(pos.getX() + 0.5D, y, pos.getZ() + 0.5D), dir, neighbour, false));
    }

    private static void addSideCandidates(List<BlockHitResult> out, ClientLevel level, BlockPos pos,
            double fracY)
    {
        for (int rank = 0; rank <= 2; ++rank)
        {
            for (Direction dir : HORIZONTAL)
            {
                BlockPos neighbour = pos.relative(dir.getOpposite());

                if (isUsableNeighbour(level, neighbour) == false)
                {
                    continue;
                }

                if (rankOfNeighbour(level.getBlockState(neighbour)) != rank)
                {
                    continue;
                }

                double x = pos.getX() + 0.5D - dir.getStepX() * 0.5D;
                double z = pos.getZ() + 0.5D - dir.getStepZ() * 0.5D;

                out.add(new BlockHitResult(new Vec3(x, pos.getY() + fracY, z), dir, neighbour, false));
            }
        }
    }

    private static boolean isUsableNeighbour(ClientLevel level, BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);

        return state.canBeReplaced() == false && HarvestAutoSeed.isMature(state) == false;
    }

    private static int rankOfNeighbour(BlockState state)
    {
        Block block = state.getBlock();

        if (block == originalBlock)
        {
            return 0;
        }

        return block instanceof SlabBlock ? 1 : 2;
    }


    private static void ensureTickHandler()
    {
        if (tickHandlerInstalled)
        {
            return;
        }

        try
        {
            TickHandler.getInstance().registerClientTickHandler(PreciseSlabBreaking::onClientTick);
 tickHandlerInstalled = true;
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(FEATURE, "注册 tick",
                    "注册客户端 tick 回调失败，本功能不会生效: {}", throwable.toString());
        }
    }

    private static void discard(String reason)
    {
        if (reason != null && targetPos != null)
        {
            XtweakLog.debug(FEATURE, "清理状态", "放弃本次补砖（{}），位置 {}", reason, targetPos.toShortString());
        }

        targetPos = null;
        wantedHalf = null;
        restoreItem = null;
        originalBlock = null;
        recordedLevel = null;
        recordedDimension = null;
        breakSelectedSlot = -1;
        waitedTicks = 0;
        phase = Phase.IDLE;
    }


    public static boolean isPending()
    {
        return phase != Phase.IDLE && targetPos != null;
    }

    public static String phaseName()
    {
        return phase.name();
    }

    public static BlockPos pendingPos()
    {
        return targetPos;
    }

    public static SlabType pendingHalf()
    {
        return wantedHalf;
    }

    public static int waitedTicks()
    {
        return waitedTicks;
    }
}
