package ink.xiuming.xtweak.feature.areafill;

import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

public final class AreaFillBlockTarget
{
    private final boolean air;
    private final Block block;
    private final Direction stairsFacing;
    private final Half stairsHalf;
    private final SlabType slabType;
    private final Direction facing;
    private final net.minecraft.core.Direction.Axis axis;

    private AreaFillBlockTarget(boolean air, Block block, Direction stairsFacing, Half stairsHalf,
            SlabType slabType, Direction facing, net.minecraft.core.Direction.Axis axis)
    {
        this.air = air;
        this.block = block;
        this.stairsFacing = stairsFacing;
        this.stairsHalf = stairsHalf;
        this.slabType = slabType;
        this.facing = facing;
        this.axis = axis;
    }

    public static AreaFillBlockTarget air()
    {
        return new AreaFillBlockTarget(true, Blocks.AIR, null, null, null, null, null);
    }

    public static AreaFillBlockTarget fromState(BlockState state)
    {
        if (state == null || state.isAir())
        {
            return air();
        }

        Block block = state.getBlock();

        if (block instanceof StairBlock)
        {
            return new AreaFillBlockTarget(false, block,
                    state.getValue(StairBlock.FACING), state.getValue(StairBlock.HALF), null,
                    state.getValue(StairBlock.FACING), null);
        }

        if (block instanceof SlabBlock)
        {
            return new AreaFillBlockTarget(false, block, null, null,
                    state.getValue(SlabBlock.TYPE), null, null);
        }

        if (block instanceof DirectionalBlock)
        {
            return new AreaFillBlockTarget(false, block, null, null, null,
                    state.getValue(DirectionalBlock.FACING), null);
        }

        if (block instanceof RotatedPillarBlock)
        {
            return new AreaFillBlockTarget(false, block, null, null, null,
                    null, state.getValue(RotatedPillarBlock.AXIS));
        }

        return new AreaFillBlockTarget(false, block, null, null, null, null, null);
    }

    public boolean isAir()
    {
        return this.air;
    }

    public Block block()
    {
        return this.block;
    }

    public ItemStack itemStack()
    {
        if (this.air)
        {
            return ItemStack.EMPTY;
        }

        Item item = this.block.asItem();
        return item == net.minecraft.world.item.Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    public BlockState desiredState()
    {
        if (this.air)
        {
            return Blocks.AIR.defaultBlockState();
        }

        BlockState state = this.block.defaultBlockState();

        if (this.block instanceof StairBlock)
        {
            state = state.setValue(StairBlock.FACING, this.stairsFacing)
                    .setValue(StairBlock.HALF, this.stairsHalf);
        }
        else if (this.block instanceof SlabBlock)
        {
            state = state.setValue(SlabBlock.TYPE, this.slabType);
        }
        else if (this.block instanceof DirectionalBlock && this.facing != null)
        {
            state = state.setValue(DirectionalBlock.FACING, this.facing);
        }
        else if (this.block instanceof RotatedPillarBlock && this.axis != null)
        {
            state = state.setValue(RotatedPillarBlock.AXIS, this.axis);
        }

        return state;
    }

    public boolean matches(BlockState existing)
    {
        if (existing == null)
        {
            return false;
        }

        if (this.air)
        {
            return existing.isAir();
        }

        if (existing.getBlock() != this.block)
        {
            return false;
        }

        if (this.block instanceof StairBlock)
        {
            return existing.getValue(StairBlock.FACING) == this.stairsFacing
                    && existing.getValue(StairBlock.HALF) == this.stairsHalf;
        }

        if (this.block instanceof SlabBlock)
        {
            return existing.getValue(SlabBlock.TYPE) == this.slabType;
        }

        if (this.block instanceof DirectionalBlock && this.facing != null)
        {
            return existing.getValue(DirectionalBlock.FACING) == this.facing;
        }

        if (this.block instanceof RotatedPillarBlock && this.axis != null)
        {
            return existing.getValue(RotatedPillarBlock.AXIS) == this.axis;
        }

        return true;
    }

    public Direction facing()
    {
        return this.facing;
    }

    public net.minecraft.core.Direction.Axis axis()
    {
        return this.axis;
    }

    public String label()
    {
        return this.air ? "空气" : this.block.getName().getString();
    }
}
