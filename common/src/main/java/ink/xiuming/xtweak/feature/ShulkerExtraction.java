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

/**
 * 从玩家背包里的潜影盒取物。
 *
 * <p>客户端不能直接改服务端的 ItemStack CONTAINER 组件，所以这里走
 * 「快捷潜影盒（QuickShulker）打开真实容器 → 快速移动一格 → 关闭」的服务端同步路径。
 * 状态机跨 tick 运行：找盒 → 发包开盒 → 等容器 → QUICK_MOVE → 关盒。
 * 一次只取一格；目标物品用完会自动扫描下一盒，不会因为某一盒空了就停。</p>
 */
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

    /**
     * 是否正在取物，或刚失败/刚成功后的短暂冷却。
     *
     * <p>LPCTools 在 search 返回 -1 时会立刻调用 disableTool；如果这里只判断
     * {@link #isBusy()}，冷却期间工具会被永久停用，表现就是“取一两次后不再取”。</p>
     */
    public static boolean isBusyOrCoolingDown()
    {
        return state != State.IDLE || tick < cooldownUntil;
    }

    /**
     * 是否应该提前补货：当前玩家背包里该物品总量 ≤「预填充阈值」。
     * 取完一组后记录当时的数量，避免 16 个一组的物品刚取完又立刻重复触发。
     */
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

        // 手里还有一叠材料时不要为了“预填充”反复开盒；开盒期间 LPCTools
        // 的流体清理会被打断，反而比手动拿一整叠慢。等手里这叠快用完再补。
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

    /** 取物期间玩家手里是否已经有同一种目标物品；有的话 LPCTools 可以继续清理。 */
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

    /**
     * 服务端为“我们从潜影盒取物”发来的开屏包是否应该被静默接管。
     *
     * <p>QuickShulker 的真实开盒流程会走原版 {@code ClientPacketListener#handleOpenScreen}，
     * 客户端会自动弹出 {@code ShulkerBoxScreen}。自动农夫/LPCTools 在后台运行时不能弹 UI，
     * 否则会打断玩家、也会让界面生命周期和自动点击互相干扰。这里只在**确实是我们发起**
     * 的取物期间接管，并且只接管潜影盒菜单类型，玩家自己开的箱子仍然正常显示。</p>
     */
    public static boolean shouldStealthOpen(MenuType<?> type)
    {
        return type == MenuType.SHULKER_BOX
                && (state == State.OPENING || state == State.AWAITING_MENU);
    }

    /**
     * 静默接管一个潜影盒菜单。调用方已经手工建好客户端菜单镜像，
     * 这里只更新状态，不再依赖 {@code Minecraft.screen}。
     */
    public static void onStealthMenuOpened(int containerId)
    {
        ownsMenu = true;
        expectedMenuId = containerId;
        lastMenuId = containerId;
        sourceMenuSlot = -1;
        state = State.AWAITING_MENU;
        timer = 0;
    }

    /** 静默接管失败（客户端无法构造菜单镜像）时走统一收尾，不要卡在等待界面。 */
    public static void onStealthOpenFailed(String reason)
    {
        abort(reason);
    }

    /** 兜底：如果某个界面路径仍然尝试显示我们的潜影盒菜单，就取消它。 */
    public static boolean shouldSuppressScreen(int containerId)
    {
        return state != State.IDLE && ownsMenu && containerId >= 0
                && (containerId == expectedMenuId || containerId == lastMenuId);
    }

    public static String lastReason()
    {
        return lastReason;
    }

    /**
     * 只查询潜影盒里有没有可以取出的目标物品，不打开容器、不排队。
     *
     * <p>给自动农商的“材料是否可用”预检查用：不能只看主背包/快捷栏，
     * 否则种子/食物/可可豆只在潜影盒里时会直接判定缺货，永远不再触发取物。</p>
     */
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

    /**
     * 尝试从潜影盒取一件满足条件的物品。
     *
     * @return true 表示「已经排上队」或「正在取」，调用方应把本轮当成 pending，不能当成缺货
     */
    public static boolean request(Predicate<ItemStack> test)
    {
        if (test == null || SupplySettings.shulkerEnabled() == false || QuickShulkerBridge.available() == false)
        {
            return false;
        }

        // 只有真正需要从潜影盒取物时才注册 tick；默认关闭时完全不产生 tick 开销
        install();

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null || minecraft.gameMode == null)
        {
            return false;
        }

        if (state != State.IDLE)
        {
            // 已经有一件在取：让调用方继续等，不要把它报成缺货
            return true;
        }

        // 上一轮多组取物还没走完时，外部请求只负责等，不能打断后续组数。
        if (followUpTest != null)
        {
            return true;
        }

        // 上一次如果没来得及把我们的潜影盒界面关掉，这里先收尾；
        // 否则后续所有请求都会因为“界面被占用”被拒绝，看起来像只取了一两次就停了。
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
            // 冷却期间如果目标物品还在某个潜影盒里，就告诉调用方“还在处理”，
            // 别让 LPCTools 把工具当成缺货直接停用。
            return findCandidate(player, test) != null;
        }

        // 上一次取物成功后，背包里至少已经有当时那么多目标物品；
        // 在消耗掉之前不再重复开盒。LPCTools 的 search 在某些容器状态下会
        // 连续返回 -1，没有这层保护就会一组一组把整个背包塞满。
        if (alreadySupplied(player, test))
        {
            return true;
        }

        // 新请求优先于上一轮预填充的后续组数，避免两个调用方同时排队。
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

        // 只扫描主背包 + 快捷栏；装备槽/副手不扫描，避免和换手逻辑打架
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

    /** PlayerInventory 下标 → ShulkerBoxMenu 里该玩家背包槽的下标。 */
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

    /** ShulkerBoxMenu 的玩家背包槽下标 → PlayerInventory 下标。 */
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

    /**
     * 服务端槽位包确认：只有服务端真的把源槽清空/目标槽填入，才算取物成功。
     * 这些方法由 {@code ShulkerStealthMixin} 在客户端网络包处理时调用。
     */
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

        // 盒子物品本身的组件变了 = 服务端确实把盒内物品搬走了。
        // 这个包客户端无法预测，不会被“客户端已同步”跳过，是比源槽/目标槽更可靠的确认。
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

    /** 服务端没有确认时，把客户端预测写进背包的假物品回滚掉。 */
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

                    // 菜单刚出现时服务端的 ContainerSetContent / stateId 可能还没同步完。
                    // 立刻点第一下会被服务端按“状态不一致”丢掉，客户端却已经预测成功，
                    // 随后关闭菜单就表现为“点击后背包里没有目标物品”。先等 2 tick。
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

                    // 只用 PICKUP×2：QuickShulker 的盒内取物是“槽 ↔ 指针”的精确搬运。
                    // 旧的 QUICK_MOVE 回退在两端各自推导落点，客户端以为取到了、服务端没搬，
                    // 正是“取一组就停/后面一直说背包里没有目标物品”的来源之一。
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

                    // 不要在同一 tick 里点完立刻关容器：服务端要先处理两次点击，
                    // 否则第二只潜影盒开始容易出现“关了但东西没到背包”的错位。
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
                // 只认服务端发回来的槽位更新，不认客户端预测。
                // 客户端预测会在服务端拒绝点击时仍显示“物品已在背包里”，即假物品；
                // 如果此时关闭菜单，后续自动农夫/LPCTools 会一直把假物品当成真的。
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

                // 点击后先等几 tick 再关，给服务端处理两次点击和同步盒内组件的时间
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
                        // 服务端已经确认取物，客户端也拿到了物品。此时不必再等服务端
                        // 回“关闭菜单”的包：主动发关闭并复位本地菜单，立即收尾。
                        // 之前要等 containerMenu 变回 inventoryMenu，会多出 1~2 秒停顿。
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
        // ShulkerBoxMenu: 0~26 潜影盒，27~53 主背包，54~62 快捷栏。
        // 优先当前选中的快捷栏槽：取出来会直接拿在手上，LPCTools 在开盒期间
        // 仍能判定“手里有目标物品”，不会因为空手把流体清理整段暂停。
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

        // 其次任意快捷栏空位，最后主背包；只选能“完整放下这一组”的目标，
        // 避免点完第二下光标还留着一半，导致后续状态错位。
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

        // 先找空槽，再找同物品且有足够空间的堆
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
        // 只从潜影盒自己的 0~26 格取；别把玩家背包里已有的物品当成来源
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

    /**
     * 强制收尾我们自己打开的潜影盒菜单。
     *
     * <p>QuickShulker 的菜单关闭有时只复位了屏幕、服务端/客户端 currentScreenHandler
     * 还挂着，后续 request 会一直以为“界面被占用”而拒绝，表现就是取一两组后必须
     * 手动再开一次潜影盒才恢复。这里按 UniTerm 的处理方式主动发关闭包并复位本地菜单；
     * 只处理确认属于本功能的菜单，绝不碰玩家自己开的容器。</p>
     */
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

        // 客户端 currentScreenHandler 可能已经被复位成背包菜单，但服务端还挂着
        // 上一次开的盒菜单。所以即使 live 是背包菜单，也要用 lastMenuId 补发关闭包。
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

    /** 通过反射调用 QuickShulker，避免把 QuickShulker 变成硬依赖。 */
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
