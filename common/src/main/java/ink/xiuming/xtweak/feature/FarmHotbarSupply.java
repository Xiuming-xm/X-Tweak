package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.ShulkerBoxBlock;

public final class FarmHotbarSupply
{
    public static final int RESULT_HELD = 0;
    public static final int RESULT_SWITCHED = 1;
    public static final int RESULT_PENDING_SWAP = 2;
    public static final int RESULT_MISSING = -1;

    public static java.util.Set<Integer> parseHotbarSlots(String text)
    {
        java.util.Set<Integer> out = new java.util.TreeSet<>();

        if (text == null || text.isBlank())
        {
            return out;
        }

        for (String raw : text.split("[,，;；\\s]+"))
        {
            String token = raw.trim();

            if (token.isEmpty())
            {
                continue;
            }

            int dash = token.indexOf('-');

            if (dash > 0 && dash < token.length() - 1)
            {
                Integer from = parseSlotNumber(token.substring(0, dash));
                Integer to = parseSlotNumber(token.substring(dash + 1));

                if (from != null && to != null)
                {
                    int lo = Math.min(from, to);
                    int hi = Math.max(from, to);

                    for (int i = lo; i <= hi; ++i)
                    {
                        out.add(i);
                    }
                }

                continue;
            }

            Integer single = parseSlotNumber(token);

            if (single != null)
            {
                out.add(single);
            }
        }

        return out;
    }

