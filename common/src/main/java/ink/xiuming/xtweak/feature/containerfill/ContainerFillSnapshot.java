package ink.xiuming.xtweak.feature.containerfill;

import java.util.List;

import net.minecraft.world.item.ItemStack;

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
