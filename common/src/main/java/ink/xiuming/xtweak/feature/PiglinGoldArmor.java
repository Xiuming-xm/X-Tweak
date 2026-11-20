package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class PiglinGoldArmor
{
    public static final String FEATURE_ID = "piglinGoldArmor";

    private static final String FEATURE = "猪灵防仇恨自动换金装";

    private static final String OWNER = ArmorSlotSwap.OWNER_PIGLIN_GOLD_ARMOR;

    private static final EquipmentSlot[] SLOTS =
            { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

    private static final int SCAN_INTERVAL = 2;

    private static final int FAILURE_COOLDOWN_TICKS = 20;

    private static boolean piglinInRange;

    private static int scanTicks;

    private static long clickBlockedUntil;

    private static long tickCounter;

    private static ClientLevel lastLevel;
    private static ResourceKey<Level> lastDimension;

    private static Object lastConnection;

    private static boolean pendingRestore;

    private PiglinGoldArmor()
    {
    }


    public static void onClientTick()
    {
        FeatureGuard.run(FEATURE_ID, "每 tick 检查", PiglinGoldArmor::tick);
    }

    private static void tick()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null)
        {
            return;
        }

        LocalPlayer player = minecraft.player;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        ClientLevel level = minecraft.level;
        ++tickCounter;

        if (XTweakConfigs.Features.PIGLIN_GOLD_ARMOR.getBooleanValue() == false)
        {
            restore(player, gameMode, "功能已关闭");

            return;
        }

        if (player == null || gameMode == null || level == null)
        {
            return;
        }

        if (lastConnection != player.connection)
        {
            if (lastConnection != null)
            {
                XtweakLog.debug(FEATURE, "换世界", "连接变化：保留未收尾的换甲账本，等能点时先还原");
                pendingRestore = pendingRestore || hasAnyLedger();
            }

            lastConnection = player.connection;
        }

        if (level != lastLevel
                || (lastDimension != null && lastDimension.equals(level.dimension()) == false))
        {
            boolean hadLedger = hasAnyLedger();
            pendingRestore = pendingRestore || hadLedger;
            lastLevel = level;
            lastDimension = level.dimension();
            piglinInRange = false;
            scanTicks = 0;

            if (hadLedger)
            {
                XtweakLog.once(FEATURE_ID + ".dimension", FEATURE, "换维度",
                        "检测到维度 / 世界切换：已换上的金装会在新维度加载后第一时间换回原装备（账本保留）");
            }
        }

        if (player.isRemoved() || player.isDeadOrDying()
                || player.isSpectator() || player.isCreative())
        {
            restore(player, gameMode, "旁观 / 创造 / 已死亡");

            return;
        }

        if (pendingRestore)
        {
            if (restore(player, gameMode, "换维度 / 传送后还原"))
            {
                pendingRestore = false;
            }

            return;
        }

        if (scanTicks % SCAN_INTERVAL == 0)
        {
            piglinInRange = hasPiglinNearby(player, level,
                    PersonalConfig.PiglinGoldArmor.RANGE.getIntegerValue());
        }

        ++scanTicks;

        if (piglinInRange == false)
        {
            restore(player, gameMode, "猪灵已离开范围");

            return;
        }

        if (ArmorSlotSwap.canClick(player) == false)
        {
            return;
        }

        if (tickCounter < clickBlockedUntil)
        {
            return;
        }

        boolean hasLedger = hasAnyLedger();

        if (hasLedger == false && PiglinAi.isWearingSafeArmor(player))
        {
            return;
        }

        applyGoldArmor(player, gameMode);
    }


    private static boolean hasPiglinNearby(LocalPlayer player, ClientLevel level, int range)
    {
        double rangeSqr = (double) range * (double) range;

        for (Piglin piglin : level.getEntitiesOfClass(Piglin.class,
                player.getBoundingBox().inflate(range)))
        {
            if (piglin.isRemoved() || piglin.isDeadOrDying())
            {
                continue;
            }

            if (player.distanceToSqr(piglin) <= rangeSqr)
            {
                return true;
            }
        }

        return false;
    }


    private static void applyGoldArmor(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (ArmorSlotSwap.canClick(player) == false)
        {
            return;
        }

        for (EquipmentSlot slot : SLOTS)
        {
            if (isChecked(slot) == false)
            {
                if (ArmorSlotSwap.isActive(slot, OWNER))
                {
                    ArmorSlotSwap.release(player, gameMode, slot, OWNER);
                }

                continue;
            }

            if (ArmorSlotSwap.isActive(slot, OWNER))
            {
                if (ArmorSlotSwap.isEquipped(player, slot))
                {
                    continue;
                }

                ArmorSlotSwap.release(player, gameMode, slot, OWNER);

                continue;
            }

            if (ArmorSlotSwap.isActive(slot))
            {
                continue;
            }

            if (player.getItemBySlot(slot).is(ItemTags.PIGLIN_SAFE_ARMOR))
            {
                continue;
            }

            if (slot == EquipmentSlot.CHEST && isChestSlotBusy(player))
            {
                XtweakLog.once(FEATURE_ID + ".chestBusy", FEATURE, "换金胸甲",
                        "玩家正在滑翔（或无限鞘翅耐久正占着胸甲槽），这一槽跳过："
                                + "把鞘翅换成金胸甲会中断滑翔");
                continue;
            }

            Item gold = findGoldArmorFor(player, slot);

            if (gold == null)
            {
                XtweakLog.once(FEATURE_ID + ".noGold." + slot.getName(),
                        FEATURE, "换金装",
                        "背包里没有能穿在 {} 槽的金装，该槽跳过（其它勾选的槽不受影响）", slot);
                continue;
            }

            if (ArmorSlotSwap.prepare(player, gameMode, slot, gold, OWNER) == false)
            {
                clickBlockedUntil = tickCounter + FAILURE_COOLDOWN_TICKS;

                return;
            }

            if (ArmorSlotSwap.equip(player, gameMode, slot) == false)
            {
                ArmorSlotSwap.release(player, gameMode, slot, OWNER);
                clickBlockedUntil = tickCounter + FAILURE_COOLDOWN_TICKS;

                return;
            }
        }
    }

    private static boolean restore(LocalPlayer player, MultiPlayerGameMode gameMode, String reason)
    {
        if (player == null || gameMode == null)
        {
            return hasAnyLedger() == false;
        }

        boolean allDone = true;

        for (EquipmentSlot slot : SLOTS)
        {
            if (ArmorSlotSwap.isActive(slot, OWNER) == false)
            {
                continue;
            }

            if (isLedgerBroken(player, slot))
            {
                XtweakLog.once(FEATURE_ID + ".ledgerBroken." + slot.getName(), FEATURE, "换回原装备",
                        "{} 槽的换甲账本对不上（我们换上的金装既不在身上、也不在快捷栏缓冲格里）——"
                                + "原装备找不到，只能放弃这一槽的还原（物品不会丢，但位置可能被重排）",
                        slot);
                ArmorSlotSwap.forget(slot, OWNER);

                continue;
            }

            if (ArmorSlotSwap.release(player, gameMode, slot, OWNER))
            {
                XtweakLog.debug(FEATURE, "换回原装备", "已把 {} 槽换回原装备（{}）", slot, reason);
            }
            else
            {
                allDone = false;

                XtweakLog.once(FEATURE_ID + ".restoreBlocked", FEATURE, "换回原装备",
                        "现在发不出容器点击（有界面打开或容器不是背包），金装还原推迟到下一刻（{}）", reason);
            }
        }

        return allDone;
    }

    private static boolean isLedgerBroken(LocalPlayer player, EquipmentSlot slot)
    {
        Item target = ArmorSlotSwap.targetOf(slot);

        if (target == null)
        {
            return true;
        }

        int buffer = ArmorSlotSwap.bufferSlotOf(slot);
        boolean worn = player.getItemBySlot(slot).is(target);
        boolean inBuffer = buffer >= 0 && player.getInventory().getItem(buffer).is(target);

        return worn == false && inBuffer == false;
    }

    private static boolean hasAnyLedger()
    {
        return ArmorSlotSwap.hasAny(OWNER);
    }

    private static boolean isChestSlotBusy(LocalPlayer player)
    {
        return player.isFallFlying();
    }


    private static boolean isChecked(EquipmentSlot slot)
    {
        return switch (slot)
        {
            case HEAD -> PersonalConfig.PiglinGoldArmor.HELMET.getBooleanValue();
            case CHEST -> PersonalConfig.PiglinGoldArmor.CHESTPLATE.getBooleanValue();
            case LEGS -> PersonalConfig.PiglinGoldArmor.LEGGINGS.getBooleanValue();
            case FEET -> PersonalConfig.PiglinGoldArmor.BOOTS.getBooleanValue();
            default -> false;
        };
    }

    private static Item findGoldArmorFor(LocalPlayer player, EquipmentSlot slot)
    {
        for (int i = 0; i < 36; ++i)
        {
            ItemStack stack = player.getInventory().getItem(i);

            if (stack.isEmpty() || stack.is(ItemTags.PIGLIN_SAFE_ARMOR) == false)
            {
                continue;
            }

            if (player.isEquippableInSlot(stack, slot))
            {
                return stack.getItem();
            }
        }

        return null;
    }
}
