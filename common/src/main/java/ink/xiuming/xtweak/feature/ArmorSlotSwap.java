package ink.xiuming.xtweak.feature;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;


public final class ArmorSlotSwap
{
    public static final int INVENTORY_MENU_ID = InventoryMenu.CONTAINER_ID;

    public static final String OWNER_ELYTRA_DURABILITY = "elytraDurability";

    public static final String OWNER_PIGLIN_GOLD_ARMOR = "piglinGoldArmor";

    public static final String OWNER_ELYTRA_AUTO_SWITCH = "elytraDurabilityAutoSwitch";

    public static final String OWNER_ELYTRA_BOUNCE_SWITCH = "elytraBounceSwitch";

    public static final int PRIORITY_ELYTRA_AUTO_SWITCH = 100;

    public static final int PRIORITY_ELYTRA_DURABILITY = 50;

    public static final int PRIORITY_ELYTRA_BOUNCE_SWITCH = 50;

    public static final int PRIORITY_PIGLIN_GOLD_ARMOR = 10;

    public static final int PRIORITY_UNKNOWN = 0;

    private static final long PROBE_WINDOW_MS = 300L;

    private static final Map<EquipmentSlot, Entry> ENTRIES = new EnumMap<>(EquipmentSlot.class);

    private static final int MAX_RELEASE_FAILURES = 3;

    private static final int RESTORE_RETRIES = 5;

    private static final int RESTORE_RETRY_INTERVAL_TICKS = 1;


    private static long probeDeadline;

    private static long probeArmedAt;

    private static int probeMenuSlot = -1;
    private static int probeContainerId = -1;
    private static int probeStateId = -1;

    private static String probeTag = "换甲";

    private static int probeContentCount;
    private static int probeSlotCount;
    private static int probeOtherCount;

    private static String probeLastChest = "?";

    private ArmorSlotSwap()
    {
    }

    private static final class Entry
    {
        final EquipmentSlot slot;
        final int menuSlot;
        final Item target;

        final String owner;

        int bufferHotbar = -1;

        int sourceMain = -1;
        ItemStack original = ItemStack.EMPTY;
        boolean equipped;

        int failures;

        int restoreFailures;

        int restoreCooldown;

        boolean restoreDebt;

        boolean flightCritical;

        Entry(EquipmentSlot slot, int menuSlot, Item target, String owner)
        {
            this.slot = slot;
            this.menuSlot = menuSlot;
            this.target = target;
            this.owner = owner == null ? "unknown" : owner;
        }
    }


    public static int armorMenuSlot(EquipmentSlot slot)
    {
        if (slot == null)
        {
            return -1;
        }

        return switch (slot)
        {
            case HEAD -> InventoryMenu.ARMOR_SLOT_START;
            case CHEST -> InventoryMenu.ARMOR_SLOT_START + 1;
            case LEGS -> InventoryMenu.ARMOR_SLOT_START + 2;
            case FEET -> InventoryMenu.ARMOR_SLOT_START + 3;
            default -> -1;
        };
    }


