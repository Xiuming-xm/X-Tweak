package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ElytraSwapState
{
    private static final int MIN_AIR_TICKS = 3;

    private static final double FALLING_VELOCITY = -0.08D;

    private static final int SWAP_CONFIRM_TICKS = 4;

    private static final int GLIDE_RETRY_WINDOW = 10;

    private static ItemStack snapshot = ItemStack.EMPTY;

    private static ItemStack equippedElytra = ItemStack.EMPTY;

    private static boolean active;

    private static boolean bounceMode;

    private static boolean lastJumpDown;
    private static boolean lastOnGround = true;

    private static int airTicks;

    private static int confirmTicks;

    private static int retryCooldown;

    private static int glideRetryTicks;

    private ElytraSwapState()
    {
    }

    public static boolean isActive()
    {
        return active;
    }

    public static void reset()
    {
        snapshot = ItemStack.EMPTY;
        equippedElytra = ItemStack.EMPTY;
        active = false;
        bounceMode = false;
        lastJumpDown = false;
        lastOnGround = true;
        airTicks = 0;
        retryCooldown = 0;
        confirmTicks = 0;
        glideRetryTicks = 0;
    }

    public static void onClientTick(boolean bounceEnabled, boolean infiniteEnabled)
    {
        if (retryCooldown > 0)
        {
            --retryCooldown;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            reset();

            return;
        }

        LocalPlayer player = minecraft.player;

        boolean onGround = player.onGround();
        boolean jumpDown = minecraft.options != null && minecraft.options.keyJump != null
                && minecraft.options.keyJump.isDown();
        boolean jumpPressed = jumpDown && lastJumpDown == false;
        boolean sneaking = player.isCrouching() || player.isShiftKeyDown();
        double vy = player.getDeltaMovement().y;

        airTicks = onGround ? 0 : airTicks + 1;

        if (bounceEnabled == false && infiniteEnabled == false)
        {
            if (active)
            {
                restore(player);
            }
            else
            {
                reset();
            }

            lastJumpDown = jumpDown;
            lastOnGround = onGround;

            return;
        }

        boolean falling = vy < FALLING_VELOCITY;
        boolean canEnter = active == false
                && onGround == false
                && airTicks >= MIN_AIR_TICKS
                && falling
                && jumpPressed
                && player.isFallFlying() == false;

        if (canEnter)
        {
            boolean bounce = bounceEnabled;

            if (tryEnter(player, bounce))
            {
                lastJumpDown = jumpDown;
                lastOnGround = onGround;

                return;
            }
        }

        if (glideRetryTicks > 0 && active && onGround == false)
        {
            if (player.isFallFlying() == false)
            {
                ElytraGlideStart.start(player);
            }

            --glideRetryTicks;
        }

        if (active)
        {
            ItemStack chestNow = chestSlot(player);
            boolean chestStillElytra = chestNow.isEmpty() || isElytra(chestNow);

            if (chestStillElytra)
            {
                if (isElytra(chestNow))
                {
                    equippedElytra = chestNow.copy();
                }

                confirmTicks++;

                if (bounceMode)
                {
                    if (onGround && sneaking)
                    {
                        restore(player);
                    }
                    else if (onGround == false && player.isFallFlying() == false && falling
                            && airTicks >= MIN_AIR_TICKS)
                    {
                        ElytraGlideStart.start(player);
                    }
                }
                else
                {
                    if (onGround && retryCooldown == 0)
                    {
                        restore(player);
                    }
                }
            }
            else
            {
                if (confirmTicks < SWAP_CONFIRM_TICKS)
                {
                    confirmTicks++;
                }
                else
                {
                    restore(player);

                    if (active)
                    {
                        active = false;
                        snapshot = ItemStack.EMPTY;
                        equippedElytra = ItemStack.EMPTY;
                        bounceMode = false;
                    }
                }
            }
        }

        lastJumpDown = jumpDown;
        lastOnGround = onGround;
    }

    private static boolean tryEnter(LocalPlayer player, boolean bounce)
    {
        Inventory inventory = player.getInventory();
        int elytraSlot = findElytra(inventory);

        if (elytraSlot < 0)
        {
            return false;
        }

        ItemStack current = chestSlot(player).copy();

        if (ArmorSlotSwap.swapChestWithInventory(player, elytraSlot) == false)
        {
            return false;
        }

        snapshot = current;

        equippedElytra = chestSlot(player).copy();
        active = true;
        bounceMode = bounce;

        XtweakLog.debug("鞘翅自动换装", "进入",
                "鞘翅=" + equippedElytra.getItem() + " 模式=" + (bounce ? "弹跳" : "无限耐久"));

        confirmTicks = 0;
        glideRetryTicks = GLIDE_RETRY_WINDOW;

        return true;
    }

    private static void restore(LocalPlayer player)
    {
        if (active == false)
        {
            return;
        }

        boolean ok;

        if (snapshot.isEmpty())
        {
            ok = ArmorSlotSwap.unequipChestToInventory(player);
        }
        else
        {
            int slot = findSnapshotInInventory(player);

            ok = slot < 0
                    ? ArmorSlotSwap.unequipChestToInventory(player)
                    : ArmorSlotSwap.swapChestWithInventory(player, slot);
        }

        if (ok)
        {
            XtweakLog.debug("鞘翅自动换装", "还原", "已还原胸甲槽");

            active = false;
            bounceMode = false;
            snapshot = ItemStack.EMPTY;
            equippedElytra = ItemStack.EMPTY;
        }
        else
        {
            retryCooldown = 2;
        }
    }

    private static ItemStack chestSlot(LocalPlayer player)
    {
        return player.getItemBySlot(EquipmentSlot.CHEST);
    }

    private static int findElytra(Inventory inventory)
    {
        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && isElytra(stack))
            {
                return i;
            }
        }

        return -1;
    }

    private static boolean isElytra(ItemStack stack)
    {
        return stack.isEmpty() == false && stack.is(Items.ELYTRA);
    }

    private static boolean sameStackIgnoringDamage(ItemStack a, ItemStack b)
    {
        if (a.isEmpty() != b.isEmpty())
        {
            return false;
        }

        if (a.isEmpty())
        {
            return true;
        }

        if (ItemStack.isSameItem(a, b) == false)
        {
            return false;
        }

        var damageType = net.minecraft.core.component.DataComponents.DAMAGE;
        Integer aDamage = a.get(damageType);
        Integer bDamage = b.get(damageType);

        if (aDamage == null && bDamage == null)
        {
            return ItemStack.isSameItemSameComponents(a, b);
        }

        try
        {
            a.set(damageType, Integer.valueOf(0));
            b.set(damageType, Integer.valueOf(0));

            return ItemStack.isSameItemSameComponents(a, b);
        }
        catch (Throwable ignored)
        {
            return true;
        }
        finally
        {
            a.set(damageType, aDamage);
            b.set(damageType, bDamage);
        }
    }

    private static int findSnapshotInInventory(LocalPlayer player)
    {
        if (snapshot.isEmpty())
        {
            return -1;
        }

        Inventory inventory = player.getInventory();

        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            ItemStack stack = inventory.getItem(i);

            if (sameStackIgnoringDamage(stack, snapshot))
            {
                return i;
            }
        }

        return -1;
    }
}