package ink.xiuming.xtweak.feature.containerfill;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class ContainerFillPlanner
{
    public record ClickOp(int menuSlot, int button, ClickType clickType, String why)
    {
    }

    public record Plan(List<ClickOp> clicks, List<ItemStack> expected, String error)
    {
        public boolean failed()
        {
            return this.error != null;
        }

        public static Plan error(String message)
        {
            return new Plan(List.of(), List.of(), message);
        }
    }

    private final AbstractContainerMenu menu;
    private final LocalPlayer player;
    private final List<Integer> containerSlotIds;
    private final List<ClickOp> clicks = new ArrayList<>();
    private final ItemStack[] inventory = new ItemStack[36];

    private ContainerFillPlanner(AbstractContainerMenu menu, LocalPlayer player, List<Integer> containerSlotIds)
    {
        this.menu = menu;
        this.player = player;
        this.containerSlotIds = List.copyOf(containerSlotIds);

        for (int i = 0; i < this.inventory.length; i++)
        {
            ItemStack stack = player.getInventory().getItem(i);
            this.inventory[i] = stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        }
    }

    public static Plan plan(AbstractContainerMenu menu, LocalPlayer player, List<Integer> containerSlotIds,
            ContainerFillSnapshot snapshot)
    {
        if (menu == null || player == null || snapshot == null)
        {
            return Plan.error("规划失败：菜单/玩家/快照为空");
        }

        if (containerSlotIds == null || containerSlotIds.size() != snapshot.slotCount())
        {
            return Plan.error("容器槽数不匹配");
        }

        if (menu.getCarried().isEmpty() == false)
        {
            return Plan.error("光标上有物品，先放下再粘贴");
        }

        ContainerFillPlanner planner = new ContainerFillPlanner(menu, player, containerSlotIds);

        return planner.build(snapshot);
    }

    private Plan build(ContainerFillSnapshot snapshot)
    {
        List<ItemStack> expected = new ArrayList<>(snapshot.slotCount());
        boolean[] needsFill = new boolean[snapshot.slotCount()];

        for (int i = 0; i < snapshot.slotCount(); i++)
        {
            ItemStack current = this.getItem(this.containerSlotIds.get(i));
            ItemStack want = snapshot.slots().get(i);

            if (stacksEqual(current, want))
            {
                expected.add(current.isEmpty() ? ItemStack.EMPTY : current.copy());
                continue;
            }

            needsFill[i] = true;

            if (current.isEmpty() == false)
            {
                int leftover = addToInventory(this.inventory, current);

                if (leftover > 0)
                {
                    return Plan.error("玩家背包放不下目标容器里的 " + describe(current)
                            + "（还差 " + leftover + " 个）");
                }

                this.clicks.add(new ClickOp(this.containerSlotIds.get(i), 0, ClickType.QUICK_MOVE,
                        "清空需要改动的目标槽 " + (i + 1)));
            }

            expected.add(want == null || want.isEmpty() ? ItemStack.EMPTY : want.copy());
        }

        List<ItemStack> missingItems = new ArrayList<>();
        List<Integer> missingCounts = new ArrayList<>();

        for (int i = 0; i < snapshot.slotCount(); i++)
        {
            if (needsFill[i] == false)
            {
                continue;
            }

            ItemStack want = snapshot.slots().get(i);

            if (want == null || want.isEmpty())
            {
                continue;
            }

            int targetMenuSlot = this.containerSlotIds.get(i);

            int remaining = want.getCount();

            while (remaining > 0)
            {
                int source = findSourceSlot(want);

                if (source < 0)
                {
                    addMissing(missingItems, missingCounts, want, remaining);
                    break;
                }

                remaining = moveExact(source, targetMenuSlot, want, remaining);
            }
        }

        if (missingItems.isEmpty() == false)
        {
            return Plan.error(formatMissing(missingItems, missingCounts));
        }

        return new Plan(List.copyOf(this.clicks), List.copyOf(expected), null);
    }

    private static void addMissing(List<ItemStack> items, List<Integer> counts, ItemStack want, int count)
    {
        if (count <= 0 || want == null || want.isEmpty())
        {
            return;
        }

        for (int i = 0; i < items.size(); i++)
        {
            if (ItemStack.isSameItemSameComponents(items.get(i), want))
            {
                counts.set(i, counts.get(i) + count);

                return;
            }
        }

        items.add(want.copy());
        counts.add(count);
    }

    private static String formatMissing(List<ItemStack> items, List<Integer> counts)
    {
        StringBuilder builder = new StringBuilder("材料不足：");

        for (int i = 0; i < items.size(); i++)
        {
            if (i > 0)
            {
                builder.append("；");
            }

            builder.append(items.get(i).getHoverName().getString())
                    .append(" 缺 ").append(counts.get(i)).append(" 个");
        }

        return builder.toString();
    }

    private static boolean stacksEqual(ItemStack a, ItemStack b)
    {
        boolean aEmpty = a == null || a.isEmpty();
        boolean bEmpty = b == null || b.isEmpty();

        if (aEmpty || bEmpty)
        {
            return aEmpty && bEmpty;
        }

        return a.getCount() == b.getCount() && ItemStack.isSameItemSameComponents(a, b);
    }

    private int moveExact(int source, int targetMenuSlot, ItemStack want, int need)
    {
        ItemStack sourceStack = this.inventory[source];
        int have = sourceStack.getCount();

        if (have <= need)
        {
            this.clicks.add(new ClickOp(this.menuSlotOfInventory(source), 0, ClickType.PICKUP,
                    "取整堆 " + describe(sourceStack)));
            this.clicks.add(new ClickOp(targetMenuSlot, 0, ClickType.PICKUP,
                    "放下整堆 → 目标槽"));
            this.inventory[source] = ItemStack.EMPTY;

            return need - have;
        }

        int kept = have - need;

        if (need == (have + 1) / 2)
        {
            this.clicks.add(new ClickOp(this.menuSlotOfInventory(source), 1, ClickType.PICKUP,
                    "取半 " + need + " 个"));
            this.clicks.add(new ClickOp(targetMenuSlot, 0, ClickType.PICKUP,
                    "放下半堆 → 目标槽"));
            this.inventory[source] = withCount(sourceStack, kept);

            return 0;
        }

        if (need <= kept)
        {
            this.clicks.add(new ClickOp(this.menuSlotOfInventory(source), 0, ClickType.PICKUP,
                    "取整堆准备分离 " + need + " 个"));

            for (int i = 0; i < need; i++)
            {
                this.clicks.add(new ClickOp(targetMenuSlot, 1, ClickType.PICKUP,
                        "分离第 " + (i + 1) + "/" + need + " 个"));
            }

            this.clicks.add(new ClickOp(this.menuSlotOfInventory(source), 0, ClickType.PICKUP,
                    "余量 " + kept + " 个放回源槽"));
            this.inventory[source] = withCount(sourceStack, kept);

            return 0;
        }

        this.clicks.add(new ClickOp(this.menuSlotOfInventory(source), 0, ClickType.PICKUP,
                "取整堆准备分离补集 " + kept + " 个"));
        this.clicks.add(new ClickOp(targetMenuSlot, 0, ClickType.PICKUP,
                "整堆放目标槽"));
        this.clicks.add(new ClickOp(targetMenuSlot, 0, ClickType.PICKUP,
                "取回整堆以分离补集"));

        for (int i = 0; i < kept; i++)
        {
            this.clicks.add(new ClickOp(this.menuSlotOfInventory(source), 1, ClickType.PICKUP,
                    "分离补集第 " + (i + 1) + "/" + kept + " 个"));
        }

        this.clicks.add(new ClickOp(targetMenuSlot, 0, ClickType.PICKUP,
                "余量 " + need + " 个放目标槽"));
        this.inventory[source] = withCount(sourceStack, kept);

        return 0;
    }

    private int findSourceSlot(ItemStack want)
    {
        for (int i = 0; i < this.inventory.length; i++)
        {
            ItemStack stack = this.inventory[i];

            if (stack.isEmpty() == false
                    && ItemStack.isSameItemSameComponents(stack, want)
                    && stack.getCount() > 0)
            {
                return i;
            }
        }

        return -1;
    }

    private int menuSlotOfInventory(int inventoryIndex)
    {
        for (int i = 0; i < this.menu.slots.size(); i++)
        {
            Slot slot = this.menu.slots.get(i);

            if (slot.container instanceof net.minecraft.world.entity.player.Inventory
                    && slot.getContainerSlot() == inventoryIndex)
            {
                return i;
            }
        }

        return -1;
    }

    private ItemStack getItem(int menuSlot)
    {
        if (menuSlot < 0 || menuSlot >= this.menu.slots.size())
        {
            return ItemStack.EMPTY;
        }

        ItemStack stack = this.menu.slots.get(menuSlot).getItem();

        return stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
    }

    private static ItemStack withCount(ItemStack stack, int count)
    {
        if (count <= 0)
        {
            return ItemStack.EMPTY;
        }

        ItemStack copy = stack.copy();
        copy.setCount(count);

        return copy;
    }

    private static int addToInventory(ItemStack[] inventory, ItemStack stack)
    {
        int remaining = stack.getCount();
        int max = stack.getMaxStackSize();

        for (int i = 0; i < inventory.length && remaining > 0; i++)
        {
            ItemStack current = inventory[i];

            if (current.isEmpty() == false
                    && ItemStack.isSameItemSameComponents(current, stack)
                    && current.getCount() < max)
            {
                int room = max - current.getCount();
                int moved = Math.min(room, remaining);
                ItemStack merged = current.copy();
                merged.setCount(current.getCount() + moved);
                inventory[i] = merged;
                remaining -= moved;
            }
        }

        for (int i = 0; i < inventory.length && remaining > 0; i++)
        {
            if (inventory[i].isEmpty())
            {
                int moved = Math.min(max, remaining);
                ItemStack placed = stack.copy();
                placed.setCount(moved);
                inventory[i] = placed;
                remaining -= moved;
            }
        }

        return remaining;
    }

    private static String describe(ItemStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            return "空";
        }

        return stack.getHoverName().getString() + "×" + stack.getCount();
    }
}
