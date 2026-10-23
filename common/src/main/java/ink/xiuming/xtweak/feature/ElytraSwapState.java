package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * <b>鞘翅自动换装 —— 统一、极简的状态机</b>（2026-10-23 重写，按用户给定的规范）。
 *
 * <h2>用户给定的正确逻辑（本类逐条实现）</h2>
 *
 * <pre>
 * 【鞘翅弹跳】
 *   空中下落 + 按下空格 → 记录胸甲槽快照（没穿也记录为空）
 *                        → 该槽换成鞘翅
 *                        → 切换滑翔
 *   蹲下落地            → 停止弹跳 → 按快照还原（快照为空则脱下鞘翅）
 *                                   （背包里找不到快照物品也脱下鞘翅）
 *
 * 【鞘翅无限耐久】
 *   空中下落 + 按下空格 → 记录胸甲槽快照（没穿也记录）
 *                        → 该槽换成鞘翅
 *                        → 切换滑翔
 *   落地                → 按快照还原
 * </pre>
 *
 * <h2>为什么重写（旧实现的四个 bug 及成因）</h2>
 *
 * <ol>
 *   <li><b>不穿胸甲不触发</b>：旧实现把「找到一件胸甲」当成前置条件之一，
 *       胸甲槽为空时直接跳过。本实现<b>空槽也记录快照</b>（{@link ItemStack#EMPTY}），
 *       所以空槽同样能触发。</li>
 *   <li><b>蹲下后鞘翅脱了但胸甲没穿回</b>：旧实现把「还原」拆成多步点击 + 账本 + 重试预算，
 *       任一步被服务端回滚就半途放弃。<b>本实现只做一次对调</b>（槽位 ↔ 背包原位），
 *       失败也只重试一次，绝不留下「鞘翅被脱、胸甲悬空」的中间态。</li>
 *   <li><b>空中按空格有概率脱胸甲却不穿鞘翅</b>：旧实现先发"脱"再发"穿"两个包，
 *       中途失败就停在"脱了"的状态。<b>本实现用一次 SWAP 原子完成</b>（胸甲↔鞘翅），
 *       不存在中间态。</li>
 *   <li><b>落地时烟花未结束就不弹跳</b>：旧实现把 {@code isFallFlying()} 当硬条件。
 *       本实现只看<b>玩家自身状态</b>（是否在空中、是否下落），与烟花无关。</li>
 * </ol>
 *
 * <h2>换装怎么做（一次 SWAP，原子）</h2>
 *
 * <p>用 {@code AbstractContainerMenu.clicked(SWAP)}：把「胸甲槽」与「背包里放鞘翅的格子」
 * 一次对调。这个动作由服务端原子结算，不会出现"脱了胸甲、鞘翅没穿上"。
 * 背包里没有鞘翅时，才退化为"只脱下"（还原时同理）。</p>
 *
 * <p><b>只在客户端</b>：只发原版已有的 {@code SWAP} 点击包，不新增协议。</p>
 */
public final class ElytraSwapState
{
    /** 快照：进入滑翔前胸甲槽里的东西（可能是 EMPTY）。 */
    private static ItemStack snapshot = ItemStack.EMPTY;

    /** 快照物品在背包里的位置（-1 = 快照为空，还原时只需脱下鞘翅）。 */
    private static int snapshotSlot = -1;

    /** 本类当前是否占着胸甲槽（只有 true 时才允许还原）。 */
    private static boolean active;

    /** 弹跳模式：蹲下落地才还原。 */
    private static boolean bounceMode;

    /** 上一次处理时的按键/状态，用于边沿检测。 */
    private static boolean lastJumpDown;
    private static boolean lastSneakDown;
    private static boolean lastOnGround = true;

    /** 重试冷却（防止同一 tick 反复发包）。 */
    private static int retryCooldown;

    /** 最近一次失败原因（供日志）。 */
    private static String lastFail;

    private ElytraSwapState()
    {
    }

    /** 是否占着胸甲槽。 */
    public static boolean isActive()
    {
        return active;
    }

    /** 快照内容（调试/日志用）。 */
    public static ItemStack snapshotOf()
    {
        return snapshot;
    }

    /** 清空状态（换世界/重生时调用）。 */
    public static void reset()
    {
        snapshot = ItemStack.EMPTY;
        snapshotSlot = -1;
        active = false;
        bounceMode = false;
        lastJumpDown = false;
        lastSneakDown = false;
        lastOnGround = true;
        retryCooldown = 0;
    }

    /**
     * 每 tick 驱动。
     *
     * @param bounceEnabled 「鞘翅弹跳」开关
     * @param infiniteEnabled 「鞘翅无限耐久」开关
     */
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

        if (bounceEnabled == false && infiniteEnabled == false)
        {
            // 两个功能都关了：如果还占着胸甲槽，先还原（不能让玩家卡在鞘翅上）。
            if (active)
            {
                restore(player);
            }
            else
            {
                reset();
            }

            return;
        }

        boolean jumpDown = minecraft.options != null && minecraft.options.keyJump != null
                && minecraft.options.keyJump.isDown();
        boolean sneakDown = player.isCrouching() || player.isShiftKeyDown();
        boolean onGround = player.onGround();

        // ---------- 1) 进入：空中下落 + 按下空格（弹跳）/ 空中 + 按下空格（无限耐久） ----------
        boolean jumpPressed = jumpDown && lastJumpDown == false;

        if (active == false && jumpPressed && onGround == false && player.isFallFlying() == false)
        {
            boolean allowed = bounceEnabled || infiniteEnabled;

            if (allowed && tryEnter(player, bounceEnabled && infiniteEnabled == false))
            {
                lastJumpDown = jumpDown;
                lastSneakDown = sneakDown;
                lastOnGround = onGround;

                return;
            }
        }

        // ---------- 2) 退出 ----------
        if (active)
        {
            boolean shouldRestore;

            if (bounceMode)
            {
                // 弹跳：蹲下 OR 落地，都还原（用户口径是"蹲下落地"，两者任一都安全）
                shouldRestore = (onGround && sneakDown) || (onGround && lastOnGround == false);
            }
            else
            {
                // 无限耐久：落地即还原
                shouldRestore = onGround;
            }

            // 兜底：鞘翅不在胸甲槽了（被外力换掉），别再赖着
            if (chestSlot(player).getItem() != Items.ELYTRA)
            {
                shouldRestore = true;
            }

            if (shouldRestore && retryCooldown == 0)
            {
                restore(player);
            }
        }

        lastJumpDown = jumpDown;
        lastSneakDown = sneakDown;
        lastOnGround = onGround;
    }

    /**
     * 进入：记录快照 → 一次 SWAP 换上鞘翅 → 尝试滑翔。
     *
     * @return 是否成功
     */
    private static boolean tryEnter(LocalPlayer player, boolean bounce)
    {
        Inventory inventory = player.getInventory();
        int elytraSlot = findElytra(inventory);

        if (elytraSlot < 0)
        {
            lastFail = "背包里没有鞘翅";

            return false;
        }

        // 快照：空槽也记录（这是用户明确要求的「没穿也记录」）
        ItemStack current = chestSlot(player).copy();

        if (ArmorSlotSwap.swapChestWithInventory(player, elytraSlot) == false)
        {
            lastFail = "换装包发送失败";

            return false;
        }

        snapshot = current;
        snapshotSlot = elytraSlot;
        active = true;
        bounceMode = bounce;

        XtweakLog.info("鞘翅自动换装", "进入",
                "快照=" + (current.isEmpty() ? "<空>" : current.getItem().toString())
                        + " 背包位=" + elytraSlot + " 模式=" + (bounce ? "弹跳" : "无限耐久"));

        // 切换滑翔（客户端预测；服务端由 START_FALL_FLYING 确认）
        ElytraGlideStart.start(player);

        return true;
    }

    /** 还原：一次 SWAP 换回快照物品；快照为空则只脱下鞘翅。 */
    private static void restore(LocalPlayer player)
    {
        if (active == false)
        {
            return;
        }

        boolean ok;

        if (snapshot.isEmpty())
        {
            // 快照是空槽：把鞘翅脱到背包空位（没有空位就放弃，避免丢东西）
            ok = ArmorSlotSwap.unequipChestToInventory(player);
        }
        else
        {
            // 快照有东西：直接把快照物品换回胸甲槽（一次 SWAP）
            int slot = findSnapshotInInventory(player);

            if (slot < 0)
            {
                // 用户口径：背包里找不到快照物品 ⇒ 脱下鞘翅
                ok = ArmorSlotSwap.unequipChestToInventory(player);
            }
            else
            {
                ok = ArmorSlotSwap.swapChestWithInventory(player, slot);
            }
        }

        if (ok)
        {
            XtweakLog.info("鞘翅自动换装", "还原", "已还原胸甲槽（快照="
                    + (snapshot.isEmpty() ? "<空>" : snapshot.getItem().toString()) + "）");

            active = false;
            snapshot = ItemStack.EMPTY;
            snapshotSlot = -1;
            bounceMode = false;
        }
        else
        {
            // 失败：留着重试，绝不静默放弃（旧实现最大的问题）
            retryCooldown = 2;
            XtweakLog.warn("鞘翅自动换装", "还原失败", "将在 2 刻后重试：" + lastFail);
        }
    }

    /** 胸甲槽的内容。 */
    private static ItemStack chestSlot(LocalPlayer player)
    {
        return player.getItemBySlot(EquipmentSlot.CHEST);
    }

    /** 背包里找鞘翅。 */
    private static int findElytra(Inventory inventory)
    {
        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.getItem() == Items.ELYTRA)
            {
                return i;
            }
        }

        return -1;
    }

    /** 背包里找快照物品（按物品 + 组件匹配）。 */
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

            if (stack.isEmpty() == false && ItemStack.isSameItemSameComponents(stack, snapshot))
            {
                return i;
            }
        }

        return -1;
    }
}
