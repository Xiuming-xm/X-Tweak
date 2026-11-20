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

    private int verifyRounds;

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
                continue;
            }

            BlockState existing = level.getBlockState(pos);

            if (this.needsBreaking(existing)
                    && this.skipIfUnbreakable(player, level, pos, existing, cellIndex))
            {
                continue;
            }

            if (player.isWithinBlockInteractionRange(pos, 1.0D) == false)
            {
                continue;
            }

            this.paused = false;

            boolean desiredAir = target.isAir();

            if (target.matches(existing))
            {
                this.markDone(cellIndex);
                continue;
            }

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

            if (existing.isAir() == false)
            {
                this.beginBreak(pos, target, cellIndex);
                actions++;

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


    private static boolean isUnbreakable(ClientLevel level, BlockPos pos, BlockState state)
    {
        return state != null && state.getDestroySpeed(level, pos) < 0.0F;
    }

    private static boolean shouldSkipUnbreakable(LocalPlayer player, ClientLevel level, BlockPos pos, BlockState state)
    {
        if (player == null || level == null || state == null || state.isAir())
        {
            return false;
        }

        if (player.getAbilities().instabuild)
        {
            return false;
        }

        return isUnbreakable(level, pos, state);
    }

    private boolean needsBreaking(BlockState existing)
    {
        if (existing == null || existing.isAir())
        {
            return false;
        }

        return this.fillType == ConfigEnums.AreaFillFillType.REPLACE
                || this.mode == ConfigEnums.AreaFillMode.REPLACE;
    }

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
        FarmHotbarSupply.setAllowBackpack(ink.xiuming.xtweak.feature.SupplySettings.backpackEnabled());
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
