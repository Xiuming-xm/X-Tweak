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

public final class PbBlockFinder
{
    public record Placement(BlockPos pistonPos, Direction pistonFacing, BlockPos leverPos,
            Direction leverAttachDir, boolean needPlacePiston, boolean needPlaceLever, boolean needPowerLever,
            BlockPos supportPos, boolean needPlaceSupport, Block supportBlock)
    {
    }

    private record SupportSpot(BlockPos supportPos, LeverSpot lever)
    {
    }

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

    public record LeverSpot(BlockPos pos, Direction attachDir)
    {
    }

    private static String cachedWhitelistText;
    private static Set<Block> cachedWhitelist;

    private PbBlockFinder()
    {
    }


    public static boolean isWhitelisted(BlockState state)
    {
        return state != null && isWhitelisted(state.getBlock());
    }

    public static boolean isWhitelisted(Block block)
    {
        return block != null && whitelist().contains(block);
    }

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

    public static boolean isInReach(LocalPlayer player, BlockPos pos)
    {
        return player != null && pos != null && player.isWithinBlockInteractionRange(pos, 1.0D);
    }

    private static boolean canInteract(LocalPlayer player, BlockPos pos)
    {
        return isInReach(player, pos);
    }

    public static boolean canPistonHeadMoveInto(Level level, BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);

        return state.isAir() || state.canBeReplaced();
    }

    public static String checkPistonPushChain(Level level, BlockPos headPos, Direction pushDir, BlockPos targetPos)
    {
        if (level instanceof net.minecraft.client.multiplayer.ClientLevel clientLevel)
        {
            return PbPistonPushCheck.checkPushable(clientLevel, headPos, pushDir, targetPos);
        }

        return canPistonHeadMoveInto(level, headPos) ? null : "活塞头前方不是空气";
    }

    public static boolean isSupportSturdyForLever(Level level, BlockPos supportPos, Direction face)
    {
        BlockState state = level.getBlockState(supportPos);

        if (state.is(Blocks.PISTON))
        {
            state = state.setValue(PistonBaseBlock.EXTENDED, true);
        }

        return state.isFaceSturdy(level, supportPos, face);
    }

    public static boolean isLeverAttachedToPiston(LeverSpot spot, BlockPos pistonPos)
    {
        return spot != null && spot.pos().relative(spot.attachDir()).equals(pistonPos);
    }

    public static boolean isLeverAttachedToPiston(BlockPos leverPos, Direction attachDir, BlockPos pistonPos)
    {
        return leverPos != null && attachDir != null && pistonPos != null
                && leverPos.relative(attachDir).equals(pistonPos);
    }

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


    public static Search findPlacement(Level level, LocalPlayer player, BlockPos target,
            Set<BlockPos> failedPistonSlots, PbSignalSource signalSource, List<Block> fastSupportBlocks)
    {
        if (level == null || target == null)
        {
            return Search.fail("世界或目标为空");
        }

        List<Direction> dirs = sortedDirections(level, player, target);

        for (Direction face : dirs)
        {
            BlockPos pistonPos = target.relative(face);
            BlockState state = level.getBlockState(pistonPos);

            if (state.is(Blocks.PISTON) == false)
            {
                continue;
            }

            Direction facing = state.getValue(PistonBaseBlock.FACING);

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
                if (extend == face.getOpposite())
                {
                    continue;
                }

                BlockPos headPos = pistonSlot.relative(extend);

                if (playerIntersects(player, headPos))
                {
                    continue;
                }

                if (checkPistonPushChain(level, headPos, extend, target) != null)
                {
                    continue;
                }

                if (canInteract(player, headPos) == false)
                {
                    continue;
                }

                sawUsablePiston = true;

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

                BlockPos attachBlock = spot.pos().relative(spot.attachDir());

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
    private record FastSupportSpot(BlockPos leverPos, BlockPos supportPos, Direction attachDir, Block supportBlock)
    {
    }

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
    public static LeverSpot findLeverSpotFor(Level level, LocalPlayer player, BlockPos target,
            BlockPos pistonPos, Direction pistonFacing)
    {
        return findLeverSpot(level, target, pistonPos, pistonFacing, sortedDirections(level, player, target));
    }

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

            if (level.getBlockState(supportPos).isFaceSturdy(level, supportPos, dir) == false)
            {
                continue;
            }

            return new LeverSpot(leverSlot, dir.getOpposite());
        }

        return null;
    }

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

    private static LocalPlayer minecraftPlayer()
    {
        var minecraft = net.minecraft.client.Minecraft.getInstance();

        return minecraft == null ? null : minecraft.player;
    }

    private static boolean isPowered(Level level, BlockPos pos)
    {
        return level.hasNeighborSignal(pos);
    }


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

    public static int countInOffhand(LocalPlayer player, Item item)
    {
        if (player == null || item == null)
        {
            return 0;
        }

        ItemStack stack = player.getInventory().getItem(Inventory.SLOT_OFFHAND);

        return stack.isEmpty() == false && stack.is(item) ? stack.getCount() : 0;
    }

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
