package ink.xiuming.xtweak.feature.areafill;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.feature.FarmHotbarSupply;
import ink.xiuming.xtweak.feature.PlacementPackets;
import ink.xiuming.xtweak.feature.SelfActionGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

            AreaFillBlockTarget target = this.targetFor(pos);

            if (target == null)
            {
                // 本遍不处理这一奇偶：留给下一遍，绝不能在 done 里标掉。
                continue;
            }

            if (player.isWithinBlockInteractionRange(pos, 1.0D) == false)
            {
                // 留给玩家走近后重新扫描；不在本 tick 计为完成。
                continue;
            }

            this.paused = false;

            BlockState existing = level.getBlockState(pos);
            boolean desiredAir = target.isAir();

            if (target.matches(existing))
            {
                this.markDone(cellIndex);
                continue;
            }

            if (this.fillType == ConfigEnums.AreaFillFillType.AIR_ONLY)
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
            if (existing.isAir() == false)
            {
                this.beginBreak(pos, target, cellIndex);
                actions++;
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

    private AreaFillBlockTarget targetFor(BlockPos pos)
    {
        if (this.mode == ConfigEnums.AreaFillMode.NORMAL)
        {
            return this.normalTarget;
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

    private void markDone(int cellIndex)
    {
        if (this.done.get(cellIndex) == false)
        {
            this.done.set(cellIndex);
            this.completed++;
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
        float progress = state.getDestroyProgress(player, level, pos);
        boolean creative = player.getAbilities().instabuild;

        if (creative || progress >= 1.0F)
        {
            this.instantBreak = true;
            SelfActionGuard.runOwned("areaFill", () ->
                    Minecraft.getInstance().gameMode.startDestroyBlock(pos, Direction.UP));
            this.breakTicks = 1;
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

        if (level.getBlockState(pos).isAir())
        {
            this.onBreakSuccess(player, level);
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

        AreaFillBlockTarget target = this.targetFor(pos);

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
        FarmHotbarSupply.setAllowBackpack(true);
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
