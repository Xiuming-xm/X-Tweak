package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class EnchantTableAutoLapis
{
    public static final String FEATURE_ID = "enchantTableAutoLapis";

    private static final int REFILL_COOLDOWN_TICKS = 4;

    private static final int LAPIS_SLOT = 1;
    private static final int FIRST_PLAYER_SLOT = 2;

    private static int nextAllowedTick = Integer.MIN_VALUE;

    private EnchantTableAutoLapis()
    {
    }

    public static void onContainerTick(EnchantmentMenu menu)
    {
        if (menu == null)
        {
            return;
        }

        if (XTweakConfigs.Features.ENCHANT_TABLE_AUTO_LAPIS.getBooleanValue() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null || minecraft.gameMode == null)
        {
            return;
        }

        FeatureGuard.run(FEATURE_ID, "自动补青金石",
                () -> tryRefill(minecraft, player, menu));
    }

    private static void tryRefill(Minecraft minecraft, LocalPlayer player, EnchantmentMenu menu)
    {
        if (menu.getCarried().isEmpty() == false)
        {
            return;
        }

        Slot lapisSlot = menu.getSlot(LAPIS_SLOT);
        ItemStack inSlot = lapisSlot.getItem();

        if (inSlot.isEmpty() == false && inSlot.is(Items.LAPIS_LAZULI) == false)
        {
            return;
        }

        int threshold = PersonalConfig.EnchantTableAutoLapis.REFILL_THRESHOLD.getIntegerValue();
        int current = inSlot.isEmpty() ? 0 : inSlot.getCount();

        if (current > threshold)
        {
            return;
        }

        if (player.tickCount < nextAllowedTick)
        {
            return;
        }

        for (int menuIndex = FIRST_PLAYER_SLOT; menuIndex < menu.slots.size(); menuIndex++)
        {
            Slot slot = menu.getSlot(menuIndex);

            if ((slot.container instanceof Inventory) == false || slot.hasItem() == false)
            {
                continue;
            }

            if (slot.getItem().is(Items.LAPIS_LAZULI) == false || slot.mayPickup(player) == false)
            {
                continue;
            }

            nextAllowedTick = player.tickCount + REFILL_COOLDOWN_TICKS;
            minecraft.gameMode.handleInventoryMouseClick(menu.containerId, menuIndex, 0,
                    ClickType.QUICK_MOVE, player);
            return;
        }
    }
}
