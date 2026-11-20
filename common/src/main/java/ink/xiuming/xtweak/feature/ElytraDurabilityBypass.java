package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class ElytraDurabilityBypass
{
    private enum Phase
    {
        IDLE,
        OUT
    }

    private static final int INVENTORY_SIZE = 36;

    private static final int HOTBAR_SIZE = 9;

    private static final int REATTACH_WATCH_TICKS = 20;

    private static final int MAX_SENDS_PER_ROUND = 4;

    private static final int FALSE_STREAK_REQUIRED = 3;

    private static final int FAILURE_COOLDOWN_TICKS = 60;

    private static final int SAFE_INTERVAL_MAX_TICKS = 13;

    private static final long SAFE_ROUND_WALL_NANOS = 700_000_000L;

    private static final int MIN_TICKS_BEFORE_WALL_DEADLINE = 4;

    private static long lastRoundNanos;

    private static net.minecraft.world.phys.Vec3 savedVelocity = net.minecraft.world.phys.Vec3.ZERO;

    private static boolean velocityPending;

    private static boolean falseSeenWhilePending;

    private static boolean serverClearedSeen;

    private static Phase phase = Phase.IDLE;

    private static int glideTicks;

    private static int stashSlot = -1;

    private static int reattachTicks;

    private static int falseStreak;

    private static int sendsThisRound;

    private static int failureCooldown;

    private ElytraDurabilityBypass()
    {
    }

    public static void reset()
    {
        phase = Phase.IDLE;
        glideTicks = 0;
        stashSlot = -1;
        reattachTicks = 0;
        falseStreak = 0;
        sendsThisRound = 0;
        failureCooldown = 0;
        lastRoundNanos = 0L;
    }

    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            reset();

            return;
        }

        LocalPlayer player = minecraft.player;

        tickReattachWatch(player);

        if (failureCooldown > 0)
        {
            --failureCooldown;
        }

        if (phase == Phase.OUT)
        {
            finishOut(player);

            return;
        }

        if (XTweakConfigs.Features.ELYTRA_DURABILITY.getBooleanValue() == false)
        {
            glideTicks = 0;

            return;
        }

        if (player.isFallFlying() == false || canGlideFromChest(player) == false)
        {
            glideTicks = 0;
            lastRoundNanos = 0L;

            return;
        }

        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST) || ElytraSwapState.isActive())
        {
            XtweakLog.once("elytraDurabilityBypass.yield",
                    "鞘翅无限耐久", "绕过", "胸甲槽被别的功能占着（换甲账本 / 鞘翅弹跳）—— 本轮让位");

            return;
        }

        boolean adaptiveRate = PersonalConfig.ElytraDurability.ADAPTIVE_RATE.getBooleanValue();

        if (adaptiveRate && lastRoundNanos == 0L)
        {
            lastRoundNanos = System.nanoTime();
        }

        int interval = adaptiveRate
                ? Integer.MAX_VALUE
                : Math.min(Math.max(1, PersonalConfig.ElytraDurability.SWAP_INTERVAL.getIntegerValue()),
                        SAFE_INTERVAL_MAX_TICKS);

        boolean wallDeadline = adaptiveRate
                && lastRoundNanos != 0L
                && System.nanoTime() - lastRoundNanos >= SAFE_ROUND_WALL_NANOS;

        if (++glideTicks < interval && wallDeadline == false)
        {
            return;
        }

        if (failureCooldown > 0)
        {
            glideTicks = 0;

            return;
        }

        if (ArmorSlotSwap.canClick(player) == false)
        {
            return;
        }

        int slot = pickStashSlot(player);

        if (slot < 0)
        {
            XtweakLog.once("elytraDurabilityBypass.noStash",
                    "鞘翅无限耐久", "绕过", "找不到可用的暂存格（背包满 / 快照格被占）—— 本轮跳过");

            glideTicks = 0;

            return;
        }

        if (ArmorSlotSwap.swapChestWithInventory(player, slot) == false)
        {

            return;
        }

        stashSlot = slot;
        phase = Phase.OUT;

        lastRoundNanos = System.nanoTime();

        if (PersonalConfig.ElytraDurability.RESTORE_VELOCITY.getBooleanValue())
        {
            savedVelocity = player.getDeltaMovement();
            velocityPending = true;
            falseSeenWhilePending = false;
        }
        else
        {
            velocityPending = false;
        }

        XtweakLog.debug("鞘翅无限耐久", "绕过", "第 1 刻：鞘翅 → 背包第 {} 格，胸甲槽 = 快照", slot);

        XtweakLog.once("elytraDurabilityBypass.firstRound", "鞘翅无限耐久", "绕过",
                "首轮绕过已执行（第 1 刻换出鞘翅 → 第 2 刻换回并接回滑翔）");
    }

    private static void finishOut(LocalPlayer player)
    {
        if (canGlideFromChest(player))
        {
            endRound(true);

            return;
        }

        if (stashSlot < 0)
        {
            phase = Phase.IDLE;
            glideTicks = 0;

            return;
        }

        if (ArmorSlotSwap.swapChestWithInventory(player, stashSlot) == false)
        {
            XtweakLog.once("elytraDurabilityBypass.swapBackFailed",
                    "鞘翅无限耐久", "绕过",
                    "第 2 刻换回鞘翅的点击没能发出（第 {} 格）—— 保持 OUT，每 tick 重试", stashSlot);

            return;
        }

        XtweakLog.debug("鞘翅无限耐久", "绕过", "第 2 刻：背包第 {} 格 → 胸甲槽，并武装接回滑翔窗口", stashSlot);

        if (serverClearedSeen)
        {
            serverClearedSeen = false;

            if (PersonalConfig.ElytraDurability.PSEUDO_SMOOTH.getBooleanValue())
            {
            serverClearedSeen = true;

            if (canGlideFromChest(player))
            {
                serverClearedSeen = false;
                sendGlidePacket(player);
            }
            }
        }

        endRound(true);
    }

    private static void endRound(boolean armReattach)
    {
        phase = Phase.IDLE;
        glideTicks = 0;
        stashSlot = -1;

        if (armReattach)
        {
            falseStreak = 0;
            sendsThisRound = 0;
            reattachTicks = REATTACH_WATCH_TICKS;
        }
    }

    private static void tickReattachWatch(LocalPlayer player)
    {
        if (reattachTicks <= 0)
        {
            return;
        }

        --reattachTicks;

        boolean pseudoSmooth = PersonalConfig.ElytraDurability.PSEUDO_SMOOTH.getBooleanValue();
        boolean restoreVelocity = PersonalConfig.ElytraDurability.RESTORE_VELOCITY.getBooleanValue();

        boolean chestGlidable = canGlideFromChest(player);

        boolean roundActive = chestGlidable || phase == Phase.OUT;

        if (pseudoSmooth
                && player.onGround() == false
                && player.isInWater() == false
                && roundActive
                && player.isFallFlying() == false)
        {
            player.startFallFlying();
            serverClearedSeen = true;

            falseStreak = 0;

            if (chestGlidable && restoreVelocity && velocityPending)
            {
                player.setDeltaMovement(savedVelocity);
                velocityPending = false;
                falseSeenWhilePending = false;

                XtweakLog.debug("鞘翅无限耐久", "速度重装", "滑翔姿态纠正接回滑翔，并把换出前的速度 {} 写回", savedVelocity);
            }

            return;
        }

        if (player.isFallFlying() == false)
        {
            falseSeenWhilePending = true;
        }
        else if (restoreVelocity && velocityPending && falseSeenWhilePending)
        {
            player.setDeltaMovement(savedVelocity);
            velocityPending = false;
            falseSeenWhilePending = false;
        }

        if (player.isInWater())
        {
            reattachTicks = 0;

            XtweakLog.debug("鞘翅无限耐久", "接回滑翔", "进入水中 ⇒ 滑翔结束，不再补发");

            return;
        }

        if (player.onGround())
        {
            reattachTicks = 0;

            return;
        }

        if (canGlideFromChest(player) == false)
        {
            falseStreak = 0;

            if (reattachTicks == 0)
            {
                onReattachWindowExpired(player, player.isFallFlying());
            }

            return;
        }

        if (player.isFallFlying())
        {
            falseStreak = 0;

            if (reattachTicks == 0)
            {
                onReattachWindowExpired(player, true);
            }

            return;
        }

        ++falseStreak;

        if (falseStreak >= FALSE_STREAK_REQUIRED && sendsThisRound < MAX_SENDS_PER_ROUND)
        {
            if (ElytraGlideStart.start(player))
            {
                ++sendsThisRound;
                falseStreak = 0;

                XtweakLog.debug("鞘翅无限耐久", "接回滑翔",
                        "客户端连续 {} 刻未滑翔 ⇒ 第 {} 次补发 START_FALL_FLYING", FALSE_STREAK_REQUIRED, sendsThisRound);
            }
        }

        if (reattachTicks == 0)
        {
            onReattachWindowExpired(player, player.isFallFlying());
        }
    }

    private static void onReattachWindowExpired(LocalPlayer player, boolean fallFlying)
    {
        if (fallFlying || player.onGround() || player.isInWater())
        {
            return;
        }

        failureCooldown = FAILURE_COOLDOWN_TICKS;

        XtweakLog.warn("鞘翅无限耐久", "接回滑翔",
                "接回滑翔失败（补发 {} 次仍被服务端拒绝）—— 暂停 {} 刻不再换甲，请手动按空格接回滑翔",
                sendsThisRound, FAILURE_COOLDOWN_TICKS);

        try
        {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§e[鞘翅] 滑翔接回失败 —— 立刻按空格！"), true);
        }
        catch (Throwable ignored)
        {
        }
    }


    private static void sendGlidePacket(LocalPlayer player)
    {
        if (player == null || player.connection == null)
        {
            return;
        }

        try
        {
            player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(
                    player,
                    net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));

            XtweakLog.debug("鞘翅无限耐久", "滑翔姿态纠正", "已补发 START_FALL_FLYING（绕过本地预测）");
        }
        catch (Throwable ignored)
        {
        }
    }
    private static boolean canGlideFromChest(LocalPlayer player)
    {
        return LivingEntity.canGlideUsing(player.getItemBySlot(EquipmentSlot.CHEST), EquipmentSlot.CHEST);
    }

    private static int pickStashSlot(LocalPlayer player)
    {
        Inventory inventory = player.getInventory();
        int parked = ElytraDurabilitySnapshot.parkedSlot();

        if (parked >= 0 && parked < INVENTORY_SIZE)
        {
            ItemStack there = inventory.getItem(parked);
            boolean usable = ElytraDurabilitySnapshot.isActive()
                    ? ElytraDurabilitySnapshot.matches(there)
                    : there.isEmpty();

            if (usable)
            {
                return parked;
            }
        }

        for (int i = 0; i < HOTBAR_SIZE; ++i)
        {
            if (inventory.getItem(i).isEmpty())
            {
                return i;
            }
        }

        for (int i = HOTBAR_SIZE; i < INVENTORY_SIZE; ++i)
        {
            if (inventory.getItem(i).isEmpty())
            {
                return i;
            }
        }

        return -1;
    }
}