    private static Integer parseSlotNumber(String token)
    {
        try
        {
            int value = Integer.parseInt(token.trim());

            if (value >= 1 && value <= 9)
            {
                return value - 1;
            }

            if (value == 0)
            {
                return 0;
            }

            return null;
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    private static java.util.Set<Integer> allowedHotbarSlots = java.util.Set.of();

    public static void setAllowedHotbarSlots(java.util.Set<Integer> slots)
    {
        allowedHotbarSlots = slots == null ? java.util.Set.of() : slots;
    }

    public static java.util.Set<Integer> allowedHotbarSlots()
    {
        return allowedHotbarSlots;
    }

    private static int chooseSacrificeSlot(Inventory inventory, int avoidSlot)
    {
        if (allowedHotbarSlots.isEmpty())
        {
            for (int slot = 0; slot < 9; ++slot)
            {
                if (slot != avoidSlot && inventory.getItem(slot).isEmpty())
                {
                    return slot;
                }
            }

            return -1;
        }

        for (int slot : allowedHotbarSlots)
        {
            if (slot < 0 || slot > 8 || slot == avoidSlot)
            {
                continue;
            }

            if (inventory.getItem(slot).isEmpty())
            {
                return slot;
            }
        }

        return -1;
    }

    private static final int INVENTORY_MENU_ID = 0;

    private static final int OFFHAND_SWAP_BUTTON = 40;

    private static boolean preferOffhand;

    private static boolean swapOffhand;

    private static int offhandSwapMenuSlot = -1;

    private static boolean swapRestoreOffhand = true;

    private static boolean swapOffhandHotkeyStyle;

    public static void setPreferOffhand(boolean value)
    {
        preferOffhand = value;
    }

    public static boolean preferOffhand()
    {
        return preferOffhand;
    }

    private static boolean restoreOffhand = true;

    public static void setRestoreOffhand(boolean value)
    {
        restoreOffhand = value;
    }

    public static boolean useOffhandMode()
    {
        return preferOffhand;
    }

    public static boolean claimedThisTick()
    {
        return claimedThisTick;
    }

    private static final int BACKPACK_FAILURE_COOLDOWN_TICKS = 20;

    private static int swapMenuSlot = -1;
    private static int swapButton = -1;

    private static int restoreSelected = -1;

    private static int transientSelected = -1;

    private static Item wantedItem;

    private static int ledgerOwner;

    private static int pendingLedgerOwner;

    private static boolean claimedThisTick;

    private static boolean warnedRejected;

    private static long tickCounter;

    private static long backpackBlockedUntil;

    private static String lastMissingReason = "尚未尝试";

    public static String lastMissingReason()
    {
        return lastMissingReason;
    }

    public static boolean isAwaitingShulker()
    {
        return ShulkerExtraction.isBusy();
    }

    private static int missing(String reason)
    {
        lastMissingReason = reason;

        return RESULT_MISSING;
    }

    private static boolean requestShulker(java.util.function.Predicate<ItemStack> test)
    {
        if (SupplySettings.shulkerEnabled() == false)
        {
            return false;
        }

        if (ShulkerExtraction.request(test))
        {
            lastMissingReason = ShulkerExtraction.lastReason();

            return true;
        }

        return false;
    }

    private static boolean allowBackpack;

    private FarmHotbarSupply()
    {
    }

    public static void setAllowBackpack(boolean value)
    {
        allowBackpack = value;
    }

    public static boolean allowBackpack()
    {
        return allowBackpack;
    }


    public static long ticks()
    {
        return tickCounter;
    }

    public static void beginTick()
    {
        claimedThisTick = false;
 tickCounter++;

        if (hasOpenLedger() == false)
        {
            lastUsedTick = tickCounter;
        }
    }

    public static void endTick(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        try
        {
            if (hasOpenLedger() == false)
            {
                lastUsedTick = tickCounter;

                return;
            }

            if (claimedThisTick)
            {
                lastUsedTick = tickCounter;

                return;
            }

            if (tickCounter - lastUsedTick < IDLE_RELEASE_TICKS)
            {
                return;
            }

            XtweakLog.debug("自动农商", "补偿收尾",
                    "换出的 {} 已闲置 {} 刻没人使用，本 tick 补做换回",
                    wantedItem == null ? "?" : wantedItem.toString(), IDLE_RELEASE_TICKS);

            settle(player, gameMode);
        }
        finally
        {
            restoreTransientSelection(player);
        }
    }

    private static final int IDLE_RELEASE_TICKS = 100;

    private static long lastUsedTick;

    public static boolean hasOpenLedger()
    {
        return swapMenuSlot >= 0 || restoreSelected >= 0 || offhandSwapMenuSlot >= 0;
    }


    public static int acquire(LocalPlayer player, MultiPlayerGameMode gameMode, Item item)
    {
        if (player == null || gameMode == null || item == null)
        {
            return RESULT_MISSING;
        }

        claimedThisTick = true;

        Inventory inventory = player.getInventory();

        if (item != Items.AIR && new ItemStack(item).getMaxStackSize() > 1
                && ShulkerExtraction.requestPreSupply(stack -> stack.is(item)))
        {
            return RESULT_PENDING_SWAP;
        }

        if (serverStack(player, inventory, player.getInventory().getSelectedSlot()).is(item))
        {
            return RESULT_HELD;
        }

        if (item != Items.AIR
                && serverStack(player, inventory, Inventory.SLOT_OFFHAND).is(item))
        {
            return RESULT_HELD;
        }

        if (hasOpenLedger() && wantedItem == item && holdsItem(player, item))
        {
            return RESULT_HELD;
        }

        if (item != Items.AIR)
        {
            int hotbarSlot = findHotbarSlot(inventory, item);

            if (hotbarSlot >= 0 && (preferOffhand == false || hasOpenLedger()))
            {
                selectSlotForAction(player, hotbarSlot);

                return RESULT_SWITCHED;
            }
        }

        if (hasOpenLedger())
        {
            settle(player, gameMode);

            if (hasOpenLedger())
            {
                return missing("上一笔记账还没收尾（当前界面不能发容器点击）");
            }
        }

        if (preferOffhand)
        {
            int offhandResult = acquireOffhand(player, gameMode, item);

            if (offhandResult != RESULT_MISSING)
            {
                return offhandResult;
            }
        }

        if (item == Items.AIR)
        {
            if (preferOffhand)
            {
                return missing("副手上有东西，做不了空手交互");
            }

            int empty = findHotbarSlot(inventory, Items.AIR);

            if (empty < 0)
            {
                return missing("快捷栏里没有空槽位");
            }

            restoreSelected = originalSelected(player);
            selectSlotNow(player, empty);

            return RESULT_SWITCHED;
        }

        int hotbar = findHotbarSlot(inventory, item);

        if (hotbar >= 0)
        {
            selectSlotForAction(player, hotbar);

            return RESULT_SWITCHED;
        }

        if (allowBackpack == false)
        {
            if (requestShulker(stack -> stack.is(item)))
            {
                return RESULT_PENDING_SWAP;
            }

            return missing("没开「从背包中取出物品」总开关");
        }

        if (tickCounter < backpackBlockedUntil)
        {
            return missing("换出失败冷却中（还剩 " + (backpackBlockedUntil - tickCounter) + " 刻）");
        }

        int bag = findMainInventorySlot(inventory, item);

        if (bag < 0)
        {
            if (requestShulker(stack -> stack.is(item)))
            {
                return RESULT_PENDING_SWAP;
            }

            return missing("主背包里没有该物品");
        }

        if (canSwapNow(player) == false)
        {
            return missing(player.containerMenu != null
                    && player.containerMenu.containerId != INVENTORY_MENU_ID
                    ? "当前开着的不是背包界面（箱子 / 工作台），不能对着背包点"
                    : "鼠标光标上正拿着东西，先让开这一刻");
        }


        return acquireMainHandFromBag(player, gameMode, bag, item, stack -> stack.is(item));
    }

    private static int acquireMainHandFromBag(LocalPlayer player, MultiPlayerGameMode gameMode,
            int bagSlot, Item wanted, java.util.function.Predicate<ItemStack> matcher)
    {
        Inventory inventory = player.getInventory();

        if (canSwapNow(player) == false)
        {
            return missing(player.containerMenu != null
                    && player.containerMenu.containerId != INVENTORY_MENU_ID
                    ? "当前开着的不是背包界面（箱子 / 工作台），不能对着背包点"
                    : "鼠标光标上正拿着东西，先让开这一刻");
        }

        int sacrifice = chooseSacrificeSlot(inventory, swapButton);

        if (sacrifice < 0)
        {
            return missing(allowedHotbarSlots.isEmpty()
                    ? "快捷栏没有空格，不能从背包换出物品（腾出一格即可）"
                    : "「允许换出的槽位」都被占着，不能从背包换出物品（腾出一格或调整白名单）");
        }

        int targetMenu = toMenuSlot(player, bagSlot);

        if (targetMenu < 0)
        {
            return missing("背包第 " + bagSlot + " 格在当前界面里找不到对应槽位");
        }

        restoreSelected = originalSelected(player);
        swapMenuSlot = targetMenu;
        swapButton = sacrifice;
        wantedItem = wanted;
        swapRestoreOffhand = restoreOffhand;
        markLedgerOwner();

        try
        {
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, swapMenuSlot, swapButton,
                    ClickType.SWAP, player);

            selectSlotNow(player, swapButton);

            if (matcher.test(inventory.getItem(swapButton)) == false)
            {
                XtweakLog.once("farmHotbar.swapNotApplied", "自动农商", "从背包换出物品",
                        "换槽点击发出后目标格仍是 {}（期望 {}）—— 服务端可能拒绝了这次 SWAP，"
                                + "这一轮放弃从背包换出，避免「以为换出来了、其实没换」",
                        inventory.getItem(swapButton).getItem(), wanted);

                settle(player, gameMode);
                backpackBlockedUntil = tickCounter + BACKPACK_FAILURE_COOLDOWN_TICKS;

                return missing("换槽点击发出后目标格仍是 "
                        + inventory.getItem(swapButton < 0 ? 0 : swapButton).getItem()
                        + "（服务端可能拒绝了这次 SWAP，冷却 "
                        + BACKPACK_FAILURE_COOLDOWN_TICKS + " 刻后重试）");
            }
        }
        catch (RuntimeException e)
        {
            XtweakLog.warn("自动农商", "从背包换出物品",
                    "容器点击抛异常，改为走统一收尾（不直接清账）: {}", e.toString());

            settle(player, gameMode);
            backpackBlockedUntil = tickCounter + BACKPACK_FAILURE_COOLDOWN_TICKS;

            return missing("容器点击抛异常：" + e);
        }

        lastUsedTick = tickCounter;

        return RESULT_SWITCHED;
    }

    private static int acquireOffhand(LocalPlayer player, MultiPlayerGameMode gameMode, Item item)
    {
        Inventory inventory = player.getInventory();

        if (item == Items.AIR)
        {
            return player.getOffhandItem().isEmpty()
                    ? RESULT_HELD
                    : missing("副手上有东西，做不了空手交互");
        }

        int bag = findMainInventorySlot(inventory, item);

        String bagBlockedReason = null;

        if (bag < 0)
        {
            bagBlockedReason = "主背包里没有该物品";
        }
        else if (allowBackpack == false)
        {
            bagBlockedReason = "没开「从背包中取出物品」总开关 —— 副手模式需要它才能从背包取东西";
        }
        else if (tickCounter < backpackBlockedUntil)
        {
            bagBlockedReason = "换出失败冷却中（还剩 " + (backpackBlockedUntil - tickCounter) + " 刻）";
        }
        else if (canSwapNow(player) == false)
        {
            bagBlockedReason = player.containerMenu != null
                    && player.containerMenu.containerId != INVENTORY_MENU_ID
                    ? "当前开着的不是背包界面（箱子 / 工作台），不能对着背包点"
                    : "鼠标光标上正拿着东西，先让开这一刻";
        }
        else
        {
            int offhandMenu = toMenuSlot(player, bag);

            if (offhandMenu < 0)
            {
                bagBlockedReason = "背包第 " + bag + " 格在当前界面里找不到对应槽位";
            }
            else
            {
                return swapBagSlotToOffhand(player, gameMode, offhandMenu, item);
            }
        }

        int hotbarSlot = findHotbarSlot(inventory, item);

        if (hotbarSlot < 0)
        {
            return missing(bagBlockedReason != null ? bagBlockedReason : "快捷栏和主背包里都没有该物品");
        }

        ItemStack hotbarStack = serverStack(player, inventory, hotbarSlot);

        if (isShulkerBox(hotbarStack))
        {
            XtweakLog.once("farmHotbar.offhandShulkerGuard", "自动农商", "换到副手",
                    "拒绝把快捷栏里的潜影盒换到副手（{}）", hotbarStack.getHoverName().getString());

            return missing("快捷栏命中潜影盒，拒绝换到副手");
        }

        restoreSelected = originalSelected(player);
        selectSlotNow(player, hotbarSlot);

        wantedItem = item;
        swapOffhand = true;
        swapOffhandHotkeyStyle = true;
        swapRestoreOffhand = restoreOffhand;
        markLedgerOwner();

        swapButton = hotbarSlot;

        try
        {
            swapHandsHotkeyStyle(player);

            if (player.getOffhandItem().is(item) == false)
            {
                XtweakLog.once("farmHotbar.offhandHotkeyNotApplied", "自动农商", "换到副手",
                        "F 键风格换副手后副手仍是 {}（期望 {}）—— 这一轮放弃",
                        player.getOffhandItem().getItem(), item);

                settle(player, gameMode);

                return missing("F 键风格换副手后副手仍是 "
                        + player.getOffhandItem().getItem());
            }
        }
        catch (RuntimeException e)
        {
            settle(player, gameMode);

            return missing("F 键换副手抛异常：" + e);
        }

        lastUsedTick = tickCounter;

        return RESULT_SWITCHED;
    }

    private static int swapBagSlotToOffhand(LocalPlayer player, MultiPlayerGameMode gameMode,
            int menuSlot, Item wanted)
    {
        if (player.containerMenu != null && menuSlot >= 0
                && menuSlot < player.containerMenu.slots.size()
                && isShulkerBox(player.containerMenu.slots.get(menuSlot).getItem()))
        {
            XtweakLog.once("farmHotbar.offhandShulkerGuard", "自动农商", "换到副手",
                    "拒绝把背包里的潜影盒换到副手（{}）",
                    player.containerMenu.slots.get(menuSlot).getItem().getHoverName().getString());

            return missing("背包命中潜影盒，拒绝换到副手");
        }

        offhandSwapMenuSlot = menuSlot;
        wantedItem = wanted;
        swapOffhand = true;
        swapOffhandHotkeyStyle = false;
        swapRestoreOffhand = restoreOffhand;
        markLedgerOwner();

        try
        {
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, offhandSwapMenuSlot,
                    OFFHAND_SWAP_BUTTON, ClickType.SWAP, player);

            if (player.getOffhandItem().is(wanted) == false)
            {
                XtweakLog.once("farmHotbar.offhandNotApplied", "自动农商", "换到副手",
                        "副手换装点击发出后副手仍是 {}（期望 {}）—— 服务端可能拒绝了这次 SWAP，"
                                + "冷却 {} 刻后重试",
                        player.getOffhandItem().getItem(), wanted,
                        BACKPACK_FAILURE_COOLDOWN_TICKS);

                settle(player, gameMode);
                backpackBlockedUntil = tickCounter + BACKPACK_FAILURE_COOLDOWN_TICKS;

                return missing("副手换装点击发出后副手仍是 "
                        + player.getOffhandItem().getItem());
            }
        }
        catch (RuntimeException e)
        {
            settle(player, gameMode);
            backpackBlockedUntil = tickCounter + BACKPACK_FAILURE_COOLDOWN_TICKS;

            return missing("副手换装点击抛异常：" + e);
        }

        lastUsedTick = tickCounter;

        return RESULT_SWITCHED;
    }

