package ink.xiuming.xtweak.feature;

import net.minecraft.world.item.ItemStack;

public final class ShieldStanceHeightAccess implements ShieldStance.HeightAccess
{
    private float height;

    private ItemStack visibleItem;

    private boolean heightWritten;

    private boolean visibleItemWritten;

    public ShieldStanceHeightAccess(float height, ItemStack visibleItem)
    {
        this.height = height;
        this.visibleItem = visibleItem;
    }

    @Override
    public void set(float value)
    {
        this.height = value;
        this.heightWritten = true;
    }

    @Override
    public ItemStack visibleItem()
    {
        return this.visibleItem;
    }

    @Override
    public void setVisibleItem(ItemStack stack)
    {
        this.visibleItem = stack;
        this.visibleItemWritten = true;
    }

    public boolean isHeightWritten()
    {
        return this.heightWritten;
    }

    public float height()
    {
        return this.height;
    }

    public boolean isVisibleItemWritten()
    {
        return this.visibleItemWritten;
    }

    public ItemStack newVisibleItem()
    {
        return this.visibleItem;
    }
}
