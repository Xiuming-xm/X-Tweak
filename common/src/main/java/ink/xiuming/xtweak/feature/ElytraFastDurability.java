package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * <b>鞘翅无限耐久（周期切甲）+ 自动切换鞘翅</b>（2026-10-23 重写）。
 *
 * <h2>为什么必须切甲，不能用客户端欺骗</h2>
 *
 * <p>javap 实测 {@code updateFallFlying()}（{@code method_6053}）<b>第一句</b>就是
 * {@code if (level.isClientSide) return;} —— 扣耐久<b>只在服务端发生</b>。
 * 所以在客户端拦 {@code isFallFlying()} 毫无作用（实机已验证：平滑模式下耐久照样掉）。</p>
 *
 * <p>唯一可靠的办法是<b>让服务端看到胸甲槽不是鞘翅</b>：</p>
 * <pre>
 * 服务端 updateFallFlying：
 *   if (!canGlide()) { setSharedFlag(7, false); return; }   // 胸甲槽不是鞘翅 => 退出滑翔
 *   fallFlyTicks++;
 *   if (fallFlyTicks % 10 != 0) return;
 *   if ((fallFlyTicks / 10) % 2 != 0) return;               // 每 20 tick 才扣一次
 *   hurtAndBreak(1, ...)
 *
 * LivingEntity.tick：if (isGliding()) fallFlyTicks++ else fallFlyTicks = 0;
 * </pre>
 *
 * <p>切一次胸甲 => 服务端退滑翔 => {@code fallFlyTicks} 归零 => <b>永远到不了 20</b>。</p>
 *
 * <h2>五个阶段</h2>
 *
 * <table border="1">
 *   <caption>状态机</caption>
 *   <tr><th>阶段</th><th>行为</th></tr>
 *   <tr><td>{@code IDLE}</td><td>空中下落 + 按空格 => 从背包穿鞘翅（记下 partnerSlot）</td></tr>
 *   <tr><td>{@code TAKEOFF}</td><td>逐 tick 重试起滑翔（SWAP 要等一 tick 服务端才确认）</td></tr>
 *   <tr><td>{@code GLIDING}</td><td>累计到 swapTicks 就切一次甲（保存速度）</td></tr>
 *   <tr><td>{@code SWAPPED_OUT}</td><td>等滑翔被打断（服务端 canGlide()=false）</td></tr>
 *   <tr><td>{@code RESTORE}</td><td>换回鞘翅 + 确认穿上后重发 START_FALL_FLYING + 恢复速度</td></tr>
 * </table>
 *
 * <p>所有换装都是<b>对称 SWAP</b>（胸甲槽与同一个背包格），只记一个下标，
 * 换进换出用同一操作，不会"换了找不回来"。</p>
 */
public final class ElytraFastDurability
{
    private enum Phase
    {
        IDLE,
        TAKEOFF,
        GLIDING,
        SWAPPED_OUT,
        RESTORE
    }

    private static Phase phase = Phase.IDLE;

    /** 另一件物品所在的背包格（0~35）；-1 = 没有。 */
    private static int partnerSlot = -1;

    private static int glideTicks;
    private static int phaseTicks;
    private static int takeoffTicks;
    private static int interruptTicks;
    private static Vec3 savedVelocity = Vec3.ZERO;
    private static int airTicks;
    private static boolean lastJumpDown;

    /** 判定正在下落的速度阈值（格/tick）。 */
    private static final double FALLING_VELOCITY = -0.08D;

    /** 起飞所需的最小离地 tick 数。 */
    private static final int MIN_AIR_TICKS = 3;

    /** 起飞重试窗口（tick）。 */
    private static final int TAKEOFF_WINDOW = 10;

    /** 滑翔中断后重试间隔（tick）。 */
    private static final int INTERRUPT_RETRY_TICKS = 4;

    /** 单个阶段超时（tick）。 */
    private static final int MAX_PHASE_TICKS = 8;

    private ElytraFastDurability()
    {
    }

