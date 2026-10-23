package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * <b>鞘翅无限耐久 + 自动切换鞘翅</b>（2026-10-23 完整重写）。
 *
 * <h2>原版扣耐久的精确算式（javap 实测 1.21.11）</h2>
 *
 * <p>{@code LivingEntity.aiStep} 偏移 498：{@code if (isFallFlying()) updateFallFlying();}</p>
 *
 * <p>{@code updateFallFlying()}（{@code method_6053}）：</p>
 * <pre>
 * if (level.isClientSide) return;                          // 只服务端结算
 * if (!canGlide()) { setSharedFlag(7, false); return; }    // ← 关键闸门
 * fallFlyTicks++;
 * if (fallFlyTicks % 10 != 0) return;
 * if ((fallFlyTicks / 10) % 2 != 0) return;                // ⇒ 每 20 tick 才扣一次
 * hurtAndBreak(1, ...)
 * </pre>
 *
 * <p>胸甲槽不是鞘翅 ⇒ 服务端 {@code canGlide()} 为假 ⇒ 退出滑翔；而
 * {@code LivingEntity.tick} 里 {@code if (isGliding()) fallFlyTicks++ else fallFlyTicks = 0}
 * ⇒ <b>计数归零，永远到不了 20</b>。这就是「切一次胸甲再换回」能永久免耐久的原理。</p>
 *
 * <h2>三个阶段（本类）</h2>
 *
 * <ol>
 *   <li><b>起飞</b>（自动切换鞘翅）：空中下落 + 按下空格 ⇒ 把背包里的鞘翅换进胸甲槽、
 *       记住"另一件物品"所在格（{@link #partnerSlot}）、起滑翔；</li>
 *   <li><b>滑翔中</b>：每 {@code SWAP_TICKS} tick 用一次 SWAP 把胸甲换进来、等滑翔被打断、
 *       再换回鞘翅 + 当刻重发 {@code START_FALL_FLYING} + <b>恢复切甲前的速度</b>；</li>
 *   <li><b>落地</b>：再 SWAP 一次把胸甲换回去（鞘翅回背包）。</li>
 * </ol>
 *
 * <p>所有换装都是<b>对称 SWAP</b>（胸甲槽 ↔ 同一个背包格），所以只需要记住那一格的下标，
 * 换进换出用的是同一个操作，不会出现"换了却找不回来"。</p>
 *
 * <h2>为什么不会减速</h2>
 *
 * <p>切甲窗口内保存 {@code deltaMovement}，恢复滑翔的当刻写回去 ——
 * 中断那几 tick 里原版物理造成的水土流失（重力 / 阻力）不再累积。
 * <b>不需要烟花</b>：烟花只负责加速，与耐久无关。</p>
 */
public final class ElytraFastDurability
{
    private enum Phase
    {
        /** 没在管（不在滑翔、也没穿我们换的鞘翅）。 */
        IDLE,
        /** 正常滑翔中，累计到 trigger 就开始切甲。 */
        GLIDING,
        /** 胸甲已换进来，等滑翔被打断。 */
        SWAPPED_OUT,
        /** 该换回鞘翅了。 */
        RESTORE
    }

    private static Phase phase = Phase.IDLE;

    /**
     * 「另一件物品」所在的背包格（0~35）。
     *
     * <p>换装时这个格子装的是<b>胸甲</b>（或空），胸甲槽装的是鞘翅；
     * 所以再对它 SWAP 一次就能换回去。</p>
     */
    private static int partnerSlot = -1;

    /** 这一轮已滑翔的 tick 数。 */
    private static int glideTicks;

    /** 当前阶段已过的 tick 数（超时兜底）。 */
    private static int phaseTicks;

    /** 切甲前保存的速度。 */
    private static Vec3 savedVelocity = Vec3.ZERO;

    /** 连续离地 tick 数（起飞判定用）。 */
    private static int airTicks;

    /** 滑翔中断后，距离下次重试还有多少 tick。 */
    private static int interruptTicks;

    private static boolean lastJumpDown;
    private static boolean lastOnGround = true;

    /** 判定「正在下落」的竖直速度阈值（格/tick）。 */
    private static final double FALLING_VELOCITY = -0.08D;

    /** 起飞所需的最小离地 tick 数（起跳瞬间不触发）。 */
    private static final int MIN_AIR_TICKS = 3;

    /** 单个阶段的超时（tick），防卡死。 */
    private static final int MAX_PHASE_TICKS = 8;

    /** 滑翔中断后重试间隔（tick）—— 太快会与"退滑翔"打架。 */
    private static final int INTERRUPT_RETRY_TICKS = 4;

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
        savedVelocity = Vec3.ZERO;
        airTicks = 0;
        lastJumpDown = false;
        lastOnGround = true;
    }

    /** 这一轮是否由我们接管着胸甲槽。 */
    public static boolean isActive()
    {
        return phase != Phase.IDLE;
    }

    /**
     * 每 tick 驱动。
     *
     * @param autoSwitch    「自动切换鞘翅」子项（空中按空格自动穿鞘翅起飞）
     * @param swapTicks     滑翔多少 tick 后切一次甲（&lt; 20）
     * @param cycleEnabled  是否做切甲循环（= 无限耐久；关掉就只是自动穿脱）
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
        double vy = player.getDeltaMovement().y;
        boolean falling = vy < FALLING_VELOCITY;

        airTicks = onGround ? 0 : airTicks + 1;

        // ---- 阶段推进 ----
        switch (phase)
        {
            case IDLE -> tickIdle(player, autoSwitch, onGround, falling, jumpPressed);

            case GLIDING -> tickGliding(player, onGround, swapTicks, cycleEnabled, preserveSpeed);

            case SWAPPED_OUT -> tickSwappedOut(player);

            case RESTORE -> tickRestore(player, preserveSpeed);
        }

        lastJumpDown = jumpDown;
        lastOnGround = onGround;
    }

    // ==================================================================
    // IDLE：尝试起飞（自动切换鞘翅）
    // ==================================================================

    private static void tickIdle(LocalPlayer player, boolean autoSwitch, boolean onGround,
            boolean falling, boolean jumpPressed)
    {
        glideTicks = 0;

        if (autoSwitch == false || onGround || jumpPressed == false || falling == false
                || airTicks < MIN_AIR_TICKS || player.isFallFlying())
        {
            return;
        }

        // 已经穿着鞘翅：不需要换，直接起滑翔。
        if (isWearingElytra(player))
        {
            ElytraGlideStart.start(player);
            phase = Phase.GLIDING;
            glideTicks = 0;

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

        // 换完之后：胸甲槽=鞘翅，原来的东西在 elytraSlot 里 ⇒ 那就是 partnerSlot。
        partnerSlot = elytraSlot;
        phase = Phase.GLIDING;
        glideTicks = 0;
        phaseTicks = 0;

        XtweakLog.info("鞘翅无限耐久", "起飞", "已从背包第 " + elytraSlot + " 格穿上鞘翅");

        ElytraGlideStart.start(player);
    }

    // ==================================================================
    // GLIDING：滑翔中，到点就切一次甲
    // ==================================================================

    private static void tickGliding(LocalPlayer player, boolean onGround, int swapTicks,
            boolean cycleEnabled, boolean preserveSpeed)
    {
        // 落地：把胸甲换回去，结束这一轮。
        if (onGround)
        {
            restoreAndIdle(player, "落地");

            return;
        }

        if (player.isFallFlying() == false)
        {
            // ⚠️ 绝不能每 tick 都去 start()：
            //    tryToStartFallFlying() 要求 canGlide()（胸甲槽是鞘翅），
            //    而切甲窗口里胸甲槽正好不是鞘翅 ⇒ 必然失败；
            //    每 tick 重试 + 服务端反复 setSharedFlag(7,false) 就会出现
            //    用户看到的「滑翔/站立来回切」。所以这里只在<b>确实穿着鞘翅</b>时，
            //    且每 INTERRUPT_RETRY_TICKS tick 才重试一次。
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

        // 正常滑翔中：清零中断计数。
        interruptTicks = 0;

        // 切甲循环关闭：只维持滑翔，不动装备。
        if (cycleEnabled == false && phaseTicks == 0)
        {
            return;
        }

        ++glideTicks;

        int trigger = Math.max(2, Math.min(19, swapTicks));

        if (glideTicks < trigger || partnerSlot < 0)
        {
            return;
        }

        // ---- 切甲：胸甲换进来 ----
        if (preserveSpeed)
        {
            savedVelocity = player.getDeltaMovement();
        }

        if (ArmorSlotSwap.swapChestWithInventory(player, partnerSlot) == false)
        {
            glideTicks = 0;

            return;
        }

        phase = Phase.SWAPPED_OUT;
        phaseTicks = 0;
    }

    // ==================================================================
    // SWAPPED_OUT：等滑翔被打断（服务端 canGlide()=false ⇒ 退滑翔）
    // ==================================================================

    private static void tickSwappedOut(LocalPlayer player)
    {
        ++phaseTicks;

        if (player.isFallFlying() == false || phaseTicks >= MAX_PHASE_TICKS)
        {
            phase = Phase.RESTORE;
            phaseTicks = 0;
        }
    }

    // ==================================================================
    // RESTORE：换回鞘翅 + 立刻重发 START_FALL_FLYING + 恢复速度
    // ==================================================================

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

        // 只在鞘翅真的回到胸甲槽之后才重发 START_FALL_FLYING ——
        // 否则 tryToStartFallFlying() 必然失败（canGlide()=false），
        // 反复发会在客户端/服务端形成"滑翔↔站立"抖动。
        if (isWearingElytra(player))
        {
            ElytraGlideStart.start(player);
        }

        if (preserveSpeed && savedVelocity.lengthSqr() > 1.0E-6D)
        {
            // 把切甲前存的速度写回去，跳过中断窗口里的重力/阻力损失。
            player.setDeltaMovement(savedVelocity);
        }

        phase = Phase.GLIDING;
        phaseTicks = 0;
        glideTicks = 0;
        savedVelocity = Vec3.ZERO;
    }

    /** 落地收尾：把胸甲换回去。 */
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
        savedVelocity = Vec3.ZERO;
    }

    // ==================================================================
    // 工具
    // ==================================================================

    private static boolean isWearingElytra(LocalPlayer player)
    {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);

        return chest.isEmpty() == false && chest.is(Items.ELYTRA);
    }

    /** 背包里找鞘翅（0~35）。 */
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
