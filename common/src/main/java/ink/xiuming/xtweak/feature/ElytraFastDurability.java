package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * <b>鞘翅无限耐久 —— 快速切甲循环</b>（2026-10-23 按原作行为重写）。
 *
 * <h2>原版扣耐久的精确算式（javap 实测 1.21.11）</h2>
 *
 * <p>{@code LivingEntity.aiStep} 偏移 498：</p>
 * <pre>
 * if (isFallFlying()) { updateFallFlying(); }
 * </pre>
 *
 * <p>{@code updateFallFlying()}（intermediary {@code method_6053}）：</p>
 * <pre>
 * if (level.isClientSide) return;              // 只服务端结算
 * if (!canGlide()) { setSharedFlag(7, false); return; }   // ← 关键闸门
 * fallFlyTicks++;
 * if (fallFlyTicks % 10 != 0) return;
 * if ((fallFlyTicks / 10) % 2 != 0) return;    // ⇒ 每 20 tick 扣一次
 * hurtAndBreak(1, ...) on 随机一个已装备可损槽位
 * </pre>
 *
 * <h2>为什么「切一次胸甲再切回」能永久免耐久</h2>
 *
 * <p>胸甲槽不是鞘翅时 {@code canGlide()} 为 false ⇒ 服务端走
 * {@code setSharedFlag(7,false)} 退出滑翔；而 {@code LivingEntity.tick} 里
 * {@code if (isGliding()) fallFlyTicks++ else fallFlyTicks = 0}
 * ⇒ <b>计数归零，永远到不了 20</b>。</p>
 *
 * <h2>为什么原版那套不减速（本类的核心）</h2>
 *
 * <ul>
 *   <li><b>切甲窗口极短</b>：一次 SWAP 把胸甲换进去，等服务端退滑翔（约 1~2 tick），
 *       立刻再 SWAP 换回鞘翅并<b>当刻重发 {@code START_FALL_FLYING}</b>；</li>
 *   <li><b>速度保存/恢复</b>：切甲前把 {@code deltaMovement} 存下来，
 *       恢复滑翔的当刻写回去 —— 这样中断的那几 tick 不会因重力/阻力掉速；</li>
 *   <li>不做任何「等确认才继续」的同步等待（旧实现正是因此中断太久 ⇒ 严重减速）。</li>
 * </ul>
 *
 * <h2>为什么不需要烟花</h2>
 *
 * <p>烟花只负责“加速”，和耐久无关。本类只在切甲窗口内保存/恢复速度，
 * 滑翔本身仍由原版物理推进，所以<b>不需要用烟花</b>。</p>
 */
public final class ElytraFastDurability
{
    /** 一个循环的阶段。 */
    private enum Phase
    {
        /** 正常滑翔中，计数。 */
        GLIDING,
        /** 胸甲已换进去，等滑翔被打断。 */
        SWAPPED_OUT,
        /** 该换回鞘翅了。 */
        RESTORE
    }

    private static Phase phase = Phase.GLIDING;

    /** 当前这一轮已经滑翔了多少 tick。 */
    private static int glideTicks;

    /** 当前阶段已经过了多少 tick（超时兜底）。 */
    private static int phaseTicks;

    /** 切甲前保存的速度。 */
    private static Vec3 savedVelocity = Vec3.ZERO;

    /** 鞘翅在背包里的下标（-1 = 没找到）。 */
    private static int elytraSlot = -1;

    /** 阶段超时上限（防止卡在某个阶段）。 */
    private static final int MAX_PHASE_TICKS = 6;

    private ElytraFastDurability()
    {
    }

    /** 清空状态（换世界 / 关功能）。 */
    public static void reset()
    {
        phase = Phase.GLIDING;
        glideTicks = 0;
        phaseTicks = 0;
        savedVelocity = Vec3.ZERO;
        elytraSlot = -1;
    }

    /**
     * 每 tick 驱动。
     *
     * @param triggerTicks 滑翔多少 tick 后开始切甲（必须 &lt; 20，默认 10）
     * @param preserveSpeed 是否保存/恢复速度（消除减速）
     */
    public static void onClientTick(int triggerTicks, boolean preserveSpeed)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            reset();