    public static int heldCount(LocalPlayer player, Item item)
    {
        if (player == null || item == null)
        {
            return 0;
        }

        Inventory inventory = player.getInventory();
        ItemStack main = serverStack(player, inventory, inventory.getSelectedSlot());

        if (main.isEmpty() == false && main.is(item))
        {
            return player.isCreative() ? 64 : main.getCount();
        }

        ItemStack off = serverStack(player, inventory, Inventory.SLOT_OFFHAND);

        if (off.isEmpty() == false && off.is(item))
        {
            return player.isCreative() ? 64 : off.getCount();
        }

        return 0;
    }

    public static boolean stillHolding(LocalPlayer player, Item item)
    {
        return heldCount(player, item) > 0;
    }

    private static boolean holdsItem(LocalPlayer player, Item item)
    {
        return heldCount(player, item) > 0;
    }
    private static boolean canSwapNow(LocalPlayer player)
    {
        if (player == null || player.containerMenu == null)
        {
            return false;
        }

        if (player.containerMenu.containerId != INVENTORY_MENU_ID)
        {
            return false;
        }

        return isPlayerBusyWithScreen(player) == false;
    }

    private static boolean isPlayerBusyWithScreen(LocalPlayer player)
    {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();

        if (minecraft == null || minecraft.screen == null)
        {
            return false;
        }

        if (player.containerMenu != player.inventoryMenu)
        {
            return true;
        }

        return player.containerMenu.getCarried().isEmpty() == false;
    }

