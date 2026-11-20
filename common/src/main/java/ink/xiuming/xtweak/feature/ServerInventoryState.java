package ink.xiuming.xtweak.feature;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 客户端保存的“服务端最后一次确认过的玩家背包内容”。
 *
 * <p>用于识别客户端预测造成的假物品：例如服务端已经消耗/拒绝，但客户端还显示有一个。
 * 只记录服务端槽位包真正下发过的槽；没收到过的槽继续使用客户端值，避免影响正常逻辑。</p>
 */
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

    /** 读取服务端确认值；未知槽回退到客户端当前值。 */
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
