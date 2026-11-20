package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class CrossbowNoCooldown
{
    private static final long NOTIFY_INTERVAL_MS = 1000L;

    private static boolean loggedActive;

    private static long lastNotifyAt;

    private CrossbowNoCooldown()
    {
    }

    private static long lastAutoFireTick = Long.MIN_VALUE;

    public static void preloadHeldCrossbow(Minecraft minecraft)
    {
        if (isEnabled() == false)
        {
            return;
        }

        if (minecraft == null || minecraft.player == null || minecraft.screen != null)
        {
            return;
        }

        LocalPlayer player = minecraft.player;

        for (net.minecraft.world.InteractionHand hand : net.minecraft.world.InteractionHand.values())
        {
            ItemStack stack = player.getItemInHand(hand);

            if (stack.isEmpty() || stack.getItem() instanceof net.minecraft.world.item.CrossbowItem == false)
            {
                continue;
            }

            if (net.minecraft.world.item.CrossbowItem.isCharged(stack))
            {
                return;
            }

            try
            {
                ink.xiuming.xtweak.mixin.CrossbowChargeInvoker.xtweak$tryLoadProjectiles(player, stack);
            }
            catch (Throwable ignored)
            {
            }

            return;
        }
    }

    public static void onClientTick()
    {
        if (isEnabled() == false
                || PersonalConfig.CrossbowNoCooldown.AUTO_FIRE.getBooleanValue() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.screen != null)
        {
            return;
        }

        if (minecraft.options == null || minecraft.options.keyUse == null
                || minecraft.options.keyUse.isDown() == false)
        {
            return;
        }

        LocalPlayer player = minecraft.player;
        long tick = player.tickCount;

        if (tick == lastAutoFireTick)
        {
            return;
        }

        for (net.minecraft.world.InteractionHand hand : net.minecraft.world.InteractionHand.values())
        {
            ItemStack stack = player.getItemInHand(hand);

            if (stack.isEmpty() || stack.getItem() instanceof net.minecraft.world.item.CrossbowItem == false)
            {
                continue;
            }

            preloadHeldCrossbow(minecraft);

            if (net.minecraft.world.item.CrossbowItem.isCharged(stack) && minecraft.gameMode != null)
            {
                lastAutoFireTick = tick;

                try
                {
                    minecraft.gameMode.useItem(player, hand);
                }
                catch (Throwable ignored)
                {
                }
            }

            return;
        }
    }

    public static boolean shouldForceCharge()
    {
        return isEnabled();
    }
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CROSSBOW_NO_COOLDOWN.getBooleanValue();
    }

    public static boolean shouldCancelCooldown(ItemStack stack)
    {
        if (isEnabled() == false || stack == null || stack.isEmpty())
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.level == null || minecraft.level.isClientSide() == false)
        {
            return false;
        }

        boolean crossbow = stack.getItem() instanceof net.minecraft.world.item.CrossbowItem;

        if (crossbow && loggedActive == false)
        {
            loggedActive = true;
            ink.xiuming.xtweak.feature.XtweakLog.info("无冷却弩", "生效",
                    "已接管弩的冷却记账与装填时长（本会话只打这一条）");
        }

        return crossbow;
    }

    public static boolean shouldInstantReload(ItemStack stack)
    {
        return isEnabled()
                && stack != null
                && stack.isEmpty() == false
                && stack.getItem() instanceof net.minecraft.world.item.CrossbowItem;
    }

    public static boolean shouldTreatAsCharged(LivingEntity entity, int remainingTicks)
    {
        return false;
    }

    public static void onServerCooldown(Identifier itemId, int duration)
    {
        if (isEnabled() == false)
        {
            return;
        }

        if (itemId == null || itemId.getPath().contains("crossbow") == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null)
        {
            return;
        }

        long now = System.currentTimeMillis();

        if (now - lastNotifyAt < NOTIFY_INTERVAL_MS)
        {
            return;
        }

        lastNotifyAt = now;

        String seconds = String.format("%.1f", Math.max(0, duration) / 20.0D);

        minecraft.player.displayClientMessage(Component.literal(
                "[服务端冷却] " + itemId.getPath() + " " + seconds + "s"), true);
    }

    public static void onUseKeyReleased()
    {
    }
}