    public static int acquireHotbar(LocalPlayer player, MultiPlayerGameMode gameMode,
            java.util.function.Predicate<ItemStack> matcher)
    {
        if (player == null || gameMode == null || matcher == null)
        {
            return RESULT_MISSING;
        }

        claimedThisTick = true;

        Inventory inventory = player.getInventory();

        if (ShulkerExtraction.requestPreSupply(matcher))
        {
            return RESULT_PENDING_SWAP;
        }

        if (matcher.test(serverStack(player, inventory, player.getInventory().getSelectedSlot())))
        {
            return RESULT_HELD;
        }

        if (matcher.test(serverStack(player, inventory, Inventory.SLOT_OFFHAND)))
        {
            return RESULT_HELD;
        }

        int hotbar = findHotbarSlotMatching(inventory, matcher);

        if (hotbar >= 0)
        {
            selectSlotForAction(player, hotbar);

            return RESULT_SWITCHED;
        }

        if (hasOpenLedger())
        {
            settle(player, gameMode);

            if (hasOpenLedger())
            {
                return missing("上一笔记账还没收尾（当前界面不能发容器点击）");
            }
        }

        if (allowBackpack == false)
        {
            if (requestShulker(matcher))
            {
                return RESULT_PENDING_SWAP;
            }

            return missing("没开「从背包中取出物品」总开关");
        }

        if (tickCounter < backpackBlockedUntil)
        {
            return missing("换出失败冷却中（还剩 " + (backpackBlockedUntil - tickCounter) + " 刻）");
        }

        int bag = findMainInventorySlotMatching(inventory, matcher);

        if (bag < 0)
        {
            if (requestShulker(matcher))
            {
                return RESULT_PENDING_SWAP;
            }

            return missing("主背包里没有符合条件的物品");
        }

        Item wanted = inventory.getItem(bag).getItem();

        return acquireMainHandFromBag(player, gameMode, bag, wanted, matcher);
    }

