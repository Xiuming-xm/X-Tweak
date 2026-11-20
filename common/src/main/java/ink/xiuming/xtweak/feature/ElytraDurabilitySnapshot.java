package ink.xiuming.xtweak.feature;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

public final class ElytraDurabilitySnapshot
{
    private static ItemStack stack = ItemStack.EMPTY;

    private static int parkedSlot = -1;

    private static boolean active;

    private ElytraDurabilitySnapshot()
    {
    }

    public static void begin(ItemStack chestBefore, int inventorySlot)
    {
        stack = (chestBefore == null || chestBefore.isEmpty())
                ? ItemStack.EMPTY
                : chestBefore.copy();

        parkedSlot = (inventorySlot >= 0 && inventorySlot < 36) ? inventorySlot : -1;
        active = true;
    }

    public static void clear()
    {
        stack = ItemStack.EMPTY;
        parkedSlot = -1;
        active = false;
    }

    public static void reset()
    {
        clear();
    }

    public static boolean isActive()
    {
        return active;
    }

    public static ItemStack stack()
    {
        return stack;
    }

    public static int parkedSlot()
    {
        return parkedSlot;
    }

    public static boolean matches(ItemStack candidate)
    {
        if (candidate == null)
        {
            return false;
        }

        ItemStack mine = stack;

        if (mine.isEmpty() || candidate.isEmpty())
        {
            return mine.isEmpty() && candidate.isEmpty();
        }

        if (ItemStack.isSameItem(mine, candidate) == false)
        {
            return false;
        }

        ItemStack a = mine.copy();
        ItemStack b = candidate.copy();

        try
        {
            a.set(DataComponents.DAMAGE, Integer.valueOf(0));
            b.set(DataComponents.DAMAGE, Integer.valueOf(0));

            return ItemStack.isSameItemSameComponents(a, b);
        }
        catch (Throwable ignored)
        {
            return true;
        }
    }
}