    public static boolean swapChestWithInventory(LocalPlayer player, int inventoryIndex)
    {
        if (player == null || player.containerMenu == null || net.minecraft.client.Minecraft.getInstance().gameMode == null)
        {
            return false;
        }

        if (player.containerMenu != player.inventoryMenu)
        {
            return false;
        }

        if (player.containerMenu.getCarried().isEmpty() == false)
        {
            return false;
        }

        int menuSlot = inventoryMenuSlotOf(inventoryIndex);

        if (menuSlot < 0)
        {
            return false;
        }

        int chestSlot = armorMenuSlot(EquipmentSlot.CHEST);

        try
        {
            if (inventoryIndex < 9)
            {
                net.minecraft.client.Minecraft.getInstance().gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, chestSlot,
                        inventoryIndex, ClickType.SWAP, player);

                return true;
            }

            net.minecraft.client.Minecraft.getInstance().gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, menuSlot, 0,
                    ClickType.PICKUP, player);
            net.minecraft.client.Minecraft.getInstance().gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, chestSlot, 0,
                    ClickType.PICKUP, player);
            net.minecraft.client.Minecraft.getInstance().gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, menuSlot, 0,
                    ClickType.PICKUP, player);

            return true;
        }
        catch (Throwable e)
        {
            XtweakLog.error("鞘翅自动换装", "换装失败", "SWAP 抛出异常", e);

            return false;
        }
    }

    public static boolean unequipChestToInventory(LocalPlayer player)
    {
        if (player == null || player.containerMenu == null || net.minecraft.client.Minecraft.getInstance().gameMode == null)
        {
            return false;
        }

        if (player.containerMenu != player.inventoryMenu)
        {
            return false;
        }

        if (player.getItemBySlot(EquipmentSlot.CHEST).isEmpty())
        {
            return true;
        }

        int empty = findEmptyInventorySlot(player);

        if (empty < 0)
        {
            return false;
        }

        return swapChestWithInventory(player, empty);
    }

    public static boolean isActive(EquipmentSlot slot)
    {
        return slot != null && ENTRIES.containsKey(slot);
    }

    public static boolean isActive(EquipmentSlot slot, String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry != null && entry.owner.equals(owner);
    }

    public static String ownerOf(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry == null ? null : entry.owner;
    }

    public static boolean hasAny()
    {
        return ENTRIES.isEmpty() == false;
    }

    public static boolean hasAny(String owner)
    {
        for (Entry entry : ENTRIES.values())
        {
            if (entry.owner.equals(owner))
            {
                return true;
            }
        }

        return false;
    }

    public static int bufferSlotOf(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry == null ? -1 : entry.bufferHotbar;
    }

    public static boolean adoptLedger(EquipmentSlot slot, String newOwner, String expectedHolder)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || newOwner == null)
        {
            return false;
        }

        if (expectedHolder != null && entry.owner.equals(expectedHolder) == false)
        {
            return false;
        }

        Entry adopted = new Entry(entry.slot, entry.menuSlot, entry.target, newOwner);
        adopted.original = entry.original;
        adopted.equipped = entry.equipped;
        adopted.restoreDebt = entry.restoreDebt;
        adopted.flightCritical = entry.flightCritical;

        ENTRIES.put(slot, adopted);

        XtweakLog.tagged("换甲", "[过户] {} 槽的账从 {} 移交给 {}（目标={}，原装备快照={}，格号已清空）",
                slot, entry.owner, newOwner, itemId(entry.target),
                entry.original.isEmpty() ? "无" : itemId(entry.original));

        return true;
    }

    public static Item targetOf(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry == null ? null : entry.target;
    }

    public static ItemStack originalOf(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry == null ? ItemStack.EMPTY : entry.original;
    }

    public static boolean isEquipped(LocalPlayer player, EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry != null && player != null && player.getItemBySlot(slot).is(entry.target);
    }


    public static int priorityOf(String owner)
    {
        if (OWNER_ELYTRA_AUTO_SWITCH.equals(owner))
        {
            return PRIORITY_ELYTRA_AUTO_SWITCH;
        }

        if (OWNER_ELYTRA_DURABILITY.equals(owner))
        {
            return PRIORITY_ELYTRA_DURABILITY;
        }

        if (OWNER_ELYTRA_BOUNCE_SWITCH.equals(owner))
        {
            return PRIORITY_ELYTRA_BOUNCE_SWITCH;
        }

        if (OWNER_PIGLIN_GOLD_ARMOR.equals(owner))
        {
            return PRIORITY_PIGLIN_GOLD_ARMOR;
        }

        return PRIORITY_UNKNOWN;
    }

    public static int priorityOfSlot(EquipmentSlot slot)
    {
        String owner = ownerOf(slot);

        return owner == null ? PRIORITY_UNKNOWN : priorityOf(owner);
    }

    public static boolean holdsRestoreDebt(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry != null && entry.restoreDebt;
    }

    public static boolean isRestoreCoolingDown(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry != null && entry.restoreCooldown > 0;
    }

    public static boolean isFlightCritical(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry != null && entry.flightCritical;
    }

    public static void markRestoreDebt(EquipmentSlot slot, String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry != null && entry.owner.equals(owner))
        {
            entry.restoreDebt = true;
        }
    }

    public static void markFlightCritical(EquipmentSlot slot, String owner, boolean value)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry != null && entry.owner.equals(owner))
        {
            entry.flightCritical = value;
        }
    }

    public static boolean canPreempt(EquipmentSlot slot, String requester)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || entry.owner.equals(requester))
        {
            return true;
        }

        if (isGlideOwner(requester) && isGlideOwner(entry.owner))
        {
            return true;
        }

        if (entry.restoreDebt || entry.flightCritical)
        {
            return false;
        }

        return priorityOf(requester) > priorityOf(entry.owner);
    }

    private static boolean isGlideOwner(String owner)
    {
        return OWNER_ELYTRA_DURABILITY.equals(owner) || OWNER_ELYTRA_AUTO_SWITCH.equals(owner);
    }

    public static boolean preempt(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String requester)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || entry.owner.equals(requester))
        {
            return true;
        }

        if (canPreempt(slot, requester) == false)
        {
            XtweakLog.once("armorSlotSwap.preemptRefused." + slot + "." + entry.owner,
                    "换甲", "优先级仲裁",
                    "{} 想接管 {} 槽，但这个槽的账属于 {}（优先级 {}，{}）—— 按 owner 优先级规则不抢",
                    requester, slot, entry.owner, priorityOf(entry.owner),
                    entry.restoreDebt ? "欠一次还原" : (entry.flightCritical ? "飞行关键装备" : "无还原债"));

            return false;
        }

        boolean released = release(player, gameMode, slot, entry.owner);

        XtweakLog.tagged("换甲", "[优先级] {}（优先级 {}）接管 {} 槽：先收尾 {} 的账（优先级 {}）→ {}",
                requester, priorityOf(requester), slot, entry.owner, priorityOf(entry.owner),
                released ? "已还原并清账" : "收尾失败，这一刻不接管");

        return released;
    }


    public static boolean canClick(LocalPlayer player)
    {
        if (player == null || player.containerMenu == null)
        {
            return false;
        }

        if (player.containerMenu != player.inventoryMenu)
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null)
        {
            return false;
        }

        if (isPlayerInteracting(player, minecraft))
        {
            return false;
        }

        return FarmHotbarSupply.claimedThisTick() == false;
    }

    private static boolean isPlayerInteracting(LocalPlayer player, Minecraft minecraft)
    {
        if (minecraft.screen == null)
        {
            return false;
        }

        return player.containerMenu.getCarried().isEmpty() == false;
    }


    public static boolean prepare(LocalPlayer player, MultiPlayerGameMode gameMode,
            EquipmentSlot slot, Item target, String owner)
    {
        int menuSlot = armorMenuSlot(slot);

        if (player == null || gameMode == null || target == null || menuSlot < 0)
        {
            return false;
        }

        Entry existing = ENTRIES.get(slot);

        if (existing != null)
        {
            if (existing.owner.equals(owner) == false)
            {
                XtweakLog.once("armorSlotSwap.foreignLedger." + slot.getName() + "." + owner,
                        "换甲", "记账",
                        "{} 槽已经被功能 {} 占用（{} 的换甲还没收尾），{} 这一刻不抢这个槽",
                        slot, existing.owner, existing.target, owner);

                return false;
            }

            if (existing.target == target)
            {
                return true;
            }

            release(player, gameMode, slot, owner);
        }

        int source = findInventorySlotFor(player, slot, target);

        if (source < 0)
        {
            return false;
        }

        Entry entry = new Entry(slot, menuSlot, target, owner);
        entry.bufferHotbar = source;
        entry.sourceMain = source;
        ENTRIES.put(slot, entry);

        return true;
    }

    public static boolean equip(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || player == null || gameMode == null)
        {
            return false;
        }

        if (player.getItemBySlot(slot).is(entry.target))
        {
            entry.equipped = true;

            return true;
        }

        if (canClick(player) == false)
        {
            return false;
        }

        int source = findInventorySlotFor(player, slot, entry.target);

        if (source < 0)
        {
            XtweakLog.once("armorSlotSwap.bufferLost", "换甲", "换上装备",
                    "背包里已经找不到 {} 了（背包被动过），本次换甲放弃", entry.target);

            return false;
        }

        entry.bufferHotbar = source;
        entry.original = player.getItemBySlot(slot).copy();

        if (cursorEquipFrom(player, gameMode, entry, source))
        {
            entry.equipped = true;

            return true;
        }

        if (hotbarSwapEquip(player, gameMode, entry, source))
        {
            entry.equipped = true;

            return true;
        }

        entry.equipped = false;
        XtweakLog.once("armorSlotSwap.equipFailed", "换甲", "换上装备",
                "换甲点击没有生效（目标槽 {} 不接受的物品，或服务端拒绝了这次点击）", slot);

        return false;
    }

    public static boolean unequip(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        return restoreChest(player, gameMode, slot, owner);
    }

    public static boolean restoreChest(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || player == null || gameMode == null || entry.owner.equals(owner) == false)
        {
            return false;
        }

        if (player.getItemBySlot(slot).is(entry.target) == false)
        {
            entry.equipped = false;
            entry.restoreFailures = 0;

            return true;
        }

        if (canClick(player) == false)
        {
            XtweakLog.once("armorSlotSwap.restoreNoClick", logTag(owner), "换回",
                    "现在不能发容器点击，{} 槽的换回留到下一刻", slot);

            return false;
        }

        if (entry.restoreCooldown > 0)
        {
            --entry.restoreCooldown;

            return false;
        }

        if (canClick(player) == false)
        {
            return false;
        }

        if (player.getItemBySlot(slot).is(entry.target) == false)
        {
            entry.equipped = false;
            entry.restoreFailures = 0;
            entry.restoreCooldown = 0;

            return true;
        }

        int originalIndex = entry.original.isEmpty()
                ? -1
                : findSnapshotSlot(player, entry.original, -1);
        boolean originalWearable = originalIndex >= 0
                && player.isEquippableInSlot(player.getInventory().getItem(originalIndex), slot);

        if (originalWearable)
        {
            if (cursorEquipFrom(player, gameMode, entry, originalIndex))
            {
                if (matchesSnapshot(player.getItemBySlot(slot), entry.original))
                {
                    entry.equipped = false;
                    entry.restoreFailures = 0;
                    entry.restoreCooldown = 0;

                    XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽换回成功"
                                    + "（背包内直传，未经过快捷栏）：装备槽={}",
                            slot, itemId(player.getItemBySlot(slot)));

                    return true;
                }

                ++entry.restoreFailures;
                entry.restoreCooldown = RESTORE_RETRY_INTERVAL_TICKS;

                return false;
            }
        }
        else if (cursorTakeOffToEmpty(player, gameMode, entry))
        {
            entry.equipped = false;
            entry.restoreFailures = 0;
            entry.restoreCooldown = 0;

            XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽已脱下 {}（背包内直传，未经过快捷栏）；"
                            + "没有找到可还原的原装备（可能玩家原本就没戴，或已被移出背包）—— 保持空槽",
                    slot, itemId(entry.target));

            return true;
        }

        if (carried(player).isEmpty() == false)
        {
            return false;
        }

        originalIndex = entry.original.isEmpty() ? -1 : findSnapshotSlot(player, entry.original, -1);
        originalWearable = originalIndex >= 0
                && player.isEquippableInSlot(player.getInventory().getItem(originalIndex), slot);

        int dump = findEmptyHotbarSlot(player, slot);

        if (dump < 0)
        {
            dump = findEmptyInventorySlot(player);

            if (dump < 0)
            {
                XtweakLog.once("armorSlotSwap.noRoom." + slot.getName(), logTag(owner), "换回",
                        "背包里一个空格都没有：无法把 {} 从 {} 槽上脱下来，保持现状（请腾出一个空位）",
                        itemId(player.getItemBySlot(slot)), slot);

                return false;
            }
        }

        int dumpButton = dump < 9 ? dump : -1;

        if (dumpButton < 0)
        {
            XtweakLog.once("armorSlotSwap.noHotbarRoom." + slot.getName(), logTag(owner), "换回",
                    "快捷栏 9 格都占着，无法把 {} 从 {} 槽上脱下来，保持现状（请腾出一个快捷栏格）",
                    itemId(player.getItemBySlot(slot)), slot);

            return false;
        }

        if (click(gameMode, player, entry.menuSlot, dumpButton, owner) == false)
        {
            entry.restoreCooldown = RESTORE_RETRY_INTERVAL_TICKS;

            return false;
        }

        if (player.getItemBySlot(slot).isEmpty() == false)
        {
            ++entry.restoreFailures;
            entry.restoreCooldown = RESTORE_RETRY_INTERVAL_TICKS;

            if (entry.restoreFailures >= RESTORE_RETRIES)
            {
                XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽连续 {} 次脱不下 {}，"
                                + "放弃还原（保持现状，请手动处理）",
                        slot, entry.restoreFailures, itemId(entry.target));

                ENTRIES.remove(slot);
            }

            return false;
        }

        if (originalWearable == false)
        {
            entry.equipped = false;
            entry.restoreFailures = 0;
            entry.restoreCooldown = 0;

            XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽已脱下 {}；"
                            + "没有找到可还原的原装备（可能玩家原本就没戴，或已被移出背包）—— 保持空槽",
                    slot, itemId(entry.target));

            return true;
        }

        int originalMenuSlot = originalIndex < 9
                ? InventoryMenu.USE_ROW_SLOT_START + originalIndex
                : originalIndex;

        if (originalIndex >= 9)
        {
            if (click(gameMode, player, originalMenuSlot, dumpButton, owner) == false)
            {
                entry.restoreCooldown = RESTORE_RETRY_INTERVAL_TICKS;

                return false;
            }

            originalMenuSlot = InventoryMenu.USE_ROW_SLOT_START + dumpButton;
        }

        if (click(gameMode, player, entry.menuSlot,
                originalIndex < 9 ? originalIndex : dumpButton, owner) == false)
        {
            entry.restoreCooldown = RESTORE_RETRY_INTERVAL_TICKS;

            return false;
        }

        if (matchesSnapshot(player.getItemBySlot(slot), entry.original))
        {
            entry.equipped = false;
            entry.restoreFailures = 0;
            entry.restoreCooldown = 0;

            XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽换回成功：装备槽={}",
                    slot, itemId(player.getItemBySlot(slot)));

            return true;
        }

        ++entry.restoreFailures;
        entry.restoreCooldown = RESTORE_RETRY_INTERVAL_TICKS;

        if (entry.restoreFailures >= RESTORE_RETRIES)
        {
            XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽连续 {} 次换回没成功"
                            + "（装备槽={}），放弃还原（保持现状）",
                    slot, entry.restoreFailures, itemId(player.getItemBySlot(slot)));

            ENTRIES.remove(slot);
        }

        return false;
    }

    public static boolean putTargetBackOn(LocalPlayer player, MultiPlayerGameMode gameMode,
            EquipmentSlot slot, String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || player == null || gameMode == null || entry.owner.equals(owner) == false)
        {
            return false;
        }

        if (player.getItemBySlot(slot).is(entry.target))
        {
            return true;
        }

        if (canClick(player) == false)
        {
            return false;
        }

        int found = findInventorySlotFor(player, slot, entry.target);

        if (found < 0)
        {
            return false;
        }

        if (cursorEquipFrom(player, gameMode, entry, found))
        {
            return true;
        }

        if (carried(player).isEmpty() == false)
        {
            return false;
        }

        found = findInventorySlotFor(player, slot, entry.target);

        if (found < 0)
        {
            return false;
        }

        if (found < 9)
        {
            try
            {
                gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, entry.menuSlot, found,
                        ClickType.SWAP, player);
            }
            catch (RuntimeException e)
            {
                XtweakLog.once("armorSlotSwap.putBackFailed", logTag(entry.owner), "换回",
                        "把 {} 放回 {} 槽时抛异常，请手动确认: {}", itemId(entry.target), slot, e.toString());

                return false;
            }

            return player.getItemBySlot(slot).is(entry.target);
        }

        int empty = findEmptyHotbarSlot(player, slot);

        if (empty < 0)
        {
            return false;
        }

        try
        {
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, found, empty, ClickType.SWAP, player);
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, entry.menuSlot, empty, ClickType.SWAP, player);
        }
        catch (RuntimeException e)
        {
            XtweakLog.once("armorSlotSwap.putBackFailed", logTag(entry.owner), "换回",
                    "把 {} 放回 {} 槽时抛异常，请手动确认: {}", itemId(entry.target), slot, e.toString());

            return false;
        }

        return player.getItemBySlot(slot).is(entry.target);
    }

    private static boolean verifyRestored(LocalPlayer player, EquipmentSlot slot, Entry entry)
    {
        return player.getItemBySlot(slot).is(entry.target) == false;
    }

    private static boolean restoreSafeState(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            Entry entry, int attempt)
    {
        ItemStack worn = player.getItemBySlot(slot);

        if (worn.isEmpty() == false)
        {
            return true;
        }

        ItemStack bufferStack = player.getInventory().getItem(entry.bufferHotbar);

        XtweakLog.tagged(logTag(entry.owner), "gameTime=- [回滚] {} 槽是空的（第 {} 次尝试后），"
                        + "账本格第 {} 格={} —— 立即恢复，绝不裸奔",
                slot, attempt, entry.bufferHotbar + 1, itemId(bufferStack));

        if (bufferStack.isEmpty() || canClick(player) == false)
        {
            return false;
        }

        if (entry.bufferHotbar >= 9 && cursorPlaceIntoArmor(player, gameMode, entry, entry.bufferHotbar))
        {
            boolean safe = player.getItemBySlot(slot).isEmpty() == false;

            XtweakLog.tagged(logTag(entry.owner), "gameTime=- [回滚] {} 槽回滚{}（背包内直传）：现在装备槽={}",
                    slot, safe ? "成功" : "仍未成功", itemId(player.getItemBySlot(slot)));

            return safe;
        }

        try
        {
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, entry.menuSlot, entry.bufferHotbar,
                    ClickType.SWAP, player);
        }
        catch (RuntimeException e)
        {
            XtweakLog.once("armorSlotSwap.rollbackFailed", logTag(entry.owner), "回滚",
                    "回滚点击抛异常（服务端可能拒绝），请手动检查 {} 槽: {}", slot, e.toString());

            return false;
        }

        boolean safe = player.getItemBySlot(slot).isEmpty() == false;

        XtweakLog.tagged(logTag(entry.owner), "gameTime=- [回滚] {} 槽回滚{}：现在装备槽={}，账本格第 {} 格={}",
                slot, safe ? "成功" : "仍未成功", itemId(player.getItemBySlot(slot)),
                entry.bufferHotbar + 1, itemId(player.getInventory().getItem(entry.bufferHotbar)));

        return safe;
    }

    public static boolean enforceInvariant(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || player == null || gameMode == null || entry.owner.equals(owner) == false)
        {
            return false;
        }

        if (player.getItemBySlot(slot).isEmpty() == false)
        {
            return false;
        }

        if (player.getInventory().getItem(entry.bufferHotbar).isEmpty())
        {
            return false;
        }

        XtweakLog.tagged(logTag(owner), "gameTime=- [不变量] 检测到 {} 槽为空、缓冲格第 {} 格={} —— "
                        + "判定为换甲中间态，立即恢复",
                slot, entry.bufferHotbar + 1, itemId(player.getInventory().getItem(entry.bufferHotbar)));

        return restoreSafeState(player, gameMode, slot, entry, 0);
    }

    public static boolean release(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null)
        {
            return true;
        }

        if (entry.owner.equals(owner) == false)
        {
            return false;
        }

        if (player == null || gameMode == null)
        {
            ENTRIES.remove(slot);

            return false;
        }

        if (canClick(player) == false)
        {
            return false;
        }

        enforceInvariant(player, gameMode, slot, owner);

        boolean ok = true;

        if (player.getItemBySlot(slot).is(entry.target))
        {
            if (isRestoreCoolingDown(slot))
            {
                return false;
            }

            ok = restoreChest(player, gameMode, slot, owner);
        }


        if (ok)
        {
            ENTRIES.remove(slot);

            return true;
        }

        if (player.getItemBySlot(slot).is(entry.target))
        {
            XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽这一轮换回失败，但 {} 仍在身上 —— "
                            + "保持现状（能继续滑翔），账本留着等下一刻重试",
                    slot, itemId(entry.target));
        }

        entry.failures++;

        if (entry.failures >= MAX_RELEASE_FAILURES)
        {
            ENTRIES.remove(slot);
            XtweakLog.once("armorSlotSwap.releaseGaveUp", "换甲", "收尾换甲",
                    "{} 槽连续 {} 次还原失败（缓冲格被换成了穿不上的东西 / 服务端拒绝点击），"
                            + "已放弃这次还原；物品都在背包里，请手动换回", slot, entry.failures);
        }
        else
        {
            XtweakLog.debug("换甲", "收尾换甲", "{} 槽还原失败第 {} 次，下一刻重试",
                    slot, entry.failures);
        }

        return false;
    }

    public static void releaseAll(LocalPlayer player, MultiPlayerGameMode gameMode, String owner)
    {
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            if (isActive(slot, owner))
            {
                release(player, gameMode, slot, owner);
            }
        }
    }

    public static void forgetAll(String owner)
    {
        ENTRIES.values().removeIf(entry -> entry.owner.equals(owner));
    }

    public static boolean forget(EquipmentSlot slot, String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || entry.owner.equals(owner) == false)
        {
            return false;
        }

        ENTRIES.remove(slot);

        return true;
    }


    private static int findFreeHotbarSlotFor(LocalPlayer player, EquipmentSlot self, Item target)
    {
        for (int i = 0; i < 9; ++i)
        {
            if (isBufferOfOther(self, i))
            {
                continue;
            }

            if (player.getInventory().getItem(i).is(target))
            {
                return i;
            }
        }

        return -1;
    }

    private static int findMainInventorySlotFor(LocalPlayer player, EquipmentSlot self, Item target)
    {
        for (int i = 9; i < 36; ++i)
        {
            if (isBufferOfOther(self, i))
            {
                continue;
            }

            ItemStack stack = player.getInventory().getItem(i);

            if (stack.isEmpty() == false && stack.is(target))
            {
                return i;
            }
        }

        return -1;
    }

    private static int findSnapshotSlot(LocalPlayer player, ItemStack snapshot, int excludeSlot)
    {
        if (snapshot == null || snapshot.isEmpty())
        {
            return -1;
        }

        Inventory inventory = player.getInventory();

        for (int i = 0; i < 36; ++i)
        {
            if (i == excludeSlot)
            {
                continue;
            }

            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty())
            {
                continue;
            }

            if (matchesSnapshot(stack, snapshot))
            {
                return i;
            }
        }

        return -1;
    }

    private static boolean matchesSnapshot(ItemStack stack, ItemStack snapshot)
    {
        if (stack.isEmpty() || snapshot.isEmpty())
        {
            return false;
        }

        if (stack.is(snapshot.getItem()) == false)
        {
            return false;
        }

        return componentsWithoutDamage(stack).equals(componentsWithoutDamage(snapshot));
    }

    private static Map<DataComponentType<?>, ?> componentsWithoutDamage(ItemStack stack)
    {
        Map<DataComponentType<?>, Object> kept = new HashMap<>();

        for (DataComponentType<?> type : stack.getComponents().keySet())
        {
            if (type == DataComponents.DAMAGE || type == DataComponents.MAX_DAMAGE)
            {
                continue;
            }

            kept.put(type, stack.getComponents().get(type));
        }

        return kept;
    }

    private static int findEmptyHotbarSlot(LocalPlayer player, EquipmentSlot self)
    {
        for (int i = 0; i < 9; ++i)
        {
            if (isBufferOfOther(self, i))
            {
                continue;
            }

            if (player.getInventory().getItem(i).isEmpty())
            {
                return i;
            }
        }

        return -1;
    }

    private static int findEmptyInventorySlot(LocalPlayer player)
    {
        for (int i = 0; i < 36; ++i)
        {
            if (player.getInventory().getItem(i).isEmpty())
            {
                return i;
            }
        }

        return -1;
    }

    private static int pickBufferSlot(LocalPlayer player, EquipmentSlot self)
    {
        int selected = player.getInventory().getSelectedSlot();

        for (int i = 8; i >= 0; --i)
        {
            if (i == selected || isBufferOfOther(self, i))
            {
                continue;
            }

            if (player.getInventory().getItem(i).isEmpty())
            {
                return i;
            }
        }

        for (int i = 8; i >= 0; --i)
        {
            if (i == selected || isBufferOfOther(self, i))
            {
                continue;
            }

            return i;
        }

        return -1;
    }

    public static boolean equipFromHotbar(LocalPlayer player, MultiPlayerGameMode gameMode,
            EquipmentSlot slot, int hotbar, String owner)
    {
        int menuSlot = armorMenuSlot(slot);

        if (player == null || gameMode == null || menuSlot < 0 || hotbar < 0 || hotbar > 8)
        {
            return false;
        }

        if (ENTRIES.containsKey(slot))
        {
            return false;
        }

        ItemStack stack = player.getInventory().getItem(hotbar);

        if (stack.isEmpty() || player.isEquippableInSlot(stack, slot) == false)
        {
            return false;
        }

        Entry entry = new Entry(slot, menuSlot, stack.getItem(), owner);
        entry.bufferHotbar = hotbar;
        entry.sourceMain = -1;
        ENTRIES.put(slot, entry);

        if (equip(player, gameMode, slot))
        {
            return true;
        }

        ENTRIES.remove(slot);

        return false;
    }

    public static boolean isBufferOfOther(EquipmentSlot self, int hotbar)
    {
        for (Entry entry : ENTRIES.values())
        {
            if (entry.slot != self && entry.bufferHotbar == hotbar)
            {
                return true;
            }
        }

        return false;
    }


    private static ItemStack carried(LocalPlayer player)
    {
        AbstractContainerMenu menu = player == null ? null : player.containerMenu;

        return menu == null ? ItemStack.EMPTY : menu.getCarried();
    }

    private static int inventoryMenuSlotOf(int inventoryIndex)
    {
        if (inventoryIndex < 0)
        {
            return -1;
        }

        if (inventoryIndex < 9)
        {
            return InventoryMenu.USE_ROW_SLOT_START + inventoryIndex;
        }

        if (inventoryIndex < 36)
        {
            return inventoryIndex;
        }

        if (inventoryIndex == 40)
        {
            return InventoryMenu.SHIELD_SLOT;
        }

        return -1;
    }

    private static int findInventorySlotFor(LocalPlayer player, EquipmentSlot self, Item item)
    {
        for (int i = 9; i < 36; ++i)
        {
            if (isBufferOfOther(self, i))
            {
                continue;
            }

            if (player.getInventory().getItem(i).is(item))
            {
                return i;
            }
        }

        for (int i = 0; i < 9; ++i)
        {
            if (isBufferOfOther(self, i))
            {
                continue;
            }

            if (player.getInventory().getItem(i).is(item))
            {
                return i;
            }
        }

        return -1;
    }

    private static int findEmptyMainInventorySlot(LocalPlayer player, EquipmentSlot self)
    {
        for (int i = 9; i < 36; ++i)
        {
            if (isBufferOfOther(self, i))
            {
                continue;
            }

            if (player.getInventory().getItem(i).isEmpty())
            {
                return i;
            }
        }

        return -1;
    }

    private static boolean abortCursor(LocalPlayer player, MultiPlayerGameMode gameMode, Entry entry,
            int sourceIndex, Item target)
    {
        normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);

        boolean ok = player.getItemBySlot(entry.slot).is(target) && carried(player).isEmpty();

        if (ok)
        {
            entry.bufferHotbar = sourceIndex;
        }

        return ok;
    }

    private static boolean cursorEquipFrom(LocalPlayer player, MultiPlayerGameMode gameMode, Entry entry,
            int sourceIndex)
    {
        Inventory inventory = player.getInventory();
        EquipmentSlot slot = entry.slot;
        int armorMenuSlot = entry.menuSlot;

        if (sourceIndex < 0 || sourceIndex > 35)
        {
            return false;
        }

        ItemStack source = inventory.getItem(sourceIndex);

        if (source.isEmpty() || player.isEquippableInSlot(source, slot) == false)
        {
            return false;
        }

        AbstractContainerMenu menu = player.containerMenu;

        if (menu == null || menu.getCarried().isEmpty() == false)
        {
            return false;
        }

        if (sourceIndex < 9)
        {
            int home = findEmptyMainInventorySlot(player, slot);

            if (home < 0)
            {
                return false;
            }

            if (click(gameMode, player, home, sourceIndex, entry.owner) == false)
            {
                return false;
            }

            if (inventory.getItem(home).is(source.getItem()) == false)
            {
                return false;
            }

            sourceIndex = home;
            source = inventory.getItem(sourceIndex);
        }

        int sourceMenuSlot = inventoryMenuSlotOf(sourceIndex);
        Item target = source.getItem();

        if (sourceMenuSlot < 0)
        {
            return false;
        }

        ItemStack worn = player.getItemBySlot(slot);

        if (worn.isEmpty() == false)
        {
            if (pickup(gameMode, player, armorMenuSlot, entry.owner) == false)
            {
                return abortCursor(player, gameMode, entry, sourceIndex, target);
            }

            if (carried(player).is(worn.getItem()) == false)
            {
                return abortCursor(player, gameMode, entry, sourceIndex, target);
            }

            if (pickup(gameMode, player, sourceMenuSlot, entry.owner) == false)
            {
                return abortCursor(player, gameMode, entry, sourceIndex, target);
            }

            if (carried(player).is(target) == false
                    || inventory.getItem(sourceIndex).is(worn.getItem()) == false)
            {
                return abortCursor(player, gameMode, entry, sourceIndex, target);
            }
        }
        else
        {
            if (pickup(gameMode, player, sourceMenuSlot, entry.owner) == false)
            {
                return false;
            }

            if (carried(player).is(target) == false)
            {
                return abortCursor(player, gameMode, entry, sourceIndex, target);
            }
        }

        if (pickup(gameMode, player, armorMenuSlot, entry.owner) == false)
        {
            return abortCursor(player, gameMode, entry, sourceIndex, target);
        }

        boolean ok = player.getItemBySlot(slot).is(target) && carried(player).isEmpty();

        if (ok == false)
        {
            return abortCursor(player, gameMode, entry, sourceIndex, target);
        }

        entry.bufferHotbar = sourceIndex;

        return true;
    }

    private static boolean cursorPlaceIntoArmor(LocalPlayer player, MultiPlayerGameMode gameMode, Entry entry,
            int sourceIndex)
    {
        Inventory inventory = player.getInventory();
        ItemStack item = inventory.getItem(sourceIndex);
        AbstractContainerMenu menu = player.containerMenu;

        if (item.isEmpty() || menu == null || menu.getCarried().isEmpty() == false)
        {
            return false;
        }

        if (player.getItemBySlot(entry.slot).isEmpty() == false)
        {
            return false;
        }

        int sourceMenuSlot = inventoryMenuSlotOf(sourceIndex);

        if (sourceMenuSlot < 0)
        {
            return false;
        }

        if (pickup(gameMode, player, sourceMenuSlot, entry.owner) == false || carried(player).isEmpty())
        {
            normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);

            return false;
        }

        if (pickup(gameMode, player, entry.menuSlot, entry.owner) == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);

            return false;
        }

        boolean ok = carried(player).isEmpty() && player.getItemBySlot(entry.slot).isEmpty() == false;

        if (ok == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);
            ok = carried(player).isEmpty() && player.getItemBySlot(entry.slot).isEmpty() == false;
        }

        return ok;
    }

    private static boolean cursorTakeOffToEmpty(LocalPlayer player, MultiPlayerGameMode gameMode, Entry entry)
    {
        AbstractContainerMenu menu = player.containerMenu;

        if (menu == null || menu.getCarried().isEmpty() == false)
        {
            return false;
        }

        ItemStack worn = player.getItemBySlot(entry.slot);

        if (worn.isEmpty())
        {
            return true;
        }

        int dump = findEmptyMainInventorySlot(player, entry.slot);

        if (dump < 0)
        {
            dump = findEmptyHotbarSlot(player, entry.slot);
        }

        if (dump < 0)
        {
            return false;
        }

        int dumpMenuSlot = inventoryMenuSlotOf(dump);

        if (dumpMenuSlot < 0)
        {
            return false;
        }

        if (pickup(gameMode, player, entry.menuSlot, entry.owner) == false)
        {
            return false;
        }

        if (carried(player).is(worn.getItem()) == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);

            return false;
        }

        if (pickup(gameMode, player, dumpMenuSlot, entry.owner) == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);

            return false;
        }

        boolean ok = carried(player).isEmpty()
                && player.getItemBySlot(entry.slot).isEmpty()
                && player.getInventory().getItem(dump).is(worn.getItem());

        if (ok == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);
        }

        return ok;
    }

    private static boolean hotbarSwapEquip(LocalPlayer player, MultiPlayerGameMode gameMode, Entry entry,
            int sourceIndex)
    {
        if (canClick(player) == false)
        {
            return false;
        }

        if (carried(player).isEmpty() == false)
        {
            return false;
        }

        if (sourceIndex >= 0 && sourceIndex <= 8)
        {
            if (click(gameMode, player, entry.menuSlot, sourceIndex, entry.owner) == false)
            {
                return false;
            }

            return player.getItemBySlot(entry.slot).is(entry.target);
        }

        if (sourceIndex < 9 || sourceIndex > 35)
        {
            return false;
        }

        int buffer = findFreeHotbarSlotFor(player, entry.slot, entry.target);

        if (buffer < 0)
        {
            buffer = pickBufferSlot(player, entry.slot);

            if (buffer < 0)
            {
                return false;
            }

            if (click(gameMode, player, sourceIndex, buffer, entry.owner) == false
                    || player.getInventory().getItem(buffer).is(entry.target) == false)
            {
                return false;
            }
        }

        entry.bufferHotbar = buffer;

        if (click(gameMode, player, entry.menuSlot, buffer, entry.owner) == false)
        {
            return false;
        }

        return player.getItemBySlot(entry.slot).is(entry.target);
    }


    public static boolean reclick(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || entry.owner.equals(owner) == false
                || player == null || gameMode == null || canClick(player) == false)
        {
            return false;
        }

        if (player.getItemBySlot(slot).is(entry.target))
        {
            return true;
        }

        int source = findInventorySlotFor(player, slot, entry.target);

        if (source < 0)
        {
            return false;
        }

        entry.bufferHotbar = source;

        if (cursorEquipFrom(player, gameMode, entry, source))
        {
            entry.equipped = true;

            return true;
        }

        source = findInventorySlotFor(player, slot, entry.target);

        if (source < 0 || hotbarSwapEquip(player, gameMode, entry, source) == false)
        {
            return false;
        }

        entry.equipped = true;

        return true;
    }

    public static boolean pickupSwap(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || entry.owner.equals(owner) == false
                || player == null || gameMode == null || canClick(player) == false)
        {
            return false;
        }

        AbstractContainerMenu menu = player.containerMenu;

        if (menu == null || menu.getCarried().isEmpty() == false)
        {
            return false;
        }

        ItemStack chest = player.getItemBySlot(slot);

        if (chest.isEmpty())
        {
            return false;
        }

        int source = findInventorySlotFor(player, slot, entry.target);

        if (source < 0)
        {
            return false;
        }

        entry.bufferHotbar = source;

        if (cursorEquipFrom(player, gameMode, entry, source))
        {
            entry.equipped = true;

            return true;
        }

        source = findInventorySlotFor(player, slot, entry.target);

        if (source < 0 || source > 8)
        {
            return false;
        }

        int hotbarMenuSlot = inventoryMenuSlotOf(source);

        if (hotbarMenuSlot < 0)
        {
            return false;
        }

        if (pickup(gameMode, player, entry.menuSlot, owner) == false
                || pickup(gameMode, player, hotbarMenuSlot, owner) == false
                || pickup(gameMode, player, entry.menuSlot, owner) == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, owner);

            return false;
        }

        if (menu.getCarried().isEmpty() == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, owner);

            return false;
        }

        entry.equipped = player.getItemBySlot(slot).is(entry.target);

        return entry.equipped;
    }

    private static boolean click(MultiPlayerGameMode gameMode, LocalPlayer player, int menuSlot, int button,
            String owner)
    {
        return clickType(gameMode, player, menuSlot, button, ClickType.SWAP, owner);
    }

    private static boolean pickup(MultiPlayerGameMode gameMode, LocalPlayer player, int menuSlot, String owner)
    {
        return clickType(gameMode, player, menuSlot, 0, ClickType.PICKUP, owner);
    }

    private static boolean clickType(MultiPlayerGameMode gameMode, LocalPlayer player, int menuSlot, int button,
            ClickType type, String owner)
    {
        String tag = logTag(owner);

        try
        {
            AbstractContainerMenu menu = player.containerMenu;
            int stateId = menu == null ? -1 : menu.getStateId();
            int containerId = menu == null ? -1 : menu.containerId;

            armProbe(tag, player, menuSlot, containerId, stateId);

            XtweakLog.tagged(tag, "gameTime={} [包] 点击前：containerId={} stateId={} 光标={} | 目标 {} 槽 {} / 按钮 {}（{}）",
                    gameTime(player), containerId, stateId, itemId(menu == null ? null : menu.getCarried()),
                    armorName(menuSlot), menuSlot, button, type);

            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, menuSlot, button, type, player);

            XtweakLog.tagged(tag, "gameTime={} [包] 已发 ServerboundContainerClickPacket（stateId={}）"
                            + "；本地预测后 槽{}={} 光标={}",
                    gameTime(player), stateId, menuSlot, itemId(slotItem(player, menuSlot)),
                    itemId(menu == null ? null : menu.getCarried()));

            return true;
        }
        catch (RuntimeException e)
        {
            XtweakLog.once("armorSlotSwap.clickFailed", "换甲", "容器点击",
                    "容器点击抛异常（服务端可能拒绝了这次 SWAP），本次换甲放弃: {}", e.toString());

            return false;
        }
    }

    private static void normalizeCursor(MultiPlayerGameMode gameMode, LocalPlayer player, int armorMenuSlot,
            String owner)
    {
        AbstractContainerMenu menu = player.containerMenu;

        if (menu == null || menu.getCarried().isEmpty())
        {
            return;
        }

        try
        {
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, armorMenuSlot, 0, ClickType.PICKUP, player);

            XtweakLog.tagged(logTag(owner), "gameTime={} [点击] PICKUP 中止，已对 {} 槽再点一次复位光标："
                            + "光标={} 胸甲槽={}", gameTime(player), armorMenuSlot,
                    itemId(menu.getCarried()), itemId(slotItem(player, armorMenuSlot)));
        }
        catch (RuntimeException e)
        {
            XtweakLog.once("armorSlotSwap.normalizeFailed", "换甲", "PICKUP 复位",
                    "PICKUP 想把光标里的东西放回装备槽时抛异常，请手动检查背包: {}", e.toString());
        }
    }

    public static boolean clearCursor(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        AbstractContainerMenu menu = player == null ? null : player.containerMenu;

        if (menu == null)
        {
            return false;
        }

        if (menu.getCarried().isEmpty())
        {
            return true;
        }

        if (gameMode == null || canClick(player) == false)
        {
            return false;
        }

        int armorMenuSlot = armorMenuSlot(slot);

        if (armorMenuSlot < 0)
        {
            return false;
        }

        normalizeCursor(gameMode, player, armorMenuSlot, owner);

        return menu.getCarried().isEmpty();
    }

    private static String logTag(String owner)
    {
        if (OWNER_ELYTRA_DURABILITY.equals(owner))
        {
            return "鞘翅耐久";
        }

        if (OWNER_ELYTRA_AUTO_SWITCH.equals(owner))
        {
            return "自动切换鞘翅";
        }

        return "换甲";
    }

    private static String armorName(int menuSlot)
    {
        return switch (menuSlot)
        {
            case InventoryMenu.ARMOR_SLOT_START -> "头盔";
            case InventoryMenu.ARMOR_SLOT_START + 1 -> "胸甲";
            case InventoryMenu.ARMOR_SLOT_START + 2 -> "护腿";
            case InventoryMenu.ARMOR_SLOT_START + 3 -> "靴子";
            default -> "背包";
        };
    }

    private static ItemStack slotItem(LocalPlayer player, int menuSlot)
    {
        AbstractContainerMenu menu = player == null ? null : player.containerMenu;

        if (menu == null || menuSlot < 0 || menuSlot >= menu.slots.size())
        {
            return ItemStack.EMPTY;
        }

        return menu.getSlot(menuSlot).getItem();
    }

    private static long gameTime(LocalPlayer player)
    {
        return player == null || player.level() == null ? 0L : player.level().getGameTime();
    }


    private static void armProbe(String tag, LocalPlayer player, int menuSlot, int containerId, int stateId)
    {
        probeTag = tag;
        probeMenuSlot = menuSlot;
        probeContainerId = containerId;
        probeStateId = stateId;
        probeArmedAt = System.currentTimeMillis();
        probeDeadline = probeArmedAt + PROBE_WINDOW_MS;
        probeContentCount = 0;
        probeSlotCount = 0;
        probeOtherCount = 0;
        probeLastChest = "?";
    }

    public static void onServerContentPacket(int containerId, int stateId, List<ItemStack> items)
    {
        if (probeDeadline == 0L || System.currentTimeMillis() > probeDeadline)
        {
            return;
        }

        if (containerId != probeContainerId)
        {
            return;
        }

        ++probeContentCount;

        ItemStack chest = probeMenuSlot >= 0 && probeMenuSlot < items.size()
                ? items.get(probeMenuSlot) : ItemStack.EMPTY;

        probeLastChest = itemId(chest);

        XtweakLog.tagged(probeTag, "gameTime=- [包] +{}ms 收到整份重推 ClientboundContainerSetContentPacket："
                        + "stateId={}（点击前 {}）槽{}={}",
                System.currentTimeMillis() - probeArmedAt, stateId, probeStateId, probeMenuSlot,
                probeLastChest);
    }

    public static void onServerSlotPacket(int containerId, int stateId, int slot, ItemStack stack)
    {
        if (probeDeadline == 0L || System.currentTimeMillis() > probeDeadline)
        {
            return;
        }

        if (containerId != probeContainerId)
        {
            return;
        }

        if (slot != probeMenuSlot)
        {
            ++probeOtherCount;

            return;
        }

        ++probeSlotCount;
        probeLastChest = itemId(stack);

        XtweakLog.tagged(probeTag, "gameTime=- [包] +{}ms 收到单槽更新 ClientboundContainerSetSlotPacket："
                        + "槽{}={} stateId={}（点击前 {}）",
                System.currentTimeMillis() - probeArmedAt, slot, probeLastChest, stateId, probeStateId);
    }

    public static void flushClickProbe()
    {
        if (probeDeadline == 0L)
        {
            return;
        }

        XtweakLog.tagged(probeTag, "gameTime=- [包] 本枪窗口 {}ms 汇总：整份重推 {} 次 / 单槽更新（槽{}）{} 次"
                        + " / 其它槽 {} 次；最后看到的槽{}={}",
                System.currentTimeMillis() - probeArmedAt, probeContentCount, probeMenuSlot,
                probeSlotCount, probeOtherCount, probeMenuSlot, probeLastChest);

        probeDeadline = 0L;
    }

    private static String itemId(ItemStack stack)
    {
        return stack == null || stack.isEmpty() ? "air" : stack.getItem().toString();
    }

    private static String itemId(Item item)
    {
        return item == null ? "air" : item.toString();
    }
}