    public static int acquireAnyHotbar(LocalPlayer player, MultiPlayerGameMode gameMode, java.util.List<Item> items)
    {
        if (player == null || gameMode == null || items == null || items.isEmpty())
        {
            return RESULT_MISSING;
        }

        claimedThisTick = true;

        Inventory inventory = player.getInventory();

        if (ShulkerExtraction.requestPreSupply(
                stack -> stack.getMaxStackSize() > 1 && matchesAny(stack, items)))
        {
            return RESULT_PENDING_SWAP;
        }

        ItemStack selected = serverStack(player, inventory, inventory.getSelectedSlot());

        for (Item item : items)
        {
            if (item != null && item != Items.AIR && selected.is(item))
            {
                return RESULT_HELD;
            }
        }

        ItemStack offhand = serverStack(player, inventory, Inventory.SLOT_OFFHAND);

        for (Item item : items)
        {
            if (item != null && item != Items.AIR && offhand.is(item))
            {
                return RESULT_HELD;
            }
        }

        for (Item item : items)
        {
            if (item == null || item == Items.AIR)
            {
                continue;
            }

            int slot = findHotbarSlot(inventory, item);

            if (slot >= 0)
            {
                selectSlotForAction(player, slot);

                return RESULT_SWITCHED;
            }
        }

        if (hasOpenLedger())
        {
            settle(player, gameMode);

            if (hasOpenLedger())
            {
                return missing("上一笔记账还没收尾（当前界面不能发容器点击）");
            }
        }

        if (allowBackpack == false)
        {
            if (requestShulker(stack -> matchesAny(stack, items)))
            {
                return RESULT_PENDING_SWAP;
            }

            return missing("没开「从背包中取出物品」总开关");
        }

        if (tickCounter < backpackBlockedUntil)
        {
            return missing("换出失败冷却中（还剩 " + (backpackBlockedUntil - tickCounter) + " 刻）");
        }

        if (preferOffhand && canSwapNow(player))
        {
            for (Item item : items)
            {
                if (item == null || item == Items.AIR)
                {
                    continue;
                }

                int bag = findMainInventorySlot(inventory, item);

                if (bag < 0)
                {
                    continue;
                }

                int menu = toMenuSlot(player, bag);

                if (menu >= 0)
                {
                    return swapBagSlotToOffhand(player, gameMode, menu, item);
                }
            }
        }

        for (Item item : items)
        {
            if (item == null || item == Items.AIR)
            {
                continue;
            }

            int bag = findMainInventorySlot(inventory, item);

            if (bag >= 0)
            {
                return acquireMainHandFromBag(player, gameMode, bag, item, stack -> stack.is(item));
            }
        }

        if (requestShulker(stack -> matchesAny(stack, items)))
        {
            return RESULT_PENDING_SWAP;
        }

        return missing("快捷栏和主背包里都没有候选物品");
    }

    private static boolean matchesAny(ItemStack stack, java.util.List<Item> items)
    {
        for (Item item : items)
        {
            if (item != null && item != Items.AIR && stack.is(item))
            {
                return true;
            }
        }

        return false;
    }

    public static void release(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (hasOpenLedger() == false)
        {
            return;
        }

        if (wantedItem != null && player != null && ledgerItemStillInPlace(player, wantedItem))
        {
            lastUsedTick = tickCounter;

            return;
        }

        settle(player, gameMode);
    }

    public static void releaseNoTarget(LocalPlayer player, MultiPlayerGameMode gameMode, int owner)
    {
        if (hasOpenLedger() == false || owner == 0 || ledgerOwner != owner)
        {
            return;
        }

        settle(player, gameMode);
    }

    public static void releaseImmediately(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (hasOpenLedger() == false)
        {
            return;
        }

        settle(player, gameMode);
    }

    public static void keepAlive(int owner)
    {
        if (hasOpenLedger() && owner != 0 && ledgerOwner == owner)
        {
            lastUsedTick = tickCounter;
        }
    }

    private static boolean ledgerItemStillInPlace(LocalPlayer player, Item item)
    {
        Inventory inventory = player.getInventory();

        if (swapOffhand)
        {
            return serverStack(player, inventory, Inventory.SLOT_OFFHAND).is(item);
        }

        if (swapButton >= 0 && serverStack(player, inventory, swapButton).is(item))
        {
            return true;
        }

        return serverStack(player, inventory, inventory.getSelectedSlot()).is(item);
    }