            return;
        }

        LocalPlayer player = minecraft.player;

        // 没穿鞘翅 / 没在滑翔：全部归零，等下一次起飞。
        if (isWearingElytra(player) == false)
        {
            if (phase != Phase.GLIDING || glideTicks != 0)
            {
                reset();
            }

            return;
        }

        switch (phase)
        {
            case GLIDING -> tickGliding(player, triggerTicks, preserveSpeed);
            case SWAPPED_OUT -> tickSwappedOut(player);
            case RESTORE -> tickRestore(player, preserveSpeed);
        }
    }

    // ------------------------------------------------------------------
    // 阶段 1：正常滑翔，累计到 trigger 就开始切甲
    // ------------------------------------------------------------------

    private static void tickGliding(LocalPlayer player, int triggerTicks, boolean preserveSpeed)
    {
        if (player.isFallFlying() == false)
        {
            // 还没起飞（或刚好被打断）：计数清零后等它滑翔起来。
            glideTicks = 0;

            return;
        }

        ++glideTicks;

        int trigger = Math.max(2, Math.min(19, triggerTicks));

        if (glideTicks < trigger)
        {
            return;
        }

        // ---- 开始切甲：把胸甲换进胸甲槽 ----
        elytraSlot = findElytraInInventory(player);

        if (elytraSlot < 0)
        {
            // 背包里没有可换的胸甲（只有身上这件鞘翅）：不动，继续飞。
            glideTicks = 0;

            return;
        }

        if (preserveSpeed)
        {
            savedVelocity = player.getDeltaMovement();
        }

        if (ArmorSlotSwap.swapChestWithInventory(player, elytraSlot) == false)
        {
            glideTicks = 0;

            return;
        }

        phase = Phase.SWAPPED_OUT;
        phaseTicks = 0;
    }

    // ------------------------------------------------------------------
    // 阶段 2：等滑翔被打断（服务端处理完切甲、canGlide=false ⇒ 退滑翔）
    // ------------------------------------------------------------------

    private static void tickSwappedOut(LocalPlayer player)
    {
        ++phaseTicks;

        // 已经不在滑翔，或等够了：立刻进入恢复阶段。
        if (player.isFallFlying() == false || phaseTicks >= MAX_PHASE_TICKS)
        {
            phase = Phase.RESTORE;
            phaseTicks = 0;
        }
    }

    // ------------------------------------------------------------------
    // 阶段 3：换回鞘翅 + 立刻重发 START_FALL_FLYING + 恢复速度
    // ------------------------------------------------------------------

    private static void tickRestore(LocalPlayer player, boolean preserveSpeed)
    {
        // 用同一个下标再 SWAP 一次：胸甲槽 ↔ 背包格 对调回来。
        boolean restored = elytraSlot >= 0
                && ArmorSlotSwap.swapChestWithInventory(player, elytraSlot);

        if (restored == false)
        {
            // 换回失败：下一 tick 再来，但别无限卡住。
            if (++phaseTicks >= MAX_PHASE_TICKS * 2)
            {
                reset();
            }

            return;
        }

        // 当刻重新起滑翔（不等服务端确认）——
        // 这是「不减速」的关键：滑翔状态尽快恢复，物理才不会掉速。
        ElytraGlideStart.start(player);

        if (preserveSpeed && savedVelocity.lengthSqr() > 1.0E-6D)
        {
            // 把切甲前存的速度写回去：跳过中断窗口里的重力/阻力损失。
            player.setDeltaMovement(savedVelocity);
        }

        phase = Phase.GLIDING;
        phaseTicks = 0;
        glideTicks = 0;
        elytraSlot = -1;
        savedVelocity = Vec3.ZERO;
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private static boolean isWearingElytra(LocalPlayer player)
    {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);

        return chest.isEmpty() == false && chest.is(net.minecraft.world.item.Items.ELYTRA);
    }

    /**
     * 背包里找一件<b>胸甲类</b>物品（0~35，<b>不含装备槽</b>）。
     *
     * <p>找不到时返回 -1（此时不切甲，继续正常飞）。</p>
     */
    private static int findElytraInInventory(LocalPlayer player)
    {
        var inventory = player.getInventory();

        for (int i = 0; i < 36; i++)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty())
            {
                continue;
            }

            // 任意能装到 CHEST 的非鞘翅装备（胸甲 / 皮革衣 …）
            if (stack.is(net.minecraft.world.item.Items.ELYTRA) == false
                    && isChestEquippable(stack))
            {
                return i;
            }
        }

        return -1;
    }

    /** 这件物品能否装到胸甲槽（用 EQUIPPABLE 组件判，模组胸甲同样有效）。 */
    private static boolean isChestEquippable(ItemStack stack)
    {
        try
        {
            var equippable = stack.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);

            return equippable != null && equippable.slot() == EquipmentSlot.CHEST;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }
}
