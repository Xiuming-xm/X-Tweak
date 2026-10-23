package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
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
    private static int holdTicks;
    private static Vec3 savedVelocity = Vec3.ZERO;
    private static int airTicks;
    private static boolean lastJumpDown;

    /** 判定正在下落的速度阈值（格/tick）。 */
    private static final double FALLING_VELOCITY = -0.08D;

    /** 起飞所需的最小离地 tick 数。 */
    private static final int MIN_AIR_TICKS = 3;

    /** 起飞重试窗口（tick）。 */
    private static final int TAKEOFF_WINDOW = 10;

    /** 换装包发到服务端并生效所需的等待 tick（低于此值发包基本必然失败）。 */
    private static final int PLAYER_SYNC_TICKS = 2;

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

    /**
     * 现在是否处于「切甲窗口」—— 需要客户端强制保持滑翔标志。
     *
     * <p>只有 {@code SWAPPED_OUT}（胸甲在胸甲槽里、等 2 tick 让服务端归零计数）
     * 与 {@code RESTORE}（正在换回鞘翅）这两个阶段需要。
     * 其它阶段一律返回 false，让原版自己说了算。</p>
     */
    public static boolean shouldKeepGlidingLocally()
    {
        return phase == Phase.SWAPPED_OUT || phase == Phase.RESTORE;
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
            // 已经穿着鞘翅：起滑翔即可。
            //
            // ⚠️ 但我们仍需要一个「切甲目标格」用于防耐久循环。
            // 旧实现在这条分支不设 partnerSlot ⇒ 之后切甲时 partnerSlot<0 直接 return
            // ⇒ 那一轮<b>根本没切甲</b>，耐久照掉；同时状态机以为自己在工作，
            // 造成「落地一次后再起飞就不对」的错觉（用户实测）。
            // 这里找一个可换出的背包格（任意可用胸甲位 / 空格），没有就保持 -1。
            partnerSlot = findSwapPartnerSlot(player);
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

        // ⚠️ 不再每 tick 都 start：
        // 客户端本地预测早就显示鞘翅了，但服务端可能还没处理那个 SWAP 包；
        // 此时 start() 必然失败，而服务端还会因 canGlide()=false 把玩家踢出滑翔
        // ⇒ 每 tick 试一次就是「起飞时疯狂扑腾」。
        // 改为：先等 PLAYER_SYNC_TICKS 让服务端消化换装包，再尝试；
        // 之后仍失败就按 INTERRUPT_RETRY_TICKS 间隔重试。
        int waited = TAKEOFF_WINDOW - takeoffTicks;

        if (waited < PLAYER_SYNC_TICKS)
        {
            return;
        }

        if (((waited - PLAYER_SYNC_TICKS) % INTERRUPT_RETRY_TICKS) != 0)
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

        // 落地重试期间（phase 仍是 GLIDING 但 partnerSlot>=0 且刚失败）不继续切甲循环。
        if (phaseTicks > 0 && partnerSlot >= 0)
        {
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
        // 切甲：换出胸甲 ⇒ <b>保持 HOLD 个 tick</b> ⇒ 换回鞘翅。
        //
        // 为什么不能在同一 tick 内换出又换回（实机证据）：
        //   用户实测「有切甲声，但耐久照样掉、滑翔毫无受阻」
        //   ⇒ 服务端把两个 ContainerClickPacket 一起处理，
        //     它 tick 结算 updateFallFlying 时胸甲槽已经又是鞘翅了
        //   ⇒ canGlide() 仍为 true ⇒ fallFlyTicks 不清零 ⇒ 耐久照掉。
        //
        // 所以必须让服务端在<b>它自己的某个 tick</b> 里看到「胸甲槽不是鞘翅」，
        // 也就是换出与换回之间要跨若干服务端 tick（含网络往返）。
        // HOLD 默认 2 tick：低延迟服足够，高延迟服可调到 3~4。
        // ============================================================

        if (ArmorSlotSwap.swapChestWithInventory(player, partnerSlot) == false)
        {
            glideTicks = 0;

            return;
        }

        // 进入「保持」阶段：不再发 start（发了也会因 canGlide 竞争而抖），
        // 只等 holdTicks 到期再换回。
        phase = Phase.SWAPPED_OUT;
        phaseTicks = 0;
        holdTicks = Math.max(1, Math.min(6, PersonalConfig.ElytraDurability.HOLD_TICKS.getIntegerValue()));
    }

    /**
     * SWAPPED_OUT：胸甲在胸甲槽里，<b>等 holdTicks</b> 让服务端完成一次 tick 结算
     * （它会看到 canGlide()=false ⇒ 退滑翔 ⇒ fallFlyTicks 归零），然后换回鞘翅。
     *
     * <p><b>这期间绝不再发 START_FALL_FLYING</b>：胸甲槽不是鞘翅时发包必然失败，
     * 每 tick 重试就是用户看到的「起飞/滑翔时不停扑腾」的来源。</p>
     */
    private static void tickSwappedOut(LocalPlayer player)
    {
        ++phaseTicks;

        // ⚠️ 抵消「切甲往下掉一下」：
        // 这段窗口里胸甲在胸甲槽 ⇒ 本地不再强制滑翔（否则与服务端退滑翔打架）
        // ⇒ 客户端真的短暂退出滑翔 ⇒ 原版物理把竖直速度往下拉 ⇒ 掉高度。
        // 这里把竖直速度<b>钳住不下降</b>（保持切甲前的那份），
        // 于是高度基本不变，恢复滑翔时也不会因为掉速而"往下掉一下"。
        if (savedVelocity.lengthSqr() > 1.0E-6D)
        {
            Vec3 now = player.getDeltaMovement();

            // 只保竖直分量：水平交给原版（不干预前进），竖直不允许比切甲前更低。
            double vy = Math.max(now.y, savedVelocity.y);

            player.setDeltaMovement(now.x, vy, now.z);
        }

        if (phaseTicks < holdTicks && phaseTicks < MAX_PHASE_TICKS)
        {
            return;
        }

        phase = Phase.RESTORE;
        phaseTicks = 0;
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
        // ⚠️ 必须检查换回结果（用户实测「小概率落地不会换回盔甲」）：
        // 旧代码不看返回值就清空 partnerSlot，失败后状态机彻底丢失目标
        // ⇒ 之后再也切不了甲（用户观察到「再次起飞也没有切甲行为」）。
        if (partnerSlot >= 0)
        {
            boolean restored = ArmorSlotSwap.swapChestWithInventory(player, partnerSlot);

            if (restored == false)
            {
                // 保留 partnerSlot，下个 tick 再试；最多重试几次避免无限卡住。
                if (++phaseTicks < MAX_PHASE_TICKS * 3)
                {
                    return;
                }

                XtweakLog.warn("鞘翅无限耐久", "收尾失败",
                        reason + " 时未能换回原装备（重试 " + phaseTicks + " 次），保留记录以便稍后重试");
            }
            else
            {
                XtweakLog.info("鞘翅无限耐久", "收尾", reason + "，已换回原装备");
            }
        }

        phase = Phase.IDLE;
        partnerSlot = -1;
        glideTicks = 0;
        phaseTicks = 0;
        takeoffTicks = 0;
        savedVelocity = Vec3.ZERO;
    }

    /** 胸甲槽里是否真的有鞘翅（供 mixin 判断能否强制滑翔）。 */
    public static boolean isChestHoldingElytra(LocalPlayer player)
    {
        return isWearingElytra(player);
    }

    /**
     * 找一格用于「切甲」的背包槽：优先空位。
     *
     * <p>切甲循环是「胸甲槽 ↔ 这个格子」的对称 SWAP，所以它必须是真实存在的格子。
     * 找不到（背包全满）时返回 -1，此时不做切甲循环（不会误判）。</p>
     */
    private static int findSwapPartnerSlot(LocalPlayer player)
    {
        var inventory = player.getInventory();

        for (int i = 0; i < 36; i++)
        {
            if (inventory.getItem(i).isEmpty())
            {
                return i;
            }
        }

        return -1;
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