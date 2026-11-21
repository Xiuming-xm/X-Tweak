package ink.xiuming.xtweak.feature.areafill;

import ink.xiuming.xtweak.feature.selection.SelectionBox;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * 范围填充的两点选区。几何计算全部委托给 SelectionBox，这里只负责取点状态机。
 */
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

        boolean startOver = this.point1 == null
                || this.point2 != null
                || (this.dimension != null && this.dimension.equals(dim) == false);

        if (startOver)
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

    /** 当前选区几何；只有 1 个点时返回单格盒，没有点时返回 null。 */
    public SelectionBox box()
    {
        if (this.point1 == null)
        {
            return null;
        }

        return this.point2 == null
                ? SelectionBox.single(this.dimension, this.point1)
                : SelectionBox.fromPoints(this.dimension, this.point1, this.point2);
    }

    public BlockPos min()
    {
        SelectionBox box = this.box();

        return box == null ? null : box.min();
    }

    public BlockPos max()
    {
        SelectionBox box = this.box();

        return box == null ? null : box.max();
    }

    public long volume()
    {
        if (this.hasTwoPoints() == false)
        {
            return 0L;
        }

        SelectionBox box = this.box();

        return box == null ? 0L : box.volume();
    }

    public boolean contains(BlockPos pos)
    {
        if (this.hasTwoPoints() == false || pos == null)
        {
            return false;
        }

        SelectionBox box = this.box();

        return box != null && box.contains(pos);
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