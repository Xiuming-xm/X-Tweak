package ink.xiuming.xtweak.feature;

import java.util.function.Predicate;

import fi.dy.masa.malilib.event.TickHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;









public final class ShulkerExtraction
{
    private static final int OPEN_TIMEOUT = 80;
    private static final int CLOSE_TIMEOUT = 40;
    private static final int CLOSE_AFTER_TICKS = 2;
    private static final int MENU_SETTLE_TICKS = 2;
    private static final int CLICK_CONFIRM_TICKS = 10;
    private static final int POST_CLOSE_SYNC_TICKS = 10;
    private static final int RETRY_COOLDOWN = 2;
    private static final int FAIL_COOLDOWN = 100;
    private static final int HAND_PRE_SUPPLY_TRIGGER = 16;

    private enum State
    {
        IDLE,
        OPENING,
        AWAITING_MENU,
        CLOSING
    }

    private static State state = State.IDLE;
    private static ItemStack target = ItemStack.EMPTY;
    private static int shulkerMenuSlot = -1;
    private static int shulkerInvIndex = -1;
    private static int expectedMenuId = -1;
    private static int lastMenuId = -1;
    private static int sourceMenuSlot = -1;
    private static int destinationMenuSlot = -1;
    private static int destinationInvIndex = -1;
    private static boolean serverSourceCleared;
    private static boolean serverDestinationFilled;
    private static int shulkerBoxMenuSlot = -1;
    private static ItemStack sourceSnapshot = ItemStack.EMPTY;
    private static ItemStack destinationSnapshot = ItemStack.EMPTY;
    private static ItemStack shulkerSnapshot = ItemStack.EMPTY;
    private static int timer;
    private static long cooldownUntil;
    private static long tick;
    private static boolean installed;
    private static boolean ownsMenu;
    private static ItemStack preSupplyGuard = ItemStack.EMPTY;
    private static int preSupplyGuardCount;
    private static int extractionStacks;
    private static Predicate<ItemStack> activeTest;
    private static int followUpStacks;
    private static Predicate<ItemStack> followUpTest;
    private static String lastReason = "尚未尝试";

    private ShulkerExtraction()
    {
    }

    public static void install()
    {
        if (installed)
        {
            return;
        }

        installed = true;
        TickHandler.getInstance().registerClientTickHandler(ShulkerExtraction::onClientTick);
    }

    public static boolean isBusy()
    {
        return state != State.IDLE;
    }

    





    public static boolean isBusyOrCoolingDown()
    {
        return state != State.IDLE || tick < cooldownUntil;
    }

    



    public static boolean shouldPreSupply(Predicate<ItemStack> test)
    {
        if (test == null || SupplySettings.shulkerEnabled() == false)
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null)
        {
            return false;
        }

        int total = countMatching(player, stack -> stack.getMaxStackSize() > 1 && test.test(stack));
        int threshold = SupplySettings.effectiveShulkerPreSupplyThreshold(total);

        
        
        if (handTargetCount(player, test) > HAND_PRE_SUPPLY_TRIGGER)
        {
            return false;
        }

        if (hasMainInventoryBackup(player, test))
        {
            return false;
        }

        if (preSupplyGuard.isEmpty() == false && test.test(preSupplyGuard)
                && total >= preSupplyGuardCount)
        {
            return false;
        }

        return total <= threshold;
    }

    public static boolean requestPreSupply(Predicate<ItemStack> test)
    {
        if (shouldPreSupply(test) == false)
        {
            return false;
        }

        return request(test);
    }

    private static int handTargetCount(LocalPlayer player, Predicate<ItemStack> test)
    {
        int total = 0;
        ItemStack main = player.getMainHandItem();
        ItemStack offhand = player.getOffhandItem();

        if (main.isEmpty() == false && test.test(main))
        {
            total += main.getCount();
        }

        if (offhand.isEmpty() == false && test.test(offhand))
        {
            total += offhand.getCount();
        }

        return total;
    }

    private static boolean hasMainInventoryBackup(LocalPlayer player, Predicate<ItemStack> test)
    {
        for (int i = 9; i < 36; ++i)
        {
            ItemStack stack = player.getInventory().getItem(i);

            if (stack.isEmpty() == false && stack.getMaxStackSize() > 1 && test.test(stack))
            {
                return true;
            }
        }

        return false;
    }

    static int countMatching(LocalPlayer player, Predicate<ItemStack> test)
    {
        if (player == null)
        {
            return 0;
        }

        int total = 0;

        for (int i = 0; i < 36; ++i)
        {
            ItemStack stack = player.getInventory().getItem(i);

            if (stack.isEmpty() == false && test.test(stack))
            {
                total += stack.getCount();
            }
        }

        ItemStack offhand = player.getOffhandItem();

        if (offhand.isEmpty() == false && test.test(offhand))
        {
            total += offhand.getCount();
        }

        return total;
    }

    
    public static boolean playerHasTargetInHand()
    {
        if (target.isEmpty())
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null)
        {
            return false;
        }

        return ItemStack.isSameItemSameComponents(player.getMainHandItem(), target)
                || ItemStack.isSameItemSameComponents(player.getOffhandItem(), target);
    }

    







    public static boolean shouldStealthOpen(MenuType<?> type)
    {
        return type == MenuType.SHULKER_BOX
                && (state == State.OPENING || state == State.AWAITING_MENU);
    }

    



    public static void onStealthMenuOpened(int containerId)
    {
        ownsMenu = true;
        expectedMenuId = containerId;
        lastMenuId = containerId;
        sourceMenuSlot = -1;
        state = State.AWAITING_MENU;
        timer = 0;
    }

    
    public static void onStealthOpenFailed(String reason)
    {
        abort(reason);
    }

    
    public static boolean shouldSuppressScreen(int containerId)
    {
        return state != State.IDLE && ownsMenu && containerId >= 0
                && (containerId == expectedMenuId || containerId == lastMenuId);
    }

    public static String lastReason()
    {
        return lastReason;
    }

    





    public static ItemStack findAvailable(Predicate<ItemStack> test)
    {
        if (test == null || SupplySettings.shulkerEnabled() == false
                || QuickShulkerBridge.available() == false)
        {
            return ItemStack.EMPTY;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null || minecraft.gameMode == null)
        {
            return ItemStack.EMPTY;
        }

        Candidate candidate = findCandidate(player, test);

        return candidate == null ? ItemStack.EMPTY : candidate.inside().copy();
    }

    




    public static boolean request(Predicate<ItemStack> test)
    {
        if (test == null || SupplySettings.shulkerEnabled() == false || QuickShulkerBridge.available() == false)
        {
            return false;
        }

        
        install();

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null || minecraft.gameMode == null)
        {
            return false;
        }

        if (state != State.IDLE)
        {
            
            return true;
        }

        
        if (followUpTest != null)
        {
            return true;
        }

        
        
        if (ownsMenu)
        {
            if (player.containerMenu != null && player.containerMenu != player.inventoryMenu)
            {
                forceCloseOwnedMenu();

                return true;
            }

            ownsMenu = false;
        }

        if (minecraft.screen != null || player.containerMenu == null
                || player.containerMenu != player.inventoryMenu
                || player.containerMenu.getCarried().isEmpty() == false)
        {
            return false;
        }

        if (tick < cooldownUntil)
        {
            
            
            return findCandidate(player, test) != null;
        }

        
        
        
        if (alreadySupplied(player, test))
        {
            return true;
        }

        
        followUpTest = null;
        followUpStacks = 0;

        return startExtraction(player, test, stackCountFor(player, test));
    }

    private static boolean alreadySupplied(LocalPlayer player, Predicate<ItemStack> test)
    {
        if (preSupplyGuard.isEmpty() || test.test(preSupplyGuard) == false)
        {
            return false;
        }

        int total = countMatching(player, test);

        return total >= preSupplyGuardCount;
    }

    private static int stackCountFor(LocalPlayer player, Predicate<ItemStack> test)
    {
        int total = countMatching(player, stack -> stack.getMaxStackSize() > 1 && test.test(stack));
        int threshold = SupplySettings.effectiveShulkerPreSupplyThreshold(total);

        if (threshold <= 64)
        {
            return 1;
        }

        int missing = Math.max(0, threshold - total);

        return Math.max(1, Math.min(9, (missing + 63) / 64));
    }

    private static boolean startExtraction(LocalPlayer player, Predicate<ItemStack> test)
    {
        return startExtraction(player, test, 1);
    }

    private static boolean startExtraction(LocalPlayer player, Predicate<ItemStack> test, int stacks)
    {
        if (test == null)
        {
            return false;
        }

        Candidate candidate = findCandidate(player, test);

        if (candidate == null)
        {
            return false;
        }

        target = candidate.inside().copy();
        extractionStacks = Math.max(1, Math.min(9, stacks));
        activeTest = test;
        shulkerMenuSlot = candidate.menuSlot();
        shulkerInvIndex = candidate.invIndex();
        expectedMenuId = -1;
        sourceMenuSlot = -1;
        destinationMenuSlot = -1;
        destinationInvIndex = -1;
        serverSourceCleared = false;
        serverDestinationFilled = false;
        sourceSnapshot = ItemStack.EMPTY;
        destinationSnapshot = ItemStack.EMPTY;
        shulkerSnapshot = ItemStack.EMPTY;
        shulkerBoxMenuSlot = -1;
        timer = 0;
        lastReason = "正在从潜影盒取出 " + target.getHoverName().getString();
        state = State.OPENING;
        XtweakLog.info("全局取物", "潜影盒", "{}（槽位 {}，计划 {} 组）",
                lastReason, shulkerInvIndex, extractionStacks);

        return true;
    }

    private static Candidate findCandidate(LocalPlayer player, Predicate<ItemStack> test)
    {
        Inventory inventory = player.getInventory();
        Candidate best = null;

        
        for (int inv = 0; inv < 36; ++inv)
        {
            ItemStack shulker = inventory.getItem(inv);

            if (shulker.isEmpty() || shulker.getCount() != 1 || QuickShulkerBridge.isOpenable(shulker) == false)
            {
                continue;
            }

            ItemContainerContents contents = shulker.get(DataComponents.CONTAINER);

            if (contents == null)
            {
                continue;
            }

            for (ItemStack inside : contents.nonEmptyItems())
            {
                if (inside.isEmpty() || inside.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock)
                {
                    continue;
                }

                if (test.test(inside) == false || hasRoomFor(player, inside) == false)
                {
                    continue;
                }

                int menuSlot = toMenuSlot(inv);

                if (menuSlot < 0)
                {
                    continue;
                }

                if (best == null || inside.getCount() > best.inside().getCount())
                {
                    best = new Candidate(inv, menuSlot, inside.copy());
                }
            }
        }

        return best;
    }

    private static boolean hasRoomFor(LocalPlayer player, ItemStack stack)
    {
        Inventory inventory = player.getInventory();

        for (int i = 0; i < 36; ++i)
        {
            ItemStack current = inventory.getItem(i);

            if (current.isEmpty())
            {
                return true;
            }

            if (ItemStack.isSameItemSameComponents(current, stack)
                    && current.getCount() < current.getMaxStackSize())
            {
                return true;
            }
        }

        return false;
    }

    private static int toMenuSlot(int invIndex)
    {
        if (invIndex >= 0 && invIndex <= 8)
        {
            return 36 + invIndex;
        }

        if (invIndex >= 9 && invIndex <= 35)
        {
            return invIndex;
        }

        return -1;
    }

    
    private static int playerInvToShulkerMenuSlot(int invIndex)
    {
        if (invIndex >= 0 && invIndex <= 8)
        {
            return 54 + invIndex;
        }

        if (invIndex >= 9 && invIndex <= 35)
        {
            return 18 + invIndex;
        }

        return -1;
    }

    private static boolean boxContentsChanged(ItemStack current)
    {
        if (current.isEmpty() || shulkerSnapshot.isEmpty())
        {
            return false;
        }

        var before = shulkerSnapshot.get(DataComponents.CONTAINER);
        var after = current.get(DataComponents.CONTAINER);
        return before != after && (before == null || before.equals(after) == false);
    }

    
    private static int menuSlotToInv(int menuSlot)
    {
        if (menuSlot >= 54 && menuSlot <= 62)
        {
            return menuSlot - 54;
        }

        if (menuSlot >= 27 && menuSlot <= 53)
        {
            return menuSlot - 18;
        }

        return -1;
    }

    



    public static void onServerSlot(int containerId, int slot, ItemStack stack)
    {
        if (state != State.CLOSING || containerId < 0
                || (containerId != expectedMenuId && containerId != lastMenuId))
        {
            return;
        }

        if (slot == sourceMenuSlot && stack.isEmpty())
        {
            serverSourceCleared = true;
        }

        
        
        if (slot == shulkerBoxMenuSlot && boxContentsChanged(stack))
        {
            serverSourceCleared = true;
        }

        if (slot == destinationMenuSlot && stack.isEmpty() == false
                && ItemStack.isSameItemSameComponents(stack, target))
        {
            serverDestinationFilled = true;
        }
    }

    public static void onServerContent(int containerId, java.util.List<ItemStack> items)
    {
        if (state != State.CLOSING || containerId < 0
                || (containerId != expectedMenuId && containerId != lastMenuId) || items == null)
        {
            return;
        }

        if (sourceMenuSlot >= 0 && sourceMenuSlot < items.size()
                && items.get(sourceMenuSlot).isEmpty())
        {
            serverSourceCleared = true;
        }

        if (destinationMenuSlot >= 0 && destinationMenuSlot < items.size()
                && items.get(destinationMenuSlot).isEmpty() == false
                && ItemStack.isSameItemSameComponents(items.get(destinationMenuSlot), target))
        {
            serverDestinationFilled = true;
        }

        if (shulkerBoxMenuSlot >= 0 && shulkerBoxMenuSlot < items.size()
                && boxContentsChanged(items.get(shulkerBoxMenuSlot)))
        {
            serverSourceCleared = true;
        }
    }

    
    private static void rollbackPrediction(LocalPlayer player)
    {
        if (player == null || serverSourceCleared || serverDestinationFilled)
        {
            return;
        }

        try
        {
            if (player.containerMenu instanceof ShulkerBoxMenu menu)
            {
                if (sourceMenuSlot >= 0 && sourceMenuSlot < menu.slots.size())
                {
                    menu.slots.get(sourceMenuSlot).set(sourceSnapshot.copy());
                }

                if (destinationMenuSlot >= 0 && destinationMenuSlot < menu.slots.size())
                {
                    menu.slots.get(destinationMenuSlot).set(destinationSnapshot.copy());
                }

                return;
            }

            if (destinationInvIndex >= 0)
            {
                player.getInventory().setItem(destinationInvIndex, destinationSnapshot.copy());
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void onClientTick(Minecraft ignored)
    {
        ++tick;
        Minecraft minecraft = Minecraft.getInstance();

        if (state == State.IDLE)
        {
            LocalPlayer idlePlayer = minecraft.player;

            if (followUpTest != null && idlePlayer == null)
            {
                followUpTest = null;
                followUpStacks = 0;
                return;
            }

            if (followUpTest != null && minecraft.gameMode != null
                    && tick >= cooldownUntil)
            {
                Predicate<ItemStack> nextTest = followUpTest;
                int nextStacks = followUpStacks;
                followUpTest = null;
                followUpStacks = 0;
                startExtraction(idlePlayer, nextTest, nextStacks);
            }

            return;
        }

        LocalPlayer player = minecraft.player;

        if (player == null || minecraft.gameMode == null)
        {
            abort("玩家离开世界");
            return;
        }

        switch (state)
        {
            case OPENING ->
            {
                if (minecraft.screen != null || player.containerMenu != player.inventoryMenu)
                {
                    abort("界面被占用，放弃本次取物");
                    return;
                }

                ItemStack shulker = player.getInventory().getItem(shulkerInvIndex);

                if (shulker.isEmpty() || shulker.getCount() != 1
                        || QuickShulkerBridge.open(shulker, shulkerMenuSlot) == false)
                {
                    abort("快捷潜影盒没有打开（检查 QuickShulker 是否启用快捷潜影盒）");
                    return;
                }

                ownsMenu = true;
                state = State.AWAITING_MENU;
                timer = 0;
            }
            case AWAITING_MENU ->
            {
                if (player.containerMenu instanceof ShulkerBoxMenu menu)
                {
                    if (expectedMenuId != menu.containerId)
                    {
                        expectedMenuId = menu.containerId;
                        lastMenuId = menu.containerId;
                        timer = 0;
                    }

                    
                    
                    
                    if (timer < MENU_SETTLE_TICKS)
                    {
                        ++timer;
                        return;
                    }

                    int source = findMenuSlot(menu, target);

                    if (source < 0)
                    {
                        abort("打开的潜影盒里找不到目标物品（可能被其他模组/玩家改动）");
                        return;
                    }

                    sourceMenuSlot = source;
                    shulkerBoxMenuSlot = playerInvToShulkerMenuSlot(shulkerInvIndex);
                    shulkerSnapshot = player.getInventory().getItem(shulkerInvIndex).copy();
                    sourceSnapshot = menu.slots.get(source).getItem().copy();

                    int destination = findDestination(menu, target);

                    if (destination < 0)
                    {
                        abort("背包里没有能完整放下一组 "
                                + target.getHoverName().getString() + " 的空位（快捷栏优先，其次主背包）");
                        return;
                    }

                    destinationMenuSlot = destination;
                    destinationInvIndex = menuSlotToInv(destination);
                    destinationSnapshot = menu.slots.get(destination).getItem().copy();
                    serverSourceCleared = false;
                    serverDestinationFilled = false;

                    
                    
                    
                    minecraft.gameMode.handleInventoryMouseClick(menu.containerId, source, 0,
                            ClickType.PICKUP, player);

                    if (menu.getCarried().isEmpty())
                    {
                        abort("第一下 PICKUP 没有把物品拿到光标上（服务端拒绝了这次点击）");
                        return;
                    }

                    minecraft.gameMode.handleInventoryMouseClick(menu.containerId, destination, 0,
                            ClickType.PICKUP, player);

                    if (menu.getCarried().isEmpty() == false)
                    {
                        abort("取物后鼠标光标上还有物品，放弃本次取物");
                        return;
                    }

                    
                    
                    state = State.CLOSING;
                    timer = 0;
                }
                else if (++timer > OPEN_TIMEOUT)
                {
                    abort("等待快捷潜影盒容器超时");
                }
            }
            case CLOSING ->
            {
                
                
                
                boolean confirmed = serverSourceCleared || serverDestinationFilled;

                if (confirmed == false)
                {
                    if (++timer > CLICK_CONFIRM_TICKS)
                    {
                        rollbackPrediction(player);
                        abort("服务端没有确认取物点击，已回滚客户端假物品");
                    }

                    return;
                }

                
                if (timer < CLOSE_AFTER_TICKS)
                {
                    ++timer;
                    return;
                }

                if (player.containerMenu == player.inventoryMenu)
                {
                    ownsMenu = false;

                    if (containsTarget(player))
                    {
                        finish();
                    }
                    else if (++timer > CLOSE_AFTER_TICKS + POST_CLOSE_SYNC_TICKS)
                    {
                        abort("服务端确认了点击，但背包里没有目标物品");
                    }
                }
                else
                {
                    if (timer == CLOSE_AFTER_TICKS)
                    {
                        
                        
                        
                        boolean gotItem = containsTarget(player);
                        forceCloseOwnedMenu();

                        if (gotItem)
                        {
                            finish();
                            return;
                        }
                    }

                    if (++timer > CLOSE_TIMEOUT)
                    {
                        abort("等待潜影盒关闭超时");
                    }
                }
            }
        }
    }

    private static int findDestination(ShulkerBoxMenu menu, ItemStack wanted)
    {
        
        
        
        LocalPlayer player = Minecraft.getInstance().player;

        if (player != null)
        {
            int selected = 54 + player.getInventory().getSelectedSlot();

            if (selected >= 54 && selected < 63
                    && findSlotWithRoom(menu, selected, selected + 1, wanted) >= 0)
            {
                return selected;
            }
        }

        
        
        int hotbar = findSlotWithRoom(menu, 54, 63, wanted);

        if (hotbar >= 0)
        {
            return hotbar;
        }

        return findSlotWithRoom(menu, 27, 54, wanted);
    }

    private static int findSlotWithRoom(ShulkerBoxMenu menu, int from, int to, ItemStack wanted)
    {
        int end = Math.min(to, menu.slots.size());

        
        for (int i = from; i < end; ++i)
        {
            if (menu.slots.get(i).getItem().isEmpty())
            {
                return i;
            }
        }

        for (int i = from; i < end; ++i)
        {
            ItemStack current = menu.slots.get(i).getItem();
            int room = current.getMaxStackSize() - current.getCount();

            if (ItemStack.isSameItemSameComponents(current, wanted) && room >= wanted.getCount())
            {
                return i;
            }
        }

        return -1;
    }

    private static int findMenuSlot(ShulkerBoxMenu menu, ItemStack wanted)
    {
        
        for (int i = 0; i < 27 && i < menu.slots.size(); ++i)
        {
            ItemStack stack = menu.slots.get(i).getItem();

            if (ItemStack.isSameItemSameComponents(stack, wanted))
            {
                return i;
            }
        }

        return -1;
    }

    private static boolean containsTarget(LocalPlayer player)
    {
        for (int i = 0; i < 36; ++i)
        {
            if (ItemStack.isSameItemSameComponents(player.getInventory().getItem(i), target))
            {
                return true;
            }
        }

        return ItemStack.isSameItemSameComponents(player.getOffhandItem(), target);
    }

    private static void finish()
    {
        int remainingStacks = extractionStacks - 1;
        Predicate<ItemStack> followTest = activeTest;

        preSupplyGuard = target.copy();
        preSupplyGuardCount = countMatching(Minecraft.getInstance().player, stack -> stack.is(target.getItem()));

        lastReason = "已从潜影盒取出 " + target.getHoverName().getString();
        ownsMenu = false;
        lastMenuId = -1;
        state = State.IDLE;
        target = ItemStack.EMPTY;
        shulkerMenuSlot = -1;
        shulkerInvIndex = -1;
        expectedMenuId = -1;
        sourceMenuSlot = -1;
        destinationMenuSlot = -1;
        destinationInvIndex = -1;
        serverSourceCleared = false;
        serverDestinationFilled = false;
        sourceSnapshot = ItemStack.EMPTY;
        destinationSnapshot = ItemStack.EMPTY;
        shulkerSnapshot = ItemStack.EMPTY;
        shulkerBoxMenuSlot = -1;
        extractionStacks = 0;
        activeTest = null;

        if (remainingStacks > 0 && followTest != null)
        {
            followUpStacks = remainingStacks;
            followUpTest = followTest;
        }

        cooldownUntil = tick + RETRY_COOLDOWN;
        XtweakLog.info("全局取物", "潜影盒", "{}", lastReason);
    }

    







    private static void forceCloseOwnedMenu()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null)
        {
            ownsMenu = false;
            expectedMenuId = -1;
            return;
        }

        var live = player.containerMenu;
        boolean liveIsPlayerMenu = live == null || live == player.inventoryMenu;
        int liveId = liveIsPlayerMenu ? -1 : live.containerId;

        
        
        int closeId = liveIsPlayerMenu ? lastMenuId : liveId;
        boolean ours = ownsMenu
                || (expectedMenuId >= 0 && liveId == expectedMenuId)
                || (closeId >= 0 && closeId == lastMenuId);

        if (ours == false || closeId < 0)
        {
            return;
        }

        try
        {
            if (minecraft.getConnection() != null)
            {
                minecraft.getConnection().send(new ServerboundContainerClosePacket(closeId));
            }
        }
        catch (Throwable ignored)
        {
        }

        if (liveIsPlayerMenu == false && player.containerMenu == live)
        {
            player.containerMenu = player.inventoryMenu;
        }

        if (minecraft.screen instanceof AbstractContainerScreen<?> screen
                && screen.getMenu() == live)
        {
            minecraft.setScreen(null);
        }

        ownsMenu = false;
        expectedMenuId = -1;
        lastMenuId = -1;
    }

    private static void abort(String reason)
    {
        forceCloseOwnedMenu();
        ownsMenu = false;
        expectedMenuId = -1;
        lastMenuId = -1;

        lastReason = reason;
        state = State.IDLE;
        preSupplyGuard = ItemStack.EMPTY;
        preSupplyGuardCount = 0;
        target = ItemStack.EMPTY;
        shulkerMenuSlot = -1;
        shulkerInvIndex = -1;
        sourceMenuSlot = -1;
        destinationMenuSlot = -1;
        destinationInvIndex = -1;
        serverSourceCleared = false;
        serverDestinationFilled = false;
        sourceSnapshot = ItemStack.EMPTY;
        destinationSnapshot = ItemStack.EMPTY;
        shulkerSnapshot = ItemStack.EMPTY;
        shulkerBoxMenuSlot = -1;
        extractionStacks = 0;
        activeTest = null;
        followUpStacks = 0;
        followUpTest = null;
        cooldownUntil = tick + FAIL_COOLDOWN;
        XtweakLog.info("全局取物", "潜影盒", "{}", lastReason);
    }

    private record Candidate(int invIndex, int menuSlot, ItemStack inside)
    {
    }

    
    private static final class QuickShulkerBridge
    {
        private static boolean checked;
        private static boolean available;
        private static java.lang.reflect.Method checkAndSend;
        private static java.lang.reflect.Method isOpenableItem;

        private static boolean available()
        {
            check();

            return available;
        }

        private static boolean open(ItemStack shulker, int menuSlot)
        {
            check();

            if (available == false)
            {
                return false;
            }

            try
            {
                Object result = checkAndSend.invoke(null, shulker, menuSlot);

                return result instanceof Boolean value && value;
            }
            catch (Throwable ignored)
            {
                return false;
            }
        }

        private static boolean isOpenable(ItemStack stack)
        {
            check();

            if (isOpenableItem != null)
            {
                try
                {
                    Object result = isOpenableItem.invoke(null, stack);

                    if (result instanceof Boolean value)
                    {
                        return value;
                    }
                }
                catch (Throwable ignored)
                {
                }
            }

            return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock;
        }

        private static void check()
        {
            if (checked)
            {
                return;
            }

            checked = true;

            try
            {
                Class<?> clientUtil = Class.forName("net.kyrptonaught.quickshulker.client.ClientUtil");
                checkAndSend = clientUtil.getMethod("CheckAndSend", ItemStack.class, int.class);

                try
                {
                    Class<?> util = Class.forName("net.kyrptonaught.quickshulker.api.Util");
                    isOpenableItem = util.getMethod("isOpenableItem", ItemStack.class);
                }
                catch (Throwable ignored)
                {
                }

                available = true;
            }
            catch (Throwable ignored)
            {
                available = false;
            }
        }
    }
}
