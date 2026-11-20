package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class ElytraAutoSwitch
{
    private static final int INVENTORY_SIZE = 36;

    private static final int HOTBAR_SIZE = 9;

    private ElytraAutoSwitch()
    {
    }

    public static void onTryStartFallFlying(LocalPlayer player)
    {
        if (player == null)
        {
            return;
        }

        if (XTweakConfigs.Features.ELYTRA_DURABILITY.getBooleanValue() == false)
        {
            return;
        }

        if (PersonalConfig.ElytraDurability.AUTO_SWITCH.getBooleanValue() == false)
        {
            return;
        }

        if (player.isFallFlying())
        {
            return;
        }

        if (canGlideFromChest(player))
        {
            return;
        }

        if (player.onGround() || player.isPassenger() || player.isInWater())
        {
            return;
        }

        if (player.hasEffect(MobEffects.LEVITATION))
        {
            return;
        }

        if (ElytraDurabilitySnapshot.isActive())
        {
            return;
        }

        if (ElytraSwapState.isActive())
        {
            return;
        }

        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST))
        {
            XtweakLog.once("elytraAutoSwitch.foreignLedger", "鞘翅无限耐久", "自动切换",
                    "胸甲槽上有别的功能的换甲账（{}）—— 这一 tick 不换鞘翅，等它收尾",
                    ArmorSlotSwap.ownerOf(EquipmentSlot.CHEST));

            return;
        }

        if (ArmorSlotSwap.canClick(player) == false)
        {
            return;
        }

        int slot = findGliderSlot(player);

        if (slot < 0)
        {
            XtweakLog.once("elytraAutoSwitch.noGlider", "鞘翅无限耐久", "自动切换",
                    "空中按了跳跃键，但背包里没有能滑翔的鞘翅（胸甲槽也没穿）—— 原版行为不变");

            return;
        }

        ItemStack chestBefore = player.getItemBySlot(EquipmentSlot.CHEST).copy();

        if (ArmorSlotSwap.swapChestWithInventory(player, slot) == false)
        {
            return;
        }

        ElytraDurabilitySnapshot.begin(chestBefore, slot);

        XtweakLog.debug("鞘翅无限耐久", "起飞",
                "空中再按空格：背包第 {} 格（{}）→ 胸甲槽，快照={}；换装包已排在 START_FALL_FLYING 之前",
                slot, slot < HOTBAR_SIZE ? "快捷栏" : "主背包",
                chestBefore.isEmpty() ? "空（原本没穿）" : chestBefore.getItem());

    }

    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            reset();

            return;
        }

        if (ElytraDurabilitySnapshot.isActive() == false)
        {
            return;
        }

        LocalPlayer player = minecraft.player;

        if (player.onGround() == false || player.isFallFlying())
        {

            return;
        }

        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);

        if (LivingEntity.canGlideUsing(chest, EquipmentSlot.CHEST) == false)
        {
            XtweakLog.onStateChange("elytraAutoSwitch.discard", "鞘翅无限耐久", "落地还原",
                    chest.isEmpty() ? "空" : chest.getItem(),
                    "落地时胸甲槽不是鞘翅（{}）—— 快照作废（物品都在背包里，不会丢）",
                    chest.isEmpty() ? "空" : chest.getItem());

            ElytraDurabilitySnapshot.clear();

            return;
        }

        if (ArmorSlotSwap.canClick(player) == false)
        {
            return;
        }

        int target = findRestoreSlot(player);
        boolean ok;

        if (target < 0)
        {
            ok = ArmorSlotSwap.unequipChestToInventory(player);
        }
        else
        {
            ok = ArmorSlotSwap.swapChestWithInventory(player, target);
        }

        if (ok == false)
        {
            return;
        }

        ItemStack restored = ElytraDurabilitySnapshot.stack();

        ElytraDurabilitySnapshot.clear();

        XtweakLog.debug("鞘翅无限耐久", "落地还原",
                "落地：鞘翅 → {}，胸甲槽 = {}",
                target < 0 ? "背包空位（兜底：按身份没找到快照格）" : ("背包第 " + target + " 格"),
                restored.isEmpty() ? "空（起飞前就没穿）" : restored.getItem());
    }

    public static void reset()
    {
        XtweakLog.forgetState("elytraAutoSwitch.discard");
        XtweakLog.forgetState("elytraAutoSwitch.noGlider");
    }


    private static boolean canGlideFromChest(LocalPlayer player)
    {
        return LivingEntity.canGlideUsing(player.getItemBySlot(EquipmentSlot.CHEST), EquipmentSlot.CHEST);
    }

    private static int findGliderSlot(LocalPlayer player)
    {
        int hotbar = pickBestInRange(player, 0, HOTBAR_SIZE);

        if (hotbar >= 0)
        {
            return hotbar;
        }

        return pickBestInRange(player, HOTBAR_SIZE, INVENTORY_SIZE);
    }

    private static int pickBestInRange(LocalPlayer player, int from, int to)
    {
        Inventory inventory = player.getInventory();
        int best = -1;
        int bestDamage = Integer.MAX_VALUE;

        for (int i = from; i < to; ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() || LivingEntity.canGlideUsing(stack, EquipmentSlot.CHEST) == false)
            {
                continue;
            }

            int damage = stack.getDamageValue();

            if (best < 0 || damage < bestDamage)
            {
                best = i;
                bestDamage = damage;

                if (damage == 0)
                {
                    break;
                }
            }
        }

        return best;
    }

    private static int findRestoreSlot(LocalPlayer player)
    {
        Inventory inventory = player.getInventory();
        int parked = ElytraDurabilitySnapshot.parkedSlot();

        if (parked >= 0 && parked < INVENTORY_SIZE
                && ElytraDurabilitySnapshot.matches(inventory.getItem(parked)))
        {
            return parked;
        }

        for (int i = 0; i < HOTBAR_SIZE; ++i)
        {
            if (ElytraDurabilitySnapshot.matches(inventory.getItem(i)))
            {
                return i;
            }
        }

        for (int i = HOTBAR_SIZE; i < INVENTORY_SIZE; ++i)
        {
            if (ElytraDurabilitySnapshot.matches(inventory.getItem(i)))
            {
                return i;
            }
        }

        return -1;
    }
}