    /** 清空状态。 */
    public static void reset()
    {
        phase = Phase.IDLE;
        partnerSlot = -1;
        glideTicks = 0;
        phaseTicks = 0;
        takeoffTicks = 0;
        interruptTicks = 0;
        savedVelocity = Vec3.ZERO;
        airTicks = 0;
        lastJumpDown = false;
    }

    /** 是否由我们接管着胸甲槽。 */
    public static boolean isActive()
    {
        return phase != Phase.IDLE;
    }

    /**
     * 每 tick 驱动。
     *
     * @param autoSwitch    空中按空格自动穿鞘翅起飞
     * @param swapTicks     滑翔多少 tick 后切一次甲（小于 20）
     * @param cycleEnabled  是否做切甲循环
     * @param preserveSpeed 是否保存/恢复速度
     */
    public static void onClientTick(boolean autoSwitch, int swapTicks, boolean cycleEnabled,
            boolean preserveSpeed)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            reset();

            return;
        }

        if (minecraft.screen != null)
        {
            return;
        }

        LocalPlayer player = minecraft.player;

        boolean onGround = player.onGround();
        boolean jumpDown = minecraft.options != null && minecraft.options.keyJump != null
                && minecraft.options.keyJump.isDown();
        boolean jumpPressed = jumpDown && lastJumpDown == false;
        boolean falling = player.getDeltaMovement().y < FALLING_VELOCITY;

        airTicks = onGround ? 0 : airTicks + 1;

        switch (phase)
        {
            case IDLE -> tickIdle(player, autoSwitch, onGround, falling, jumpPressed);
            case TAKEOFF -> tickTakeoff(player, onGround);
            case GLIDING -> tickGliding(player, onGround, swapTicks, cycleEnabled, preserveSpeed);
            case SWAPPED_OUT -> tickSwappedOut(player);
            case RESTORE -> tickRestore(player, preserveSpeed);
        }

        lastJumpDown = jumpDown;
    }

    private static void tickIdle(LocalPlayer player, boolean autoSwitch, boolean onGround,
            boolean falling, boolean jumpPressed)
    {
        glideTicks = 0;

        if (autoSwitch == false || onGround || jumpPressed == false || falling == false
                || airTicks < MIN_AIR_TICKS || player.isFallFlying())
        {
            return;
        }

        if (isWearingElytra(player))
        {
            ElytraGlideStart.start(player);
            phase = Phase.TAKEOFF;
            takeoffTicks = TAKEOFF_WINDOW;

            return;
        }

        int elytraSlot = findElytraInInventory(player);

        if (elytraSlot < 0)
        {
            return;
        }

        if (ArmorSlotSwap.swapChestWithInventory(player, elytraSlot) == false)
        {
            return;
        }

        partnerSlot = elytraSlot;
        phase = Phase.TAKEOFF;
        takeoffTicks = TAKEOFF_WINDOW;

        XtweakLog.info("鞘翅无限耐久", "起飞", "已从背包第 " + elytraSlot + " 格穿上鞘翅");

        ElytraGlideStart.start(player);
    }

    private static void tickTakeoff(LocalPlayer player, boolean onGround)
    {
        if (player.isFallFlying())
        {
            phase = Phase.GLIDING;
            glideTicks = 0;
            takeoffTicks = 0;

            return;
        }

        if (onGround || --takeoffTicks <= 0)
        {
            phase = onGround ? Phase.IDLE : Phase.GLIDING;
            takeoffTicks = 0;

            return;
        }

        if (isWearingElytra(player) == false)
        {
            return;
        }

        ElytraGlideStart.start(player);
    }

    private static void tickGliding(LocalPlayer player, boolean onGround, int swapTicks,
            boolean cycleEnabled, boolean preserveSpeed)
    {
        if (onGround)
        {
            restoreAndIdle(player, "落地");

            return;
        }

        if (player.isFallFlying() == false)
        {
            glideTicks = 0;

            if (isWearingElytra(player) == false)
            {
                return;
            }

            if (++interruptTicks < INTERRUPT_RETRY_TICKS)
            {
                return;
            }

            interruptTicks = 0;
            ElytraGlideStart.start(player);

            return;
        }

        interruptTicks = 0;

        if (cycleEnabled == false)
        {
            return;
        }

        ++glideTicks;

        int trigger = Math.max(2, Math.min(19, swapTicks));

        if (glideTicks < trigger || partnerSlot < 0)
        {
            return;
        }

        if (preserveSpeed)
        {
            savedVelocity = player.getDeltaMovement();
        }

        // ============================================================
        // 关键：在<b>同一 tick</b> 内走完「换胸甲 → 立刻换回鞘翅 → 重发滑翔」。
        //
        // 旧实现把这三步拆到 SWAPPED_OUT / RESTORE 两个阶段（跨 2~8 tick），
        // 滑翔中断太久 ⇒ 速度衰减 ⇒ 速度低时 tryToStartFallFlying 又容易失败
        // ⇒ 用户看到的「速度一降就开始扑腾（滑翔/站立来回切）」。
        //
        // 现在：SWAP 换胸甲后立刻再 SWAP 换回（两次点击在同一个 tick 内发完），
        // 滑翔最多只中断 1 tick，速度几乎不受影响。
        //
        // 服务端仍会看到「胸甲槽短暂不是鞘翅」并可能退滑翔，
        // 但我们当刻就重发 START_FALL_FLYING，下一 tick 就恢复。
        // ============================================================

        // ① 换胸甲进来（制造 canGlide()=false 的时机）
        boolean swappedOut = ArmorSlotSwap.swapChestWithInventory(player, partnerSlot);

        // ② 立刻换回鞘翅（同一个 tick）
        boolean swappedBack = false;

        if (swappedOut)
        {
            swappedBack = ArmorSlotSwap.swapChestWithInventory(player, partnerSlot);
        }

        if (swappedOut == false || swappedBack == false)
        {
            glideTicks = 0;

            return;
        }

        // ③ 确认鞘翅真的回到胸甲槽了，再重发滑翔
        if (isWearingElytra(player))
        {
            ElytraGlideStart.start(player);
        }

        // ④ 恢复速度（跳过这一 tick 的损失）
        if (preserveSpeed && savedVelocity.lengthSqr() > 1.0E-6D)
        {
            player.setDeltaMovement(savedVelocity);
        }

        savedVelocity = Vec3.ZERO;
        glideTicks = 0;
        phase = Phase.GLIDING;
        phaseTicks = 0;
    }

    private static void tickSwappedOut(LocalPlayer player)
    {
        ++phaseTicks;

        if (player.isFallFlying() == false || phaseTicks >= MAX_PHASE_TICKS)
        {
            phase = Phase.RESTORE;
            phaseTicks = 0;
        }
    }

    private static void tickRestore(LocalPlayer player, boolean preserveSpeed)
    {
        if (partnerSlot < 0 || ArmorSlotSwap.swapChestWithInventory(player, partnerSlot) == false)
        {
            if (++phaseTicks >= MAX_PHASE_TICKS * 2)
            {
                reset();
            }

            return;
        }

        if (isWearingElytra(player))
        {
            ElytraGlideStart.start(player);
        }

        if (preserveSpeed && savedVelocity.lengthSqr() > 1.0E-6D)
        {
            player.setDeltaMovement(savedVelocity);
        }

        phase = Phase.GLIDING;
        phaseTicks = 0;
        glideTicks = 0;
        savedVelocity = Vec3.ZERO;
    }

    private static void restoreAndIdle(LocalPlayer player, String reason)
    {
        if (partnerSlot >= 0)
        {
            ArmorSlotSwap.swapChestWithInventory(player, partnerSlot);
        }

        XtweakLog.info("鞘翅无限耐久", "收尾", reason + "，已换回原装备");

        phase = Phase.IDLE;
        partnerSlot = -1;
        glideTicks = 0;
        phaseTicks = 0;
        takeoffTicks = 0;
        savedVelocity = Vec3.ZERO;
    }

    private static boolean isWearingElytra(LocalPlayer player)
    {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);

        return chest.isEmpty() == false && chest.is(Items.ELYTRA);
    }

    private static int findElytraInInventory(LocalPlayer player)
    {
        var inventory = player.getInventory();

        for (int i = 0; i < 36; i++)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.is(Items.ELYTRA))
            {
                return i;
            }
        }

        return -1;
    }
}