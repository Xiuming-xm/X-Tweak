package ink.xiuming.xtweak.feature.areafill;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class AreaFillSelection
{
    private BlockPos point1;
    private BlockPos point2;
    private ResourceKey<Level> dimension;

    public boolean setNextPoint(BlockPos pos, ResourceKey<Level> dim)
    {
        if (pos == null)
        {
            return false;
        }

        if (this.point1 == null || (this.point2 != null && this.dimension != null && this.dimension.equals(dim) == false))
        {
            this.point1 = pos.immutable();
            this.point2 = null;
            this.dimension = dim;
            return true;
        }

        if (this.point2 != null)
        {
            this.point1 = pos.immutable();
            this.point2 = null;
            this.dimension = dim;
            return true;
        }

        this.point2 = pos.immutable();
        this.dimension = dim;
        return true;
    }

    public boolean hasTwoPoints()
    {
        return this.point1 != null && this.point2 != null;
    }

    public BlockPos min()
    {
        if (this.point1 == null || this.point2 == null)
        {
            return this.point1;
        }

        return new BlockPos(
                Math.min(this.point1.getX(), this.point2.getX()),
                Math.min(this.point1.getY(), this.point2.getY()),
                Math.min(this.point1.getZ(), this.point2.getZ()));
    }

    public BlockPos max()
    {
        if (this.point1 == null || this.point2 == null)
        {
            return this.point2;
        }

        return new BlockPos(
                Math.max(this.point1.getX(), this.point2.getX()),
                Math.max(this.point1.getY(), this.point2.getY()),
                Math.max(this.point1.getZ(), this.point2.getZ()));
    }

    public long volume()
    {
        if (this.hasTwoPoints() == false)
        {
            return 0L;
        }

        BlockPos a = this.min();
        BlockPos b = this.max();
        long dx = (long) b.getX() - a.getX() + 1L;
        long dy = (long) b.getY() - a.getY() + 1L;
        long dz = (long) b.getZ() - a.getZ() + 1L;

        return dx * dy * dz;
    }

    public boolean contains(BlockPos pos)
    {
        if (this.hasTwoPoints() == false || pos == null)
        {
            return false;
        }

        BlockPos a = this.min();
        BlockPos b = this.max();

        return pos.getX() >= a.getX() && pos.getX() <= b.getX()
                && pos.getY() >= a.getY() && pos.getY() <= b.getY()
                && pos.getZ() >= a.getZ() && pos.getZ() <= b.getZ();
    }

    public ResourceKey<Level> dimension()
    {
        return this.dimension;
    }

    public BlockPos point1()
    {
        return this.point1;
    }

    public BlockPos point2()
    {
        return this.point2;
    }

    public void clear()
    {
        this.point1 = null;
        this.point2 = null;
        this.dimension = null;
    }
}