    private static void settle(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (hasOpenLedger() == false)
        {
            return;
        }

        int menuSlot = swapMenuSlot;
        int button = swapButton;
        int selected = restoreSelected;
        int offhandSlot = offhandSwapMenuSlot;
        boolean wasOffhand = swapOffhand;
        boolean wasHotkeyStyle = swapOffhandHotkeyStyle;
        Item wanted = wantedItem;

        boolean needsContainerClick = wasOffhand ? (wasHotkeyStyle == false) : (menuSlot >= 0);

        if (needsContainerClick && canSwapNow(player) == false)
        {
            return;
        }

        clearLedger();

        try
        {
            if (player != null)
            {
                if (wasOffhand)
                {
                    boolean offhandEmpty = player.getOffhandItem().isEmpty();
                    boolean stillOurs = wanted != null
                            && (offhandEmpty || player.getOffhandItem().is(wanted));

                    boolean shouldRestore = swapRestoreOffhand && stillOurs;

                    if (wasHotkeyStyle)
                    {
                        if (shouldRestore && button >= 0 && button <= 8)
                        {
                            selectSlotNow(player, button);
                            swapHandsHotkeyStyle(player);
                        }
                    }
                    else if (shouldRestore && offhandSlot >= 0 && gameMode != null)
                    {
                        boolean restoreShulker = player.containerMenu != null
                                && offhandSlot < player.containerMenu.slots.size()
                                && isShulkerBox(player.containerMenu.slots.get(offhandSlot).getItem());

                        if (restoreShulker)
                        {
                            XtweakLog.once("farmHotbar.offhandRestoreShulkerGuard", "自动农商", "换回原槽位",
                                    "换回时目标槽位是潜影盒，跳过这次 SWAP，避免把潜影盒换到副手");
                        }
                        else
                        {
                            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, offhandSlot,
                                    OFFHAND_SWAP_BUTTON, ClickType.SWAP, player);
                        }
                    }

                    if (selected >= 0)
                    {
                        selectSlotNow(player, selected);
                    }

                    return;
                }

                ItemStack sacrificeStack = button >= 0
                        ? player.getInventory().getItem(button) : ItemStack.EMPTY;
                boolean stillOurs = wanted != null && button >= 0
                        && (sacrificeStack.isEmpty() || sacrificeStack.is(wanted));

                if (menuSlot >= 0 && gameMode != null && stillOurs)
                {
                    gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, menuSlot, button,
                            ClickType.SWAP, player);
                }

                if (selected >= 0)
                {
                    selectSlotNow(player, selected);
                }
            }
        }
        catch (RuntimeException e)
        {
            if (warnedRejected == false)
            {
                warnedRejected = true;
                XtweakLog.warn("自动农商", "换回原槽位",
                        "换回时抛异常（服务端可能拒绝了这次容器点击）；手上的物品以服务端同步为准。"
                                + "这不影响继续换出（已不再因此暂停）: {}", e.toString());
            }
        }
    }

    private static void clearLedger()
    {
        swapMenuSlot = -1;
        swapButton = -1;
        restoreSelected = -1;
        offhandSwapMenuSlot = -1;
        swapOffhand = false;
        swapOffhandHotkeyStyle = false;
        swapRestoreOffhand = true;
        wantedItem = null;
        ledgerOwner = 0;
    }

    public static void setAcquireOwner(int owner)
    {
        pendingLedgerOwner = owner;
    }

    private static void markLedgerOwner()
    {
        ledgerOwner = pendingLedgerOwner;
    }


    private static boolean isShulkerBox(ItemStack stack)
    {
        return stack != null && stack.isEmpty() == false
                && stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof ShulkerBoxBlock;
    }

    private static void swapHandsHotkeyStyle(LocalPlayer player)
    {
        player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerActionPacket(
                net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                net.minecraft.core.BlockPos.ZERO,
                net.minecraft.core.Direction.DOWN));

        Inventory inventory = player.getInventory();
        ItemStack selectedStack = inventory.getSelectedItem();

        // 防止 F 键风格换手把“装有物品的潜影盒”当成目标物品塞进副手。
        // 正常路径只会选到种子/骨粉等目标物；这里只是最后一道保险。
        if (selectedStack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof ShulkerBoxBlock)
        {
            XtweakLog.once("farmHotbar.offhandShulkerGuard", "自动农商", "换到副手",
                    "拒绝把选中的潜影盒换到副手（{}）", selectedStack.getHoverName().getString());

            return;
        }

        ItemStack offHandStack = inventory.getItem(Inventory.SLOT_OFFHAND);

        inventory.setItem(Inventory.SLOT_OFFHAND, selectedStack);
        inventory.setSelectedItem(offHandStack);
    }
    public static void selectSlotNow(LocalPlayer player, int slot)
    {
        if (player == null || slot < 0 || slot > 8)
        {
            return;
        }

        Inventory inventory = player.getInventory();

        if (inventory.getSelectedSlot() != slot)
        {
            inventory.setSelectedSlot(slot);
        }

        player.connection.send(
                new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(slot));
    }

    private static int originalSelected(LocalPlayer player)
    {
        return transientSelected >= 0 ? transientSelected : player.getInventory().getSelectedSlot();
    }

    private static void selectSlotForAction(LocalPlayer player, int slot)
    {
        if (transientSelected < 0)
        {
            transientSelected = restoreSelected >= 0
                    ? restoreSelected
                    : player.getInventory().getSelectedSlot();
        }

        selectSlotNow(player, slot);
    }

    private static void restoreTransientSelection(LocalPlayer player)
    {
        if (transientSelected < 0)
        {
            return;
        }

        int slot = transientSelected;
        transientSelected = -1;

        if (player != null)
        {
            selectSlotNow(player, slot);
        }
    }

    private static ItemStack serverStack(LocalPlayer player, Inventory inventory, int index)
    {
        return ServerInventoryState.get(player, inventory, index);
    }

    private static ItemStack serverStack(Inventory inventory, int index)
    {
        return serverStack(Minecraft.getInstance().player, inventory, index);
    }

    private static int findHotbarSlot(Inventory inventory, Item item)
    {
        for (int i = 0; i < 9; ++i)
        {
            ItemStack stack = serverStack(inventory, i);

            if (stack.is(item))
            {
                return i;
            }
        }

        return -1;
    }

    private static int findMainInventorySlot(Inventory inventory, Item item)
    {
        for (int i = 9; i < 36; ++i)
        {
            ItemStack stack = serverStack(inventory, i);

            if (stack.isEmpty() == false && stack.getItem() == item)
            {
                return i;
            }
        }

        return -1;
    }

    private static int findHotbarSlotMatching(Inventory inventory, java.util.function.Predicate<ItemStack> matcher)
    {
        for (int i = 0; i < 9; ++i)
        {
            if (matcher.test(serverStack(inventory, i)))
            {
                return i;
            }
        }

        return -1;
    }

    private static int findMainInventorySlotMatching(Inventory inventory,
            java.util.function.Predicate<ItemStack> matcher)
    {
        for (int i = 9; i < 36; ++i)
        {
            if (matcher.test(serverStack(inventory, i)))
            {
                return i;
            }
        }

        return -1;
    }

    private static int toMenuSlot(LocalPlayer player, int inventorySlot)
    {
        if (player == null || player.containerMenu == null)
        {
            return -1;
        }

        Inventory inventory = player.getInventory();

        for (int i = 0; i < player.containerMenu.slots.size(); ++i)
        {
            var slot = player.containerMenu.slots.get(i);

            if (slot.container == inventory && slot.getContainerSlot() == inventorySlot)
            {
                return i;
            }
        }

        return -1;
    }
}
