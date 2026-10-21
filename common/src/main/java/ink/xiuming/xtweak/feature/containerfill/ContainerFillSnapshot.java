package ink.xiuming.xtweak.feature.containerfill;

import java.util.List;

import net.minecraft.world.item.ItemStack;

/**
 * 一份容器快照：源方块注册名 + 每格物品（副本）+ 合成器每格 disabled 状态。
 */
public record ContainerFillSnapshot(String blockId, List<ItemStack> slots, boolean[] crafterDisabled)
{
    public ContainerFillSnapshot
    {
        slots = slots == null ? List.of() : List.copyOf(slots);
        crafterDisabled = crafterDisabled == null ? new boolean[0] : crafterDisabled.clone();
    }

    public boolean isEmpty()
    {
        for (ItemStack stack : this.slots)
        {
            if (stack != null && stack.isEmpty() == false)
            {
                return false;
            }
        }

        return true;
    }

    public int slotCount()
    {
        return this.slots.size();
    }
}
