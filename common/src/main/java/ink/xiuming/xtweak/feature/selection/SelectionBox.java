package ink.xiuming.xtweak.feature.selection;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * 选区几何真源：所有框选方式（准星两点 / 玩家角点 / 投影多盒 / 半径）最终都折算成它。
 * 只做纯几何，不持有渲染或配置状态。
 */
public record SelectionBox(ResourceKey<Level> dimension, BlockPos min, BlockPos max)
{
    public static SelectionBox fromPoints(ResourceKey<Level> dimension, BlockPos a, BlockPos b)
    {
        if (a == null || b == null)
        {
            return null;
        }

        return new SelectionBox(dimension,
                new BlockPos(
                        Math.min(a.getX(), b.getX()),
                        Math.min(a.getY(), b.getY()),
                        Math.min(a.getZ(), b.getZ())),
                new BlockPos(
                        Math.max(a.getX(), b.getX()),
                        Math.max(a.getY(), b.getY()),
                        Math.max(a.getZ(), b.getZ())));
    }

    public static SelectionBox single(ResourceKey<Level> dimension, BlockPos pos)
    {
        return pos == null ? null : new SelectionBox(dimension, pos.immutable(), pos.immutable());
    }

    public long volume()
    {
        if (this.min == null || this.max == null)
        {
            return 0L;
        }

        long dx = (long) this.max.getX() - this.min.getX() + 1L;
        long dy = (long) this.max.getY() - this.min.getY() + 1L;
        long dz = (long) this.max.getZ() - this.min.getZ() + 1L;

        return dx * dy * dz;
    }

    public boolean contains(BlockPos pos)
    {
        if (this.min == null || this.max == null || pos == null)
        {
            return false;
        }

        return pos.getX() >= this.min.getX() && pos.getX() <= this.max.getX()
                && pos.getY() >= this.min.getY() && pos.getY() <= this.max.getY()
                && pos.getZ() >= this.min.getZ() && pos.getZ() <= this.max.getZ();
    }

    public boolean sameDimension(ResourceKey<Level> other)
    {
        return this.dimension == null || other == null || this.dimension.equals(other);
    }

    public String describe()
    {
        if (this.min == null || this.max == null)
        {
            return "<空>";
        }

        return "(" + this.min.getX() + "," + this.min.getY() + "," + this.min.getZ() + ")..("
                + this.max.getX() + "," + this.max.getY() + "," + this.max.getZ() + ")";
    }
}