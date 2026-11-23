package ink.xiuming.xtweak.feature;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;







public final class ServerInventoryState
{
    private static final int SIZE = 41;
    private static final ItemStack[] STACKS = new ItemStack[SIZE];
    private static final boolean[] KNOWN = new boolean[SIZE];
    private static Player lastPlayer;

    static
    {
        for (int i = 0; i < SIZE; ++i)
        {
            STACKS[i] = ItemStack.EMPTY;
        }
    }

    private ServerInventoryState()
    {
    }

    public static void reset()
    {
        for (int i = 0; i < SIZE; ++i)
        {
            STACKS[i] = ItemStack.EMPTY;
            KNOWN[i] = false;
        }
    }

    public static void onServerSlot(Player player, Inventory inventory, int index, ItemStack stack)
    {
        if (player == null || inventory == null || inventory != player.getInventory()
                || index < 0 || index >= SIZE)
        {
            return;
        }

        ensurePlayer(player);
        STACKS[index] = stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        KNOWN[index] = true;
    }

    
    public static ItemStack get(Player player, Inventory inventory, int index)
    {
        if (player == null || inventory == null || index < 0 || index >= SIZE
                || inventory != player.getInventory() || KNOWN[index] == false)
        {
            return inventory == null || index < 0 || index >= inventory.getContainerSize()
                    ? ItemStack.EMPTY : inventory.getItem(index);
        }

        ensurePlayer(player);
        return KNOWN[index] ? STACKS[index] : inventory.getItem(index);
    }

    private static void ensurePlayer(Player player)
    {
        if (player != lastPlayer)
        {
            reset();
            lastPlayer = player;
        }
    }

    public static boolean isKnown(int index)
    {
        return index >= 0 && index < SIZE && KNOWN[index];
    }
}
