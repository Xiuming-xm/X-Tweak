package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>鞘翅无限耐久 · ②「绕过行为」（2 游戏刻一轮的周期换甲）</b> —— 自己的小状态机，
 * 与「自动切换鞘翅 / 落地还原」（{@link ElytraAutoSwitch}）<b>没有任何共用的状态变量</b>。
 *
 * <h2>1. 用户口径</h2>
 *
 * <p>滑翔过程中每「切换间隔」（{@code PersonalConfig.ElytraDurability.SWAP_INTERVAL}，默认 18）游戏刻
 * 执行一次，<b>用 2 游戏刻完成</b>：</p>
 *
 * <pre>
 * 第 1 刻：把胸甲槽的鞘翅换成「快照」（盔甲 / 空）  → phase = OUT
 * 第 2 刻：把「快照」换回鞘翅，并重新进入滑翔状态     → phase = IDLE
 * </pre>
 *
 * <p>理论上只有 1 刻是穿着快照的。</p>
 *
 * <h2>2. 为什么这样就能「无限耐久」——原版结算时序（javap 实测）</h2>
 *
 * <pre>
 * LivingEntity.updateFallFlying()：整个方法体被 if (!level.isClientSide) 包住（纯服务端结算）
 *   if (!canGlide()) { setSharedFlag(7, false); return; }        // 没穿能滑翔的鞘翅 → 清滑翔标志
 *   i = fallFlyTicks + 1;
 *   if (i % 10 == 0) { j = i / 10; if (j % 2 == 0) → 随机挑一个装备槽 hurtAndBreak(1); }
 * LivingEntity.tick() 尾部：if (isFallFlying()) fallFlyTicks++ else fallFlyTicks = 0;
 * </pre>
 *
 * <p>⇒ 扣耐久只发生在<b>连续滑翔的第 20 / 40 / 60… 刻</b>（{@code i % 10 == 0} 且 {@code i/10} 为偶数）。</p>
 *
 * <p>⇒ 只要服务端在某一刻看到 {@code canGlide() == false}（胸甲槽不是可滑翔鞘翅），
 * <b>当刻不扣耐久</b>，而且下一刻 {@code fallFlyTicks} 直接归零 —— 计数永远爬不到 20。
 * 间隔默认 18 &lt; 20，就是为了留出 2 刻的余量。</p>
 *
 * <h2>3. ⚠️ 本功能最容易踩死的坑：补发 START_FALL_FLYING 会把滑翔<b>停掉</b></h2>
 *
 * <p>javap 实测 {@code ServerGamePacketListenerImpl.handlePlayerCommand} 的
 * START_FALL_FLYING 分支（偏移 245-262）本体就是：</p>
 *
 * <pre>
 * if (!player.tryToStartFallFlying()) player.stopFallFlying();
 * </pre>
 *
 * <p>也就是说：<b>服务端已经认为你在滑翔时补发这个包 = 滑翔被 stopFallFlying() 停掉</b>
 * （因为 {@code tryToStartFallFlying()} 的第一条 {@code !isFallFlying()} 不成立）。
 * 历史上「滑翔 / 站立来回扑腾」的根因就是「每 tick 重发包」这条路径。</p>
 *
 * <p>所以本类的「接回滑翔」窗口遵守两条铁律：</p>
 * <ol>
 *   <li>只在 <b>{@code client.player.isFallFlying() == false}</b> 时才发
 *       （{@link ElytraGlideStart#start} 内部已有这个守卫，它还会先做本地预测
 *       {@code tryToStartFallFlying()}，失败就不发包）；</li>
 *   <li><b>去抖 + 有界重试</b>：连续 {@value #FALSE_STREAK_REQUIRED} 刻都「未在滑翔」才补发一枪，
 *       一轮最多补 {@value #MAX_SENDS_PER_ROUND} 次。<b>绝不每 tick 重发</b>；
 *       也绝不像旧实现那样「发一次就永久收手」—— 每一轮绕过都必然让服务端清标志，
 *       只发一次等于把「服务端偶尔拒一发」变成「永久掉下去」。
 *       误发的最坏后果只是服务端 {@code stopFallFlying()}，3 刻后下一次重试会重新接上。</li>
 * </ol>
 *
 * <p><b>⚠️ 不许拿「客户端还在滑翔（{@code isFallFlying()==true}）」当解除武装的理由</b>（也<b>不</b>据此解除）——
 * 换回鞘翅后的一两刻客户端往往仍是 true（服务端清 flag 的同步包还没到），
 * 据此解除会漏掉真正需要补的那一枪，玩家就会在滑翔中途掉下去。
 * 完整时间线、去抖理由与「为什么这样安全」见 {@code tickReattachWatch} 的方法注释。</p>
 *
 * <h2>4. 为什么换回鞘翅之后<b>必须</b>补一次包（而不是让它自然恢复）</h2>
 *
 * <p>服务端在第 1 刻看到胸甲槽不是鞘翅 ⇒ {@code canGlide() == false} ⇒
 * 把 flag 7 清掉。这个清除要 1~2 刻才同步回客户端。等客户端看到
 * {@code isFallFlying() == false} 时，本地标志位已经和服务端一致了，
 * <b>这时候补发的那一次 START_FALL_FLYING</b> 才会在服务端被当成「重新起飞」接受
 * （那时换回鞘翅的容器点击早已先到，{@code canGlide()} 为真）。</p>
 *
 * <h2>5. 让位规则（只读别人的账，绝不抢）</h2>
 *
 * <ul>
 *   <li>{@link ArmorSlotSwap#isActive(EquipmentSlot)}：胸甲槽上有一笔别的功能的换甲账
 *       ⇒ 不开始新的一轮（已经在 OUT 中则必须完成）；</li>
 *   <li>{@link ElytraSwapState#isActive()}：鞘翅弹跳正占着胸甲槽 ⇒ 同上。</li>
 * </ul>
 *
 * <p><b>只由一级开关门控</b>：{@code XTweakConfigs.Features.ELYTRA_DURABILITY}
 * （间隔取 {@code PersonalConfig.ElytraDurability.SWAP_INTERVAL}）。</p>
 *
 * <p><b>纯客户端</b>：只用原版容器点击原语 + 原版 START_FALL_FLYING 包。</p>
 */
public final class ElytraDurabilityBypass
{
    /** 自己的小状态机：{@code IDLE} 计时中；{@code OUT} 胸甲槽正穿着「快照」，必须换回来。 */
    private enum Phase
    {
        IDLE,
        OUT
    }

    /** {@code Inventory} 的可用下标上界（0~35）。 */
    private static final int INVENTORY_SIZE = 36;

    /** 快捷栏下标上界（0~8）：这一档一次 SWAP 就能对调，是原子的。 */
    private static final int HOTBAR_SIZE = 9;

    /**
     * 「接回滑翔」观察窗的上限（刻）。
     *
     * <p>用户要求「≥10 刻，建议 20」：窗口要覆盖「服务端清掉 flag 7 → 同步包到达客户端」
     * 的往返（本地/低延迟 1~3 刻，高延迟服务器更久），再留出补发那一枪的余量。</p>
     */
    private static final int REATTACH_WATCH_TICKS = 20;

    /**
     * 本轮绕过最多补发几次 {@code START_FALL_FLYING}（<b>有界重试</b>）。
     *
     * <p>为什么需要重试：每一轮绕过都<b>必然</b>让服务端清掉标志 7（那正是耐久归零的机制），
     * 所以每一轮都必须把滑翔接回来。只要那一次发包有任何闪失（服务端那一 tick 的状态、
     * 时序、RTT 抖动、服务端 mod 干预），旧实现（成功即永久解除武装、每轮只发一次）
     * 就会让玩家<b>一路掉下去且再也没人补包</b>。有界重试把最坏情况从「永久掉」压成「几百毫秒顿挫」。</p>
     */
    private static final int MAX_SENDS_PER_ROUND = 4;

    /**
     * 连续观察到几刻「未在滑翔」才补发（<b>去抖</b>）。
     *
     * <p>3 刻 ≈ 150ms：如果是 LAN（用户的服务端就是同机 LAN，RTT≈1ms），
     * 服务端若真在滑翔，它那条 true 同步早该到了 —— 所以「连续 3 刻 false」才补发是安全的。
     * 反过来，若我们误判、在服务端还认为在滑翔时补了一发，服务端也只会
     * {@code stopFallFlying()} 把标志清掉，而<b>下一轮重试（3 刻后）会重新接上</b>。</p>
     */
    private static final int FALSE_STREAK_REQUIRED = 3;

    /**
     * 「接回失败」后暂停开启新一轮的刻数（<b>生存模式保命阀</b>）。
     *
     * <p>实机故障：一旦服务端开始拒绝补发，玩家会在半空掉下去（生存模式还会摔掉很多血）。
     * 窗口到期且确认「没在滑翔、也没着地」时，说明这一轮彻底失败 —— 此时
     * <b>停 3 秒不再换甲</b>，让玩家自己按空格把滑翔接回来，避免我们刚接上又被他自己的
     * 按键/服务端状态打断（实机表现就是「扑腾几下再摔」）。</p>
     */
    private static final int FAILURE_COOLDOWN_TICKS = 60;

    /**
     * 「实际换甲间隔」的<b>安全上限（刻）</b> —— 与配置项 {@code 切换间隔} 取小。
     *
     * <h2>为什么必须钳</h2>
     *
     * <p>原版扣耐久的时机是<b>连续滑翔的第 20 刻</b>：服务端
     * {@code LivingEntity.updateFallFlying()} 里 {@code i = fallFlyTicks + 1}，
     * {@code i % 20 == 0} 时才 {@code hurtAndBreak(1)}。也就是说：只要「两次换出之间的滑翔刻数」
     * 一到 20，就会真掉 1 点耐久 —— 我们的换出必须<b>赶在它之前</b>被服务端看到。</p>
     *
     * <p>而「轮次间隔」并不等于配置值：一轮结束后还要等客户端看到 flag 7 变 false
     * （{@link #FALSE_STREAK_REQUIRED} 刻去抖）+ 补发 + 服务端确认，实测 <b>+3 刻</b>。
     * 所以配置 18 时的真实轮次间隔是 <b>21 刻</b>（实机日志 44/48 轮都是 21）——
     * 21 &gt; 20，于是相位每轮漂 1 刻，大约每 20 轮正好撞上扣耐久那一 tick，
     * 表现就是「偶尔掉一点耐久」（实机在 04:38:58 从 0/432 掉到 1/432）。</p>
     *
     * <h2>13 是怎么算出来的</h2>
     *
     * <pre>
     * 扣耐久临界：服务端 fallFlyTicks == 19（第 20 刻结算）
     * 需要预留：  +3 刻轮次固定开销（去抖+补发+确认）
     *           +1 刻客户端 flag 7 同步滞后（客户端的 glideTicks 比服务端 fallFlyTicks 小）
     *           +2 刻网络/服务端 tick 抖动余量
     * ⇒ 13 + 3 + 1 + 2 = 19 ≤ 19  ⇒ 换出一定赶在扣耐久之前
     * </pre>
     *
     * <p>配置值 &lt; 13 时按配置走（更频繁、更保险，只是顿挫多一点）；配置值 &gt; 13
     * 会被钳到 13，<b>不会</b>让耐久有掉的风险。</p>
     */
    private static final int SAFE_INTERVAL_MAX_TICKS = 13;

    /**
     * 「一轮最长墙钟时间」兜底（纳秒）—— 与刻数无关的第二道安全阀。
     *
     * <p>为什么光有刻数不够：上面 {@link #SAFE_INTERVAL_MAX_TICKS} 的推导假设「13 刻 = 650ms」。
     * 但客户端一旦掉帧 / 掉刻（GUI 打开、区块爆量、GC），一个客户端刻可能被拉长到 80~150ms，
     * 13 刻就变成 1.0~2.0 秒 —— 直接跨过服务端的扣耐久周期（20 刻 ≈ 1 秒），耐久照掉。
     * 服务端掉 TPS 也是同理（服务端的 20 刻会被拉长，但我们这边的 13 刻没变，反而更安全；
     * 真正危险的是**任何一侧让「换出间隔」在墙钟上被拉长**）。</p>
     *
     * <p>所以这里再加一道「距上一次换出超过 700ms 就立刻换」的兜底 ——
     * 它对 TPS / 掉帧 / GC 全部自适应，且比「估算 TPS 再换算间隔」更直接：
     * 不用猜服务端一会儿快一会儿慢，直接按真实时间卡死。<b>700ms &lt; 1000ms 的扣耐久周期，
     * 留 300ms 给「换出去 → 服务端看到 → 计数归零」的往返。</b></p>
     */
    private static final long SAFE_ROUND_WALL_NANOS = 700_000_000L;

    /**
     * 墙钟兜底触发时仍要求的最小刻数 —— 防止「刚换完又到点」把轮次挤成 1~2 刻。
     *
     * <p>正常 20 TPS 下 700ms = 14 刻，本项不会生效；它只在上面那种「刻被拉得很长」的病态情况下
     * 起作用，那时也要保证至少隔 4 刻（≈200ms 以上）才允许下一轮，避免自己把自己卡进 OUT。</p>
     */
    private static final int MIN_TICKS_BEFORE_WALL_DEADLINE = 4;

    /** 上一次「换出（开始一轮）」的墙钟时间（{@link System#nanoTime()}）；0 = 还没开始过。 */
    private static long lastRoundNanos;

    /** 速度重装：换出前记下的客户端速度（{@code deltaMovement}）。 */
    private static net.minecraft.world.phys.Vec3 savedVelocity = net.minecraft.world.phys.Vec3.ZERO;

    /** 速度重装：本轮有没有待归还的速度。 */
    private static boolean velocityPending;

    /** 速度重装：本轮是否真的出现过「未在滑翔」（只有出现过才有速度损失、才需要归还）。 */
    private static boolean falseSeenWhilePending;

    /** 滑翔姿态纠正：本轮是否已看到「服务端清掉滑翔标志」（看到过 ⇒ 换回鞘翅后必须补发一次包把服务端接回来）。 */
    private static boolean serverClearedSeen;

    /** 当前阶段（本类唯一的状态机变量）。 */
    private static Phase phase = Phase.IDLE;

    /** {@code IDLE} 下的滑翔刻数（只在「真的在滑翔 + 胸甲槽是可滑翔鞘翅」时递增）。 */
    private static int glideTicks;

    /** {@code OUT} 阶段用来换回去的那一格（{@code Inventory} 下标 0~35）。 */
    private static int stashSlot = -1;

    /** 「接回滑翔」观察窗还剩几刻（0 = 没武装）。 */
    private static int reattachTicks;

    /** 本轮窗口里<b>连续</b>观察到「客户端未在滑翔」的刻数（一旦滑翔/胸甲槽不对就清零）。 */
    private static int falseStreak;

    /** 本轮窗口里已经补发了几次 {@code START_FALL_FLYING}（上限 {@link #MAX_SENDS_PER_ROUND}）。 */
    private static int sendsThisRound;

    /** 接回彻底失败后的冷却（> 0 时不开新一轮，见 {@link #FAILURE_COOLDOWN_TICKS}）。 */
    private static int failureCooldown;

    private ElytraDurabilityBypass()
    {
    }

    /** 换世界 / 重生：把计时、OUT 窗口、暂存格、接回窗口全部作废。 */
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

    /** 每 tick 驱动（{@code MinecraftTickMixin} 的 {@code Minecraft.tick()} TAIL 调用）。 */
    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            reset();

            return;
        }

        LocalPlayer player = minecraft.player;

        // ---- 0) 接回滑翔观察窗：与 phase 无关，先推进 ----
        // 放在最前面：它可能刚在上一刻被武装，越早处理越不容易错过「客户端看到 flag 7 = false」那一格。
        tickReattachWatch(player);

        // ---- 0.5) 接回失败后的保命冷却：只倒数，不影响上面的窗口/下面的 OUT 收尾 ----
        if (failureCooldown > 0)
        {
            --failureCooldown;
        }

        // ---- 1) OUT：必须完成（把鞘翅换回胸甲槽），中途一律不许开新的一轮 ----
        if (phase == Phase.OUT)
        {
            finishOut(player);

            return;
        }

        // ---- 2) 一级开关 ----
        if (XTweakConfigs.Features.ELYTRA_DURABILITY.getBooleanValue() == false)
        {
            glideTicks = 0;

            return;
        }

        // ---- 3) 只在「真的在滑翔 + 胸甲槽就是能滑翔的鞘翅」时计数 ----
        if (player.isFallFlying() == false || canGlideFromChest(player) == false)
        {
            glideTicks = 0;
            lastRoundNanos = 0L;

            return;
        }

        // ---- 4) 让位：别的功能正占着胸甲槽 ----
        // 刻意不计数、也不清零：等它们放手，这一刻马上就能换
        //（用户要的是「每 N 刻一次」，不是「等 N 刻才能开始」）。
        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST) || ElytraSwapState.isActive())
        {
            XtweakLog.once("elytraDurabilityBypass.yield",
                    "鞘翅无限耐久", "绕过", "胸甲槽被别的功能占着（换甲账本 / 鞘翅弹跳）—— 本轮让位");

            return;
        }

        // 配置值是「期望间隔」，但实际轮次间隔还要加上「去抖+补发+确认」的固定开销（实测 +3 刻）。
        // 原版扣耐久在连续滑翔第 20 刻结算 ⇒ 实际间隔超过 19 就会偶尔真掉耐久（实机已复现：
        // 配置 18 → 实测 21 刻 → 每 20 轮左右掉 1 点）。所以这里把实际间隔钳在
        // SAFE_INTERVAL_MAX_TICKS，保证换出永远赶在扣耐久之前。
        boolean adaptiveRate = PersonalConfig.ElytraDurability.ADAPTIVE_RATE.getBooleanValue();

        // 自适应速率：完全由「距上次换出的真实时间」决定（首次进入滑翔先起算）。
        if (adaptiveRate && lastRoundNanos == 0L)
        {
            lastRoundNanos = System.nanoTime();
        }

        // 固定间隔：只在关闭「自适应速率」时生效，并且为保证永不掉耐久仍钳在安全上限内。
        int interval = adaptiveRate
                ? Integer.MAX_VALUE
                : Math.min(Math.max(1, PersonalConfig.ElytraDurability.SWAP_INTERVAL.getIntegerValue()),
                        SAFE_INTERVAL_MAX_TICKS);

        // 自适应速率：距上次换出 ≥700ms 就立刻换（对掉帧 / GC / 低 TPS 自动加快）。
        boolean wallDeadline = adaptiveRate
                && lastRoundNanos != 0L
                && System.nanoTime() - lastRoundNanos >= SAFE_ROUND_WALL_NANOS;

        if (++glideTicks < interval && wallDeadline == false)
        {
            return;
        }

        // ---- 4.5) 保命冷却：上一轮接回彻底失败后先停一会儿，别把玩家刚接回来的滑翔又换下去 ----
        if (failureCooldown > 0)
        {
            glideTicks = 0;

            return;
        }

        // ---- 5) 第 1 刻：把鞘翅换成「快照」 ----
        if (ArmorSlotSwap.canClick(player) == false)
        {
            // 这一刻点不动（界面/光标挡着）：保留 glideTicks，下一 tick 继续。
            return;
        }

        int slot = pickStashSlot(player);

        if (slot < 0)
        {
            // 背包全满、又没有可用的快照暂存格：这一轮做不了。
            // 清零后重新计时（下一轮再试），绝不硬来（宁可掉一点耐久，也不能把物品弄丢）。
            XtweakLog.once("elytraDurabilityBypass.noStash",
                    "鞘翅无限耐久", "绕过", "找不到可用的暂存格（背包满 / 快照格被占）—— 本轮跳过");

            glideTicks = 0;

            return;
        }

        if (ArmorSlotSwap.swapChestWithInventory(player, slot) == false)
        {
            // 没发出点击 ⇒ 不算开始一轮，下一 tick 重试（glideTicks 保持 >= interval）。

            return;
        }

        stashSlot = slot;
        phase = Phase.OUT;

        // 记下这一轮真正开始的墙钟时间：后面的「自适应速率」用它判断该不该换下一轮。
        lastRoundNanos = System.nanoTime();

        // 速度重装：换出前把客户端当前速度存下来，等接回滑翔后原样写回（抵消窗口掉速）。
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

        // 每 18 刻一轮，用 DEBUG 级；NORMAL 档位下只留「首轮已执行」那一条。
        XtweakLog.debug("鞘翅无限耐久", "绕过", "第 1 刻：鞘翅 → 背包第 {} 格，胸甲槽 = 快照", slot);

        XtweakLog.once("elytraDurabilityBypass.firstRound", "鞘翅无限耐久", "绕过",
                "首轮绕过已执行（第 1 刻换出鞘翅 → 第 2 刻换回并接回滑翔）");
    }

    /**
     * {@code OUT} 阶段的收尾：把「快照」换回鞘翅。
     *
     * <p>两种收尾方式：</p>
     * <ol>
     *   <li>胸甲槽已经是能滑翔的鞘翅（玩家自己换回来了 / 服务端回滚）⇒ 直接结束这一轮；</li>
     *   <li>其余情况 ⇒ 用同一个槽换回去；失败就保持 OUT 每 tick 重试
     *       —— 这一刻玩家正穿着盔甲往下掉，绝不能放弃。</li>
     * </ol>
     *
     * <p>⚠️ 2026-10-24：<b>这里刻意不再判断「落地」</b>。旧实现在 {@code player.onGround()}
     * 时直接结束本轮、不换回鞘翅，理由是「落地时盔甲穿在身上正是想要的终点」——
     * 但滑翔擦地 / 贴到方块边缘时 {@code onGround()} 会短暂为真，而那一刻玩家其实还在飞：
     * 于是鞘翅被永久留在暂存格、玩家在半空掉下去（与「自动切换鞘翅」里那个假落地是同一类假阳性）。
     * <b>「到底有没有真落地」只由 {@link ElytraAutoSwitch#onClientTick()} 判定</b>
     * （它要求 {@code onGround() && !isFallFlying()}，真落地后下一 tick 会把快照里的盔甲还回去），
     * 本轮换甲只机械地「换出去 → 换回来」，不在别人的职责上做决定。</p>
     */
    private static void finishOut(LocalPlayer player)
    {
        if (canGlideFromChest(player))
        {
            endRound(true);

            return;
        }

        if (stashSlot < 0)
        {
            // 不该发生；真发生了也不能把状态机卡死在 OUT。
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

        // 滑翔姿态纠正：本轮看到过服务端清标志 ⇒ 胸甲槽已经换回鞘翅，现在补发一次真正让服务端接回滑翔。
        // 点击包在同一条连接上先发，所以服务端一定是「先 chest=鞘翅、再处理 START_FALL_FLYING」⇒ 会接受。
        if (serverClearedSeen)
        {
            serverClearedSeen = false;

            if (PersonalConfig.ElytraDurability.PSEUDO_SMOOTH.getBooleanValue())
            {
            serverClearedSeen = true;

            // 胸甲槽已经是鞘翅 ⇒ 这一刻就能补发，必须立刻发：否则服务端会长时间停在「落体」，
            // 而「滑翔中使用烟花」的判定看的就是服务端标志 ⇒ 实机表现就是「开了功能用不了烟花」。
            if (canGlideFromChest(player))
            {
                serverClearedSeen = false;
                sendGlidePacket(player);
            }
            }
        }

        endRound(true);
    }

    /** 结束一轮：回到 IDLE、重新计时，并按需武装「接回滑翔」窗口（含本轮重试计数清零）。 */
    private static void endRound(boolean armReattach)
    {
        phase = Phase.IDLE;
        glideTicks = 0;
        stashSlot = -1;

        if (armReattach)
        {
            // 新一轮窗口：连续 false 计数与本轮补发次数都从头算。
            falseStreak = 0;
            sendsThisRound = 0;
            reattachTicks = REATTACH_WATCH_TICKS;
        }
    }

    /**
     * 「接回滑翔」观察窗：换回鞘翅之后，盯着客户端那条 flag 7，必要时<b>有界重试</b>补发
     * {@code START_FALL_FLYING}。
     *
     * <h2>1. ⚠️ 绝不能拿 {@code isFallFlying() == true} 当「这一轮不需要补包」的证据</h2>
     *
     * <p>客户端那条 flag 7 <b>只由服务端同步包驱动</b>；我们换回鞘翅的那一刻，
     * 客户端<b>往往还是 true</b>（服务端 {@code setSharedFlag(7,false)} 的同步包还在路上）。真实时间线：</p>
     *
     * <pre>
     * 客户端 T   刻：换出鞘翅（发换装包 P1）
     * 服务端 S1  刻：收到 P1 → canGlide()==false → setSharedFlag(7,false) → 发同步包（往客户端飞）
     * 客户端 T+1 刻：换回鞘翅（发 P2），武装本窗口
     * 客户端 T+2 刻：本方法第一次跑 —— 此刻同步包<b>通常还没到</b>，isFallFlying() 仍是 true
     * </pre>
     *
     * <p>如果因为 {@code isFallFlying() == true} 就解除武装，那么等 T+3/T+4 同步包到达、
     * 客户端真的变成 false 时已经<b>没人补包了</b> ⇒ 服务端 flag 一直是 false ⇒
     * <b>玩家在滑翔中途直接掉下去</b>（这就是用户实机报的「一瞬间变回站立然后下落」）。</p>
     *
     * <h2>2. 为什么是「有界重试」而不是「每轮只发一次」</h2>
     *
     * <p>每一轮绕过都<b>必然</b>让服务端清掉标志 7（那正是耐久归零的机制），
     * 所以每一轮都必须把滑翔接回来。旧实现「成功即永久解除武装、每轮只发一次」只要那一枪有任何闪失
     * （服务端那一 tick 的状态、时序、RTT 抖动，或服务端 mod 干预），玩家就会<b>一路掉下去且再也没人补</b>。
     * 现在改成：客户端连续 {@value #FALSE_STREAK_REQUIRED} 刻都处于「未在滑翔」才补发一枪，
     * 一轮最多补 {@value #MAX_SENDS_PER_ROUND} 次。</p>
     *
     * <p><b>为什么这样安全</b>：就算我们误判、在服务端还认为在滑翔时补了一发，
     * 服务端也只会走 {@code if (!player.tryToStartFallFlying()) player.stopFallFlying();}
     * 把标志清掉 —— 而<b>3 刻后的下一次重试会把它重新接上</b>。最坏情况是几百毫秒的顿挫，
     * 而不是「永久掉下去」。{@value #FALSE_STREAK_REQUIRED} 刻 ≈150ms 的去抖也保证：
     * LAN 下服务端若真在滑翔，它那条 true 同步早就到了，不会白白多发。</p>
     *
     * <h2>3. 窗口内的判定顺序（其余逻辑没动）</h2>
     *
     * <ol>
     *   <li>{@code onGround()} ⇒ 解除武装并返回（在地上补这个包纯属找事）；</li>
     *   <li>胸甲槽不是可滑翔鞘翅 ⇒ {@code falseStreak = 0} 后返回（等换装包在服务端生效，窗口照常倒数）；</li>
     *   <li>{@code isFallFlying()} 为真 ⇒ {@code falseStreak = 0} 后返回（<b>服务端认了，但刻意不解除武装</b>
     *       —— 让窗口按刻数自然到期，万一后面又被清掉还能救）；</li>
     *   <li>否则（客户端确实处于未滑翔）⇒ {@code ++falseStreak}；连续
     *       {@value #FALSE_STREAK_REQUIRED} 刻且本轮补发次数 &lt; {@value #MAX_SENDS_PER_ROUND} 时
     *       调 {@link ElytraGlideStart#start}，成功就计数 + 清零连续计数。</li>
     * </ol>
     */
    private static void tickReattachWatch(LocalPlayer player)
    {
        if (reattachTicks <= 0)
        {
            return;
        }

        --reattachTicks;

        // ---- 速度重装 + 滑翔姿态纠正（都在本 tick 的渲染之前生效）----
        //
        // 速度重装：本轮出现过「未在滑翔」⇒ 滑翔物理中断过、掉过速；在重新进入滑翔的这一刻
        // 把换出前记下的速度原样写回（只写一次）。
        //
        // 滑翔姿态纠正：服务端清掉「滑翔标志 7」会同步到客户端（姿态/视角跳一下）。开启后不等 3 刻去抖，
        // 而是<b>本 tick 立刻</b>由客户端把标志重新置 true（同 tick、渲染之前，所以画面不跳），
        // 再补发一次 START_FALL_FLYING 让服务端也接回来（服务端此刻 flag 7 已为 false，会接受）。
        boolean pseudoSmooth = PersonalConfig.ElytraDurability.PSEUDO_SMOOTH.getBooleanValue();
        boolean restoreVelocity = PersonalConfig.ElytraDurability.RESTORE_VELOCITY.getBooleanValue();

        boolean chestGlidable = canGlideFromChest(player);

        // ⚠️ OUT 阶段（胸甲槽临时是盔甲）也要允许做本地姿态纠正：服务端清标志的同步包
        // 有一半概率正好落在这一格。以前这里被 canGlideFromChest 挡住 ⇒ 客户端会站着不动一帧
        //（实机「滑翔姿态纠正还是会时不时站起来一下」就是这条）。补发包要等胸甲槽换回鞘翅之后。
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
            // 没走滑翔姿态纠正那条（已经自己接回滑翔）⇒ 把掉的速度补回来。
            player.setDeltaMovement(savedVelocity);
            velocityPending = false;
            falseSeenWhilePending = false;
        }

        // ⓪ 泡在水里：原版 {@code Player.tryToStartFallFlying()} 自带 {@code !isInWater()}，
        //    水里根本不允许起飞滑翔 —— 这不是故障，是滑翔理所当然地结束了（实机 2026-10-24
        //    「飞进海里 ⇒ 补发 14 次全被本地拒绝 ⇒ 报 WARN」就是这条）。静默收摊，别报假警。
        if (player.isInWater())
        {
            reattachTicks = 0;

            XtweakLog.debug("鞘翅无限耐久", "接回滑翔", "进入水中 ⇒ 滑翔结束，不再补发");

            return;
        }

        // ① 落地了：这一枪不该发（在地上补 START_FALL_FLYING 只会被服务端拒掉 / 立刻停掉）。
        if (player.onGround())
        {
            reattachTicks = 0;

            return;
        }

        // ② 胸甲槽还不是能滑翔的鞘翅：等换装包在服务端生效（窗口照常倒数）。
        if (canGlideFromChest(player) == false)
        {
            falseStreak = 0;

            if (reattachTicks == 0)
            {
                onReattachWindowExpired(player, player.isFallFlying());
            }

            return;
        }

        // ③ 服务端认了（客户端在滑翔）：清掉连续计数，但<b>不解除武装</b> ——
        //    让窗口按刻数自然到期，万一紧接着又被清掉还来得及救。
        if (player.isFallFlying())
        {
            falseStreak = 0;

            if (reattachTicks == 0)
            {
                onReattachWindowExpired(player, true);
            }

            return;
        }

        // ④ 客户端确实处于「未在滑翔」：连续 3 刻才算数（去抖），再补发。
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

    /**
     * 接回窗口到期的统一收尾：打日志 + 判定「这一轮是不是彻底失败」。
     *
     * <p><b>彻底失败</b> = 窗口跑完，客户端既没在滑翔、也没着地 —— 玩家正在半空往下掉。
     * 这时：① 记一条 WARN（默认日志级别就能看见）；② 开
     * {@link #FAILURE_COOLDOWN_TICKS} 刻冷却，<b>先停一会儿不再换甲</b>，让玩家自己按空格
     * 把滑翔接回来 —— 否则我们会在他刚接上的下一刻又把鞘翅换下去，实机表现就是
     * 「扑腾几下再摔」（生存模式还会摔掉大量血）；③ 动作栏给一句提示，用来保命。</p>
     */
    private static void onReattachWindowExpired(LocalPlayer player, boolean fallFlying)
    {
        // 水里 / 已经在滑翔 / 已着地：都不是「接回失败」，静默收摊（水里那条见 tickReattachWatch ⓪）。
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
            // 提示失败不影响主流程
        }
    }

    // ==================================================================
    // 内部
    // ==================================================================

    /**
     * <b>只发包、不做本地预测</b>的「通知服务端重新滑翔」—— 滑翔姿态纠正专用。
     *
     * <p>{@link ElytraGlideStart#start} 会先做本地预测，而滑翔姿态纠正已经由客户端把标志置回 true 了，
     * 那时 {@code isFallFlying()} 为真 ⇒ start() 会直接 return false、一个包都不发，
     * 服务端就永远停在「落体」。所以这里绕开本地预测，只发一个原版 START_FALL_FLYING
     * （服务端此刻 flag 7 已被它自己清掉，{@code tryToStartFallFlying()} 会接受）。</p>
     *
     * <p>纯客户端、只用原版包；异常一律吞掉（发不出去就当这一轮失败，下一轮会再补）。</p>
     */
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
            // 发不出去不致命
        }
    }
    /** 胸甲槽里这件东西现在能不能滑翔（唯一判据）。 */
    private static boolean canGlideFromChest(LocalPlayer player)
    {
        return LivingEntity.canGlideUsing(player.getItemBySlot(EquipmentSlot.CHEST), EquipmentSlot.CHEST);
    }

    /**
     * 选一个「暂存格」：把鞘翅换出胸甲槽时先放这里。
     *
     * <p>优先用 {@link ElytraDurabilitySnapshot#parkedSlot()}：那正是起飞换装留下的那一格，
     * 它此刻装的应当就是「快照物品」（或该是空的）。用同一格做中转的好处是
     * <b>整轮换甲只动两个槽位</b>，收尾后背包布局和起飞前一模一样。</p>
     *
     * <p>没有快照（玩家自己穿的鞘翅，不是我们换的）或者那一格已经不匹配时，
     * 退而找一个<b>空格</b>，同样优先快捷栏（0~8 走单包原子 SWAP）。</p>
     *
     * @return 背包下标 0~35；找不到返回 -1
     */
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
