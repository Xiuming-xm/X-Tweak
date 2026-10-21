package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>无限鞘翅耐久（换甲重置）</b> —— 2026-10-17 新增。
 *
 * <h2>1. 机制（全部由 javap 证实，不猜）</h2>
 *
 * <p>掉耐久只发生在服务端的 {@code LivingEntity.updateFallFlying()} 里：</p>
 *
 * <pre>
 * checkFallDistanceAccumulation();
 * if (this.level().isClientSide()) return;              // ← 纯服务端，客户端改本地字段无效
 * if (!this.canGlide()) { this.setSharedFlag(7, false); return; }
 * int n = this.fallFlyTicks + 1;
 * if (n % 10 != 0) return;
 * int k = n / 10;
 * if (k % 2 != 0) { gameEvent(ELYTRA_GLIDE); return; }  // 只放游戏事件
 * ... hurtAndBreak(1, this, 随机一个装备槽) ...
 * </pre>
 *
 * <p>⇒ {@code n = 20, 40, 60…} 才真正扣 1 点耐久，也就是<b>连续滑翔到第 20 / 40 / 60 刻</b>
 * 各扣 1 点（{@code k = 2, 4, 6} 为偶数时才走扣耐久分支）。</p>
 *
 * <p>{@code LivingEntity.tick()} 末尾：</p>
 *
 * <pre>
 * if (this.isFallFlying()) this.fallFlyTicks++;
 * else                     this.fallFlyTicks = 0;       // ← 不滑翔就整型归零
 * </pre>
 *
 * <p>而 {@code isFallFlying()} 是 {@code canGlide()} 的结果：</p>
 *
 * <pre>
 * canGlide() = !onGround() &amp;&amp; !isPassenger() &amp;&amp; !hasEffect(LEVITATION)
 *              &amp;&amp; 任一装备槽的 ItemStack.has(DataComponents.GLIDER)
 *                  &amp;&amp; 该物品的 Equippable.slot == 该槽 &amp;&amp; !nextDamageWillBreak()
 * </pre>
 *
 * <p>⇒ <b>唯一的纯客户端办法就是「换甲」</b>：在跨过第 20 刻之前把胸甲从鞘翅换成别的胸甲，
 * 服务端下一次 {@code aiStep()} 就会因为 {@code canGlide()} 为 false 把共享标记 7 置 false，
 * 随后 {@code tick()} 末尾把 {@code fallFlyTicks} 归零；再把鞘翅换回来重新进入滑翔，
 * 计数器从 0 重新开始，就永远跨不过扣耐久的那一刻。</p>
 *
 * <h2>2. 换甲会中断滑翔 ⇒ 必须自己把滑翔重新接上（本功能最大的风险点）</h2>
 *
 * <p>切掉鞘翅的那一刻，服务端与客户端都会停止滑翔，玩家开始自由落体。因此每一轮换甲都必须
 * 在换回鞘翅后<b>重新触发进入滑翔</b>，否则就是「把人摔下来」。</p>
 *
 * <p>javap 实测客户端进入滑翔的<b>唯一</b>路径在 {@code LocalPlayer.aiStep()}（偏移 640~699）：</p>
 *
 * <pre>
 * if (input.keyPresses.jump() &amp;&amp; !flag &amp;&amp; !flag2 &amp;&amp; !onClimbable()
 *         &amp;&amp; this.tryToStartFallFlying()) {
 *     this.connection.send(new ServerboundPlayerCommandPacket(this,
 *             ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
 * }
 * </pre>
 *
 * <p>也就是说原版是「跳跃键被按下 + {@code Player.tryToStartFallFlying()} + 发包」三步。本功能
 * 直接照这三步做（不伪造按键）：</p>
 *
 * <ol>
 *   <li>{@code Player.tryToStartFallFlying()}（javap：{@code isFallFlying() == false &amp;&amp;
 *       canGlide() &amp;&amp; !isInWater()} ⇒ {@code startFallFlying()} ⇒
 *       {@code setSharedFlag(7, true)}，返回 true）—— 客户端本地立刻恢复滑翔预测；</li>
 *   <li>手工发 {@code ServerboundPlayerCommandPacket(player, START_FALL_FLYING)}；</li>
 *   <li>服务端 {@code ServerGamePacketListenerImpl.handlePlayerCommand} 的该分支
 *       （javap 偏移 245~262）：{@code if (!player.tryToStartFallFlying())
 *       player.stopFallFlying();} —— 服务端也把滑翔接回去。</li>
 * </ol>
 *
 * <p>发包的顺序是安全的：换回鞘翅的 {@code ServerboundContainerClickPacket} 先发，命令包后发，
 * 服务端按到达顺序处理，处理命令包时胸甲槽里已经是鞘翅。</p>
 *
 * <h2>3. 为什么还要「等服务端把滑翔标记落下来」才换回去</h2>
 *
 * <p>服务端只在<b>某一个 tick 的 aiStep 里</b>看到「没在滑翔」才会归零计数器，而 tick 末尾又会
 * 因为标记还是 true 而 {@code fallFlyTicks++}。如果换出去的窗口太短（两个点击落在同一个
 * 服务端 tick 里），服务端根本没机会看到「未滑翔」，这一轮就白换。所以：</p>
 *
 * <ul>
 *   <li>{@code 换甲刻数} 是「<b>刻意停留</b>的刻数」（默认 4，范围 2~20，见第 8 节）；</li>
 *   <li>除此之外还有一条 <b>3 刻硬下限</b>（发包后至少 3 刻）；</li>
 *   <li>并且必须等客户端那条共享标记 7 真的被服务端同步成 false（
 *       {@code player.isFallFlying() == false}，最多再等 10 刻），<b>看到之后再保持 2 个完整刻</b>
 *       才换回 —— 它<b>只可能</b>来自服务端（客户端没有本地停滑翔的路径，javap 实测
 *       {@code LocalPlayer} 里零处 {@code stopFallFlying}/{@code setSharedFlag}），所以这条信号
 *       就是「服务端已经把计数器归零了」的证据。</li>
 * </ul>
 *
 * <p>等到之后再换回鞘翅、再重进滑翔，{@code fallFlyTicks} 必然从 0 重新计数。</p>
 *
 * <h2>4. 安全阀（宁可失效，不许摔人）</h2>
 *
 * <p>任何一条不满足就<b>这一刻什么都不做</b>（不换甲、不点击）：</p>
 * <ol>
 *   <li>玩家没在滑翔（{@code isFallFlying() == false}）—— 包括已经落地；</li>
 *   <li>血量 ≤ 3 颗心，或这一刻正在挨打（{@code hurtTime > 0}）；</li>
 *   <li>附近 8 格内有敌对生物（{@code Monster}）；</li>
 *   <li>脚下 8 格内不是全空（贴近地面 / 贴水 / 贴岩浆）—— 万一重进滑翔失败，
 *       这个高度还剩得下反应时间；没加载的区块按空气处理（会判成「空」）；</li>
 *   <li>背包里没有一件「能穿在胸甲槽、且不是滑翔翼」的备用胸甲（记一条 once 日志）；</li>
 *   
 *   <li>重进滑翔失败（已经落地、入水、被拴住）—— 只记一条 once 日志，绝不硬塞。</li>
 * </ol>
 *
 * <h2>5. 配置项语义</h2>
 *
 * <ul>
 *   <li>{@code 每轮滑翔刻数}（默认 <b>12</b>，5~19）：客户端计数器到这么多刻就换甲。
 *       <b>必须 &lt; 20</b>，否则扣耐久的那一刻已经发生。实际生效值还会被
 *       <b>往返余量</b>再压一次（见下面第 7 节），所以把它调大不会更危险，
 *       但也不会真的超过安全上限。</li>
 *   <li>{@code 换甲刻数}（默认 <b>4</b>，2~20）：胸甲<b>刻意停留</b>这么多刻（见第 3 / 8 节，
 *       另外还有 3 刻硬下限与「看到服务端停滑翔后再保持 2 刻」）。</li>
 *   <li>{@code 是否切回原胸甲}（默认<b>关</b>）：落地后把鞘翅换下、把备用胸甲穿回去；
 *       一旦重新离地（起跳 / 走下悬崖）立刻把鞘翅换回来，保证随时还能滑翔。
 *       关掉时落地<b>不动</b>装备（鞘翅继续穿着），这是最安全的默认。</li>
 * </ul>
 *
 * <h2>6. 纯客户端 / 副作用</h2>
 *
 * <p>只用原版客户端 API：{@code MultiPlayerGameMode.handleInventoryMouseClick}
 * （{@link ArmorSlotSwap}）、{@code Player.tryToStartFallFlying}、
 * {@code ServerboundPlayerCommandPacket}。不含任何自定义包、不往服务端写字段。
 * 服务端视角看到的是「玩家在背包里快速换了一下胸甲、又点了一下跳跃」。</p>
 *
 * <p><b>已知副作用</b>：① 每轮换甲都会真的中断一次滑翔（客户端与服务端各停 2~4 刻），
 * 高度会掉一点点、第三人称看起来会「抖一下」；② 切到胸甲的那几刻护甲值反而更高，
 * 但鞘翅的附魔（例如滑翔相关的属性）会短暂消失；③ 备用胸甲要占一个快捷栏缓冲格
 * （见 {@link ArmorSlotSwap} 的账本说明）。</p>
 *
 * <h2>7. D-2（2026-10-17）：按实测往返自适应触发点 —— 「实测仍掉耐久」的修复</h2>
 *
 * <p>用户实机反馈开着本功能仍然掉耐久。根因不是「换甲逻辑没跑」，而是
 * <b>余量被网络往返吃掉</b>：旧代码只看客户端该 {@code getFallFlyingTicks()}，
 * 到配置值就发换甲包；而扣耐久看的是<b>服务端</b>该计数器，从发包到服务端真的
 * 看到 {@code !canGlide()} 至少一个单程，再等标志位 7 同步回来又一个单程。
 * 用户存档里 {@code elytraDurabilityGlideTicks = 18}，离扣耐久的 19 只剩 1 刻，
 * 于是几乎每一轮都会被服务端先跑到 19。</p>
 *
 * <p>现在的触发点：{@code trigger = min(配置值, 19 − (实测往返 + 2))}，下限 5 刻；
 * 首次测量前按 200ms（4 刻）保守估计，之后每轮用「发包 → 看到标志位 7 变 false」
 * 的真实帧数刷新，并且「服务端没停下滑翔」时把估计 +1（往更早触发自我修正）。
 * 实测往返超过 400ms（8 刻）时<b>本功能自动失效</b>：这种延迟下无法保证赶在扣耐久前
 * 换走鞘翅，继续换甲只会把人摔下来 —— 这是「宁可失效不许摔人」的落地点。</p>
 *
 * <p>自证日志：每轮都会打「触发 / 换出后 +0~+3 刻胸甲槽 / isFallFlying 变化 / 换回 +2 刻 /
 * 耐久 DAMAGE 前后值」；掉耐久时有一条 WARN 级「本轮鞘翅耐久真的掉了 N 点」。</p>
 *
 * <h2>8. D-4（2026-10-17）：改成「一次点击」换甲 + 可一眼判定的日志</h2>
 *
 * <p><b>根因（用户实测「有换甲声音但看起来没换、耐久照掉」）</b>：旧实现走
 * {@code SWAP(主背包槽, 快捷栏缓冲格)} + {@code SWAP(胸甲槽, 缓冲格)} 两步，
 * 两个容器点击落在<b>同一个客户端刻</b>里：</p>
 *
 * <ul>
 *   <li>两个 {@code ServerboundContainerClickPacket} 用的是<b>同一个菜单 stateId</b>
 *       （javap 实测 {@code AbstractContainerMenu.clicked} 里没有 {@code incrementStateId}，
 *       {@code MultiPlayerGameMode.handleInventoryMouseClick} 发的是 {@code getStateId()}），
 *       服务端处理第二个包时 stateId 已经落后（{@code ServerGamePacketListenerImpl
 *       .handleContainerClick} 偏移 169~191 的 {@code flag}），会走
 *       {@code broadcastFullState()} 把整份背包重新推回来；</li>
 *   <li>两步中<b>任何一步被服务端拒绝 / 被回滚</b>（缓冲格内容对不上、菜单被别的包改过），
 *       第二步就变成「把空气/杂物换进胸甲槽」，原版 {@code Slot.mayPickup/mayPlace} 拦下后
 *       客户端预测被服务端权威内容覆盖 —— 表现就是「听到了装备音效（客户端预测播的），
 *       但胸甲槽里还是鞘翅」，这一轮服务端从没看到未滑翔，耐久照扣。</li>
 * </ul>
 *
 * <p><b>修法</b>：优先找<b>已经在快捷栏里的备用胸甲</b>，直接
 * {@code SWAP(armorMenuSlot(CHEST)=6, 快捷栏索引)} —— <b>一次点击、一个包</b>完成
 * （{@link ArmorSlotSwap#equipFromHotbar}）。只有备用胸甲在<b>主背包</b>里时才退回两步，
 * 且两步只发生在第 1 轮：备用胸甲会停在快捷栏缓冲格，之后每轮都是一步。</p>
 *
 * <p><b>日志</b>：前缀统一 {@code [X-Tweak][鞘翅耐久]}，每条都带 {@code gameTime}，
 * 见 {@link #say}。触发 / 换出后逐刻胸甲槽 / isFallFlying 每次变化 / 换回后 +2 刻 /
 * 每轮前后鞘翅 {@code DAMAGE} 真值 / 所有早退原因都有明确日志（节流 2 秒一条）。</p>
 *
 * <h2>9. D-5（2026-10-17）：用户实测「+0 刻换上、+1 刻被改回」的真凶与修法</h2>
 *
 * <p><b>真凶不是服务端</b>。javap 逐条翻 {@code ServerGamePacketListenerImpl.handleContainerClick}
 * 后确认：服务端<b>没有</b>任何滑翔相关拦截，也<b>不</b>会因为 {@code stateId} 不符而拒绝点击
 * （stateId 只决定回包走 {@code broadcastFullState()} 还是 {@code broadcastChanges()}）。
 * 真正把胸甲换回去的是<b>我们自己</b>：</p>
 *
 * <pre>
 * Minecraft.tick() TAIL（MinecraftTickMixin）：
 *   ① ElytraDurabilityGuard.onClientTick()  → 发 SWAP，本地预测成功，打「胸甲槽 换出后+0刻：铁胸甲」
 *   ② PiglinGoldArmor.onClientTick()        → restore() 遍历全部盔甲槽，
 *                                             把①刚建的 CHEST 账当成「自己的金装账」→ release(CHEST)
 *                                             → 再发一次 SWAP 把鞘翅换回来，并删掉账
 * 下一 tick：胸甲槽=elytra（+1 刻）；ARMORED 结束时 unequip 发现账没了 → 「换回鞘翅…没有生效」
 * </pre>
 *
 * <p><b>修法 ①（根因）</b>：{@link ArmorSlotSwap} 的账本按功能归属（owner），
 * {@code PiglinGoldArmor} 只收自己的账；本功能也绝不沿用 / 收别人的账。</p>
 *
 * <p><b>修法 ②（保险）</b>：换出不再「一次点击就认定成功」。{@link #tickArmored} 每一刻复查胸甲槽，
 * 被改回就按阶梯再点：<b>第 2 枪 = 同一 SWAP 再点</b>（此时 stateId 已随整份重推同步）、
 * <b>第 3 枪 = PICKUP 三段式</b>、<b>第 4 枪 = SWAP 兜底</b>；4 枪都失败就放弃本轮
 * （此刻鞘翅仍在身上，只是耐久继续掉，绝不会摔人）。换回方向同样允许连点 3 次。</p>
 *
 * <p><b>修法 ③（取证）</b>：每枪都有 {@code [包]} 仪表 —— 点击前的 {@code containerId}/{@code stateId}、
 * 点击后 300ms 内收到的「整份重推 / 单槽更新」逐条 + 一行汇总。三种点击方式谁被服务端接受了，
 * 看 {@code [点击]} + {@code [包]} 两行就能直接对比。</p>
 */
public final class ElytraDurabilityGuard
{
    /** 功能标识（日志 / 故障隔离用）—— 与总开关配置名一致。 */
    public static final String FEATURE_ID = "elytraDurability";

    /** 换甲账本的归属（D-5：ArmorSlotSwap 现在按功能分账）。 */
    private static final String OWNER = ArmorSlotSwap.OWNER_ELYTRA_DURABILITY;

    /**
     * 诊断日志的固定标签（2026-10-17 D-4）。
     *
     * <p>输出形状：{@code [X-Tweak][鞘翅耐久] gameTime=… [步骤] 正文} ——
     * 玩家把 {@code [X-Tweak][鞘翅耐久]} 整段 grep 出来贴回即可，不需要知道其它前缀。</p>
     */
    private static final String LOG_TAG = "鞘翅耐久";

    /**
     * 发换出包后的硬下限（刻）—— <b>2026-10-19 改为不强制</b>。
     *
     * <p>早先这里是 3，理由是「再短就可能换出 + 换回落在同一个服务端 tick 里」。
     * 用户要求把 {@code elytraDurabilityArmorTicks} 的下限放开到 1：
     * <b>「不强制限制 2 tick，最低调成 1，默认 2；如果无效果那不是我们模组的问题，
     * 我们只是提供修改权限」</b>。</p>
     *
     * <p>所以现在这里是 1（只保证「至少过了一个 tick」这个最低语义），
     * 真正的等待时长完全由配置决定。配置调到 1、2 时可能出现的后果（如实说明）：</p>
     * <ul>
     *   <li>服务端在换出生效前已跨过第 20 刻 ⇒ 这一轮<b>耐久真的掉 1 点</b>；
     *       {@link #verifyDurabilityAfterRound} 会打一条「本轮鞘翅耐久真的掉了 N 点」的警告；</li>
     *   <li>「换出 + 换回」可能被服务端合并处理 ⇒ 表现为这一轮没换成功（下轮重试）。</li>
     * </ul>
     */
    private static final int EQUIP_MIN_TICKS = 1;

    /** 看到服务端停滑翔（flag7 = false）之后，还至少要再保持的完整刻数。 */
    private static final int STOP_SETTLE_TICKS = 2;

    /** 早退原因重复打印的最小间隔（客户端刻）：2 秒一条，既不刷屏也不会静默。 */
    private static final long BLOCK_LOG_INTERVAL = 40L;

    /** 等服务端把滑翔标记落下来的上限（刻）。 */
    private static final int REGLIDE_WAIT_MAX = 10;

    /**
     * 「换回鞘翅后重进滑翔」的重试预算（刻，2026-10-19 新增）。
     *
     * <p>{@code Player.tryToStartFallFlying()} 的入口条件是
     * {@code !isFallFlying() && canGlide() && !isInWater()}，而 {@code canGlide()} 第一条就是
     * {@code !onGround()}。换回鞘翅那一刻玩家常常还踩在地上，第一次尝试必然失败；
     * 等重力把人抬离地面（通常 1~3 刻）就能成功。所以给 20 刻（1 秒）的预算逐刻重试，
     * 覆盖「落地缓冲 / 贴地滑翔终止 / 服务端状态回弹」这些延迟。</p>
     */
    private static final int REGLIDE_RETRY_TICKS = 20;

    /** 换甲窗口「点不出去」的兜底上限（刻）：超过就丢账，绝不无限挂着。 */
    private static final int STUCK_GUARD_TICKS = 40;

    /** D-5：本轮换出最多点几枪（1 首发 SWAP / 2 SWAP 再点 / 3 PICKUP 三段式 / 4 SWAP 兜底）。 */
    private static final int MAX_SWAP_CLICKS = 4;

    /** D-5：换回鞘翅最多点几次（第一次没生效，下一 tick 再试）。 */
    private static final int MAX_RESTORE_CLICKS = 3;

    /** D-5：整个 ARMORED 窗口的硬上限（刻），防止「点一枪→被改回→再点」无限跳。 */
    private static final int MAX_ARMORED_TICKS = 100;

    /** 落地后多少刻才做「切回原胸甲」。用户要求：**落地就切回**（默认 1 刻）。 */
    private static final int GROUND_SETTLE_TICKS = 1;

    /** 不滑翔多久之后把账收掉、背包还原（关掉「切回原胸甲」时用）。 */
    private static final int IDLE_RELEASE_TICKS = 100;

    /** 脚下要看多少格（格）。 */
    private static final int CLEARANCE_BLOCKS = 8;

    /** 血量阈值（3 颗心）。 */
    private static final float MIN_HEALTH = 6.0F;

    /** 附近敌对生物的判定半径（格）。 */
    private static final double DANGER_RADIUS = 8.0D;

    // ==================================================================
    // 2026-10-17 D-2：延迟余量（用户反馈「实测仍掉耐久」的修复）
    //
    // 【证据】javap -p -c LivingEntity.updateFallFlying（合并 jar，hash.40545-v2）：
    //     29: getfield fallFlyTicks
    //     33: iconst_1 / 34: iadd / 35: istore_1     // i = fallFlyTicks + 1
    //     37: bipush 10 / 39: irem / 40: ifne 112    // i % 10 != 0 -> return
    //     44: bipush 10 / 46: idiv / 47: istore_2    // n = i / 10
    //     49: iconst_2 / 50: irem / 51: ifne 105     // n % 2 != 0 -> 只放游戏事件，不扣耐久
    //     92..102: getItemBySlot(随机一个槽).hurtAndBreak(1, ...)
    //   ⇒ 只有 i = 20 / 40 / 60…（n 为偶数）才扣 1 点，也就是**服务端的**
    //     fallFlyTicks 到 19 / 39 / 59… 才扣。客户端与服务端各有一份 fallFlyTicks，
    //     都由「共享标志位 7」驱动（isFallFlying()），两份计数并不保证同刻。
    //
    // 【修法】把触发点改成**按实测往返自适应**：
    //   安全上限 = 19 − (实测往返刻数 + 2)。首次测量前按 200ms（4 刻）保守估计；
    //   每一轮都用「发换甲包 → 客户端看到标志位 7 变 false」这段真实帧数刷新估计，
    //   并在「服务端没停下滑翔」时把估计 +1 刻（自我修正，往更早触发走）。
    //   实测往返超过 400ms（8 刻）就本轮功能自动失效 —— 宁可掉耐久也不把人摔下来。
    // ==================================================================

    /** 原版扣耐久的临界值：服务端 {@code fallFlyTicks} 到 19 时，下一次检查的 {@code i = 20} 会扣 1 点。 */
    private static final int DAMAGE_TICK = 19;

    /** 首次测量前的保守往返估计（刻）：200ms 往返 ≈ 4 刻。 */
    private static final int INITIAL_RTT_TICKS = 4;

    /** 往返回路的额外安全余量（刻）。 */
    private static final int RTT_MARGIN_TICKS = 2;

    /** 触发点下限（刻）：再小就等于每 0.25 秒换一次甲，会把滑翔切碎。 */
    private static final int MIN_TRIGGER_TICKS = 5;

    /** 往返超过这么多刻（8 刻 = 400ms）就自动失效，避免频繁换甲把人摔下来。 */
    private static final int MAX_SAFE_RTT_TICKS = 8;

    /** 每客户端 tick 自增一次（量「发包 → 看到标志位 7 = false」的真实帧数）。 */
    private static long tickCounter;

    /** 往返回路实测值（刻，客户端 tick 口径）。每轮刷新。 */
    private static int measuredRttTicks = INITIAL_RTT_TICKS;


    /** 状态机阶段（只为可读性与自证日志，判定本身只看下面那几个字段）。 */
    private enum Phase
    {
        /** 没在换甲。 */
        IDLE,
        /** 已经换成胸甲，等「换甲刻数」与服务端标记。 */
        ARMORED
        // 2026-10-19：GROUNDED 已随「落地后切回原胸甲」子项一起删除。
    }

    private static Phase phase = Phase.IDLE;

    /** ARMORED 阶段已经过了多少刻。 */
    private static int phaseTicks;

    /** 连续没滑翔多少刻。 */
    private static int idleTicks;

    /** 连续站在地上多少刻。 */
    private static int groundTicks;

    /** 换甲失败后的冷却（刻），避免每 tick 反复点击。 */
    private static int retryCooldown;

    // ---- D-5：换出确认 / 重枪（被权威状态改回时按阶梯再点） ----

    /** 本轮换出方向已经点了几枪（1 = 首发）。 */
    private static int swapClicks;

    /** 本轮换回方向已经点了几次（第一次没生效再试）。 */
    private static int restoreClicks;

    /** 最近一次换出点击「成功」时的 {@link #phaseTicks}（停留计时从这里重算）。 */
    private static int lastSwapPhase;

    // ---- 每轮的自证数据（全部只用于日志与自适应，不参与安全判定） ----

    /** 本轮换甲时客户端 {@code getFallFlyingTicks()} 的值（触发刻数）。 */
    private static int roundTriggerTicks;

    /** 本轮发换甲包时的 {@link #tickCounter}（量往返用）。 */
    private static long roundStartAt;

    /** 本轮是否已经看到「服务端把标志位 7 落成 false」。 */
    private static boolean roundSawServerStop;

    /** 第一次看到 false 时的 {@link #phaseTicks}（-1 = 还没看到）。 */
    private static int roundStopPhase = -1;

    /** 第几轮换甲（从 1 开始，只用于日志）。 */
    private static int roundIndex;

    /** 本轮换出<b>之前</b>鞘翅的 DAMAGE 真值（-1 = 没读到 / 不是滑翔翼）。 */
    private static int roundStartDamage = -1;

    /** 本轮换出之前鞘翅的物品类型（换回后类型变了就不做差值比较）。 */
    private static Item roundStartItem;

    /** 本轮走的路径：{@code 一步} / {@code 两步} / {@code -}。 */
    private static String roundPath = "-";

    /** 本轮选中的备用胸甲物品（日志用）。 */
    private static Item roundSpare;

    /** 换回后 +2 刻的探针（{@link #tickCounter} 口径；0 = 没有待打）。 */
    private static long restoreProbeAt;

    /**
     * 「换回鞘翅后重进滑翔」还剩几次重试（0 = 没有待办）。
     *
     * <p>2026-10-19 新增。起因：{@code tryToStartFallFlying()} 要求 {@code canGlide()} 成立，
     * 而后者要求 {@code !onGround()}；换回那一刻玩家常常还踩在地上，于是第一次尝试必然失败。
     * 旧实现「一刻定生死」，表现就是用户报的「有概率不滑翔（鞘翅确实换上去了）」。
     * 现在给一个 {@value #REGLIDE_RETRY_TICKS} 刻的重试预算，见 {@link #retryReGlide}。</p>
     */
    private static int reglideRetriesLeft;

    /** 最近一次重进滑翔是否成功（只用于日志去重）。 */
    private static boolean reglideSent;

    /** 探针里报告「当时 reGlide 是否成功」。 */
    private static boolean restoreProbeReglided;

    /** 上一次采样到的 {@code isFallFlying()}（每次变化打一条日志）。 */
    private static boolean lastFallFlying;

    /** 是否已经采过样（避免第一 tick 把「false」当成一次变化）。 */
    private static boolean hasFallFlyingSample;

    /** 早退原因节流：上一次的原因与 gameTime。 */
    private static String lastBlockKey;
    private static long lastBlockGameTime;

    /** 上一次打印「触发点被往返压小」时的实际值（避免每轮重复）。 */
    private static int lastClampLogged = -1;

    /** 上一次看到的世界 / 维度（换世界就清账）。 */
    private static ClientLevel lastLevel;
    private static ResourceKey<Level> lastDimension;

    /**
     * 上一次观测到的「无限鞘翅耐久」开关状态（{@code null} = 还没观测过）。
     *
     * <p>用来识别「这一刻刚被打开」。与 {@link #lastSeenBounce} 配合，
     * 实现「后启用者生效」的互斥规则，见 {@link #enforceBounceExclusivity()}。</p>
     */
    private static Boolean lastSeenDurability;

    /** 上一次观测到的「鞘翅弹跳」开关状态（{@code null} = 还没观测过）。 */
    private static Boolean lastSeenBounce;

    private ElytraDurabilityGuard()
    {
    }

    // ==================================================================
    // 每 tick 驱动（由 MinecraftTickMixin 在 Minecraft.tick() 的 TAIL 调用）
    // ==================================================================

    /** 客户端 tick 入口（异常按功能隔离，不让一个功能炸掉整体）。 */
    public static void onClientTick()
    {
        enforceBounceExclusivity();

        FeatureGuard.run(FEATURE_ID, "每 tick 检查", ElytraDurabilityGuard::tick);
    }

    /**
     * <b>互斥：无限鞘翅耐久 与 鞘翅弹跳 不允许同时开启</b>，
     * 规则是<b>「后启用的那个生效，另一个自动关掉」</b>（2026-10-19 用户口径）。
     *
     * <p><b>为什么这两个真的会打架</b>（与「自动切换鞘翅」不同 —— 那个和本功能没有冲突，
     * 它只在「空中按空格」与「落地」两个瞬间动作，中间不占胸甲槽）：</p>
     *
     * <ul>
     *   <li>鞘翅弹跳会在<b>触地那一瞬</b>把玩家重新弹起来并要求「续上滑翔」；</li>
     *   <li>无限鞘翅耐久在滑翔中<b>周期性把胸甲换出</b>（换成备用胸甲）再换回鞘翅。</li>
     * </ul>
     *
     * <p>两者叠加时，弹跳的「续滑翔」可能正好撞上本功能的「胸甲已换出」窗口，
     * 于是来回切装备、谁都不稳定，所以必须互斥。</p>
     *
     * <h2>为什么是「后启用者生效」而不是「本功能优先」</h2>
     *
     * <p>旧实现是「本功能（无限鞘翅耐久）一旦开着，就无条件把弹跳关掉」，后果是：
     * 用户开着耐久时<b>根本打不开弹跳</b> —— 刚打开就被下一 tick 关回去，
     * 表现为「弹跳这个开关坏了 / 打不开」。这不符合直觉：玩家在界面上点了一个开关，
     * 期望它生效，而不是被另一个已经开着的功能顶回去。</p>
     *
     * <p>现在的规则：<b>谁后打开，谁生效</b>。</p>
     * <ul>
     *   <li>先开耐久、后开弹跳 ⇒ 关掉<b>耐久</b>，弹跳保留（玩家的最新意图是弹跳）；</li>
     *   <li>先开弹跳、后开耐久 ⇒ 关掉<b>弹跳</b>，耐久保留（玩家的最新意图是耐久）；</li>
     *   <li>两者都开着的瞬间（例如配置里手改 / 同时加载）⇒ 按「耐久优先」收场，
     *       保证不会真的同时运行。</li>
     * </ul>
     *
     * <h2>怎么知道「谁后打开」</h2>
     *
     * <p>靠 {@link #lastSeenBounce} / {@link #lastSeenDurability} 两个「上一次观测到的值」。
     * 每 tick 记下两个开关的状态；两 tick 之间<b>由 false 变 true</b> 的那一个就是「后打开」的。
     * 这种边沿检测不依赖任何事件回调，也不会因为 tick 顺序而误判
     * （本方法在 {@link #onClientTick()} 的第一行执行，早于所有换甲逻辑）。</p>
     *
     * <p>注意：本方法只在<b>首次观测</b>（{@code lastSeen*} 还是初始值）时按「耐久优先」兜底，
     * 之后一律以边沿为准 —— 否则每次重进世界都会被误判成「刚打开」而互相乱关。</p>
     */
    private static void enforceBounceExclusivity()
    {
        boolean durability = XTweakConfigs.Features.ELYTRA_DURABILITY.getBooleanValue();
        boolean bounce = XTweakConfigs.Features.ELYTRA_BOUNCE.getBooleanValue();

        // 首次观测：不猜「谁后开」，按耐久优先兜底（避免两个都开着时来回乱关）
        if (lastSeenDurability == null || lastSeenBounce == null)
        {
            lastSeenDurability = durability;
            lastSeenBounce = bounce;

            if (durability && bounce)
            {
                XTweakConfigs.Features.ELYTRA_BOUNCE.setBooleanValue(false);
                lastSeenBounce = false;

                XtweakLog.once("elytraDurability.bounceExclusive.loaded", FEATURE_ID, "互斥",
                        "检测到「无限鞘翅耐久」与「鞘翅弹跳」同时开启 —— 两者会在触地瞬间与换甲窗口上"
                                + "互相干扰，已按「耐久优先」关掉「鞘翅弹跳」。"
                                + "想用弹跳：先关掉本功能，再打开弹跳即可");
            }

            return;
        }

        // 两个都没开 / 只有一个开：没有冲突，只更新观测值
        if (durability == false || bounce == false)
        {
            lastSeenDurability = durability;
            lastSeenBounce = bounce;

            return;
        }

        // 两个都开着 ⇒ 找出「这一刻刚被打开」的那一个（后启用者）
        boolean durabilityJustOn = durability && lastSeenDurability == false;
        boolean bounceJustOn = bounce && lastSeenBounce == false;

        if (bounceJustOn && durabilityJustOn == false)
        {
            // 玩家刚打开弹跳 ⇒ 关掉耐久，让弹跳生效
            XTweakConfigs.Features.ELYTRA_DURABILITY.setBooleanValue(false);
            lastSeenDurability = false;
            lastSeenBounce = true;

            XtweakLog.once("elytraDurability.bounceWins", FEATURE_ID, "互斥",
                    "你刚打开了「鞘翅弹跳」⇒ 已自动关闭「无限鞘翅耐久」"
                            + "（两者互斥，以最后启用的那个为准）。想用耐久：关掉弹跳再打开本功能");
        }
        else
        {
            // 玩家刚打开耐久（或两个都是刚打开）⇒ 关掉弹跳，让耐久生效
            XTweakConfigs.Features.ELYTRA_BOUNCE.setBooleanValue(false);
            lastSeenBounce = false;

            XtweakLog.once("elytraDurability.bounceExclusive", FEATURE_ID, "互斥",
                    "你刚打开了「无限鞘翅耐久」⇒ 已自动关闭「鞘翅弹跳」"
                            + "（两者互斥，以最后启用的那个为准）。想用弹跳：关掉本功能再打开弹跳");
        }
    }

    private static void tick()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null)
        {
            return;
        }

        ++tickCounter;

        LocalPlayer player = minecraft.player;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        ClientLevel level = minecraft.level;

        if (XTweakConfigs.Features.ELYTRA_DURABILITY.getBooleanValue() == false)
        {
            settleAndReset(player, gameMode, "功能已关闭");

            return;
        }

        if (player == null || gameMode == null || level == null)
        {
            forgetAll();

            return;
        }

        if (level != lastLevel
                || (lastDimension != null && lastDimension.equals(level.dimension()) == false))
        {
            forgetAll();
            lastLevel = level;
            lastDimension = level.dimension();
        }

        if (player.isRemoved() || player.isDeadOrDying() || player.isSpectator())
        {
            forgetAll();

            return;
        }

        long gameTime = level.getGameTime();

        // ---- 2026-10-19：「换回鞘翅后重进滑翔」的重试（在一切换甲逻辑之前）----
        //
        // 为什么放在最前面：换回那一刻如果没能起飞，人正在往下掉，每一刻都宝贵；
        // 而这条重试本身不发容器点击、不碰装备，只调 tryToStartFallFlying + 发一个原版包，
        // 所以即使同时有别的状态机在跑也不会互相干扰。
        // 它是幂等的：没有待办时 reglideRetriesLeft == 0，直接返回。
        if (reglideRetriesLeft > 0)
        {
            retryReGlide(player, gameTime);
        }

        // ---- 2026-10-18 ③：不变量检查（任意时刻都先跑一遍）----
        //
        // 「胸甲槽为空 + 缓冲格有东西」= 换甲中间态（SWAP 连点两次、服务端回滚、玩家手动动背包
        // 都会造出来）。用户实测到的「盔甲/鞘翅都脱了下来」就是这个状态。
        // 只要还留着账，这里就立刻把它救回来 —— 每 tick 一次，代价是几次字段读。
        // 它是<b>幂等</b>的：胸甲槽非空时什么都不做，所以放在任何阶段入口都安全。
        if (ArmorSlotSwap.enforceInvariant(player, gameMode, EquipmentSlot.CHEST, OWNER))
        {
            say(gameTime, "不变量", "检测到「胸甲槽为空 + 缓冲格有东西」，已立即恢复：胸甲槽={}",
                    itemId(player.getItemBySlot(EquipmentSlot.CHEST)));
        }

        // 2026-10-18 ③：上面那条只在「账本还在」时有效。若账本已经被收掉（例如鞘翅被推进了背包），
        // 换甲窗口里仍然可能留下「胸甲槽是空的」——这里做最后一道兜底：<b>绝不裸奔</b>。
        recoverIfBare(player, gameMode);

        // ---- 自证 ③：isFallFlying() 每次变化都打一条（false 那条带「距发换出包几刻」） ----
        boolean flying = player.isFallFlying();

        if (hasFallFlyingSample == false || flying != lastFallFlying)
        {
            if (hasFallFlyingSample)
            {
                long since = roundStartAt > 0 ? tickCounter - roundStartAt : -1L;
                say(gameTime, "滑翔", "isFallFlying {} -> {}{}", lastFallFlying, flying,
                        since >= 0 ? "（距发换出包 " + since + " 刻）" : "");
            }

            lastFallFlying = flying;
            hasFallFlyingSample = true;
        }

        // ---- 自证 ④：换回后 +2 刻的探针（胸甲槽 / 耐久真值 / 重进滑翔结果） ----
        if (restoreProbeAt > 0 && tickCounter >= restoreProbeAt)
        {
            runRestoreProbe(player, gameTime);
        }

        // 换甲窗口优先：这一阶段「玩家此刻在不在滑翔」已经不能用来分流
        // （换掉鞘翅之后服务端与客户端都会变成未滑翔），必须看状态机。
        // 注意它排在「有界面打开就返回」之前：窗口计时必须照走，否则界面一直开着就永远卡在
        // ARMORED（见 tickArmored 里的 STUCK_GUARD）。
        if (phase == Phase.ARMORED)
        {
 tickArmored(player, gameMode);

            return;
        }

        // 2026-10-19（需求 A+B）：不再「有界面就一律不动」。
        // 真正的判定统一交给 {@link ArmorSlotSwap#canClick}：
        //   · 背包界面 / 聊天 / ESC 菜单 / 设置等 ⇒ 允许（服务端那边仍是背包容器）；
        //   · 箱子 / 熔炉 / 工作台等容器界面 ⇒ 禁止（containerId 不是 0）；
        //   · 界面开着但光标里有东西（玩家正在拖拽）⇒ 让开这一刻。
        // 这里只保留一条「滑翔中且不能点击」的日志，方便排查。
        if (ArmorSlotSwap.canClick(player) == false)
        {
            if (flying)
            {
                blocked(gameTime, "screen", "阻塞",
                        "现在不能发容器点击（{}），滑翔中不会换甲",
                        clickBlockReason(player));
            }

            return;
        }

        if (retryCooldown > 0)
        {
            --retryCooldown;
        }

        if (player.isFallFlying() == false)
        {
            ++idleTicks;
            groundTicks = player.onGround() ? groundTicks + 1 : 0;
            handleNotGliding(player, gameMode);

            return;
        }

        idleTicks = 0;
        groundTicks = 0;

        // 2026-10-19：原「落地后切回原胸甲」子项已删除，
        // Phase.GROUNDED 与 leaveGrounded() 一并移除（见 PersonalConfig 里那段说明）。
        handleGliding(player, gameMode);
    }

    // ==================================================================
    // 滑翔中：计数器到点就换甲 → 等标记 → 换回 → 重进滑翔
    // ==================================================================

    private static void handleGliding(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (phase != Phase.IDLE)
        {
            phase = Phase.IDLE;
        }

        long gameTime = gameTime(player);
        int configured = PersonalConfig.ElytraDurability.GLIDE_TICKS.getIntegerValue();
        int glideTicks = player.getFallFlyingTicks();
        int trigger = effectiveGlideTicks(configured);

        // 每刻都复查一次账：玩家手动动过胸甲 / 缓冲格就收掉，别按错的槽去点
        releaseWhenLedgerBroken(player, gameMode);

        // D-2：延迟余量。往返太慢时宁可不生效（掉耐久）也不频繁换甲（摔人）。
        if (measuredRttTicks > MAX_SAFE_RTT_TICKS)
        {
            blocked(gameTime, "rtt", "阻塞",
                    "实测往返 {} 刻 > {} 刻，换甲已自动失效：这种延迟下无法保证在第 20 刻扣耐久之前"
                            + "把鞘翅换走，继续换甲只会把滑翔切成碎片、把人往地上摔",
                    measuredRttTicks, MAX_SAFE_RTT_TICKS);

            return;
        }

        if (trigger < configured && trigger != lastClampLogged)
        {
            lastClampLogged = trigger;
            say(gameTime, "触发点", "「每轮滑翔刻数」配置 {}，但按实测往返 {} 刻最多只能用到 {} 刻"
                            + "（安全上限 {}，原版在第 20 刻扣 1 点耐久），已自动压到 {}",
                    configured, measuredRttTicks, trigger, safeCeiling(), trigger);
        }

        if (glideTicks < trigger || retryCooldown > 0)
        {
            return;
        }

        // ---- 安全阀：逐条给出「为什么这一刻不换」 ----
        String unsafe = unsafeReason(player);

        if (unsafe != null)
        {
            blocked(gameTime, "unsafe:" + unsafe, "阻塞",
                    "安全阀拦下换甲：{}（血量 {} / 挨打 {} / 8 格内敌对 {} / 脚下 8 格全空 {}）",
                    unsafe, player.getHealth(), player.hurtTime,
                    hasMonsterNearby(player), hasClearance(player.level(), player));

            return;
        }

        if (ArmorSlotSwap.canClick(player) == false)
        {
            blocked(gameTime, "cannotClick", "阻塞", "现在不能发容器点击：{}", clickBlockReason(player));

            return;
        }

        // ---- 选路（2026-10-17 D-4）：能在快捷栏里一次点完，就绝不发两个包 ----
        // D-5：只认本功能自己的账（别的功能的账绝不沿用、也绝不收）。
        boolean reuseLedger = ArmorSlotSwap.isActive(EquipmentSlot.CHEST, OWNER);
        int hotbar = -1;
        Item spare = null;

        if (reuseLedger)
        {
            hotbar = ArmorSlotSwap.bufferSlotOf(EquipmentSlot.CHEST);
            spare = ArmorSlotSwap.targetOf(EquipmentSlot.CHEST);

            boolean usable = hotbar >= 0 && hotbar <= 8 && spare != null
                    && player.getInventory().getItem(hotbar).is(spare);

            if (usable == false)
            {
                say(gameTime, "收账", "上一轮的缓冲格已不可用（第 {} 格 / {}），收掉账本重新找备用胸甲",
                        hotbar + 1, itemId(spare));
                ArmorSlotSwap.forget(EquipmentSlot.CHEST, OWNER);
                reuseLedger = false;
                hotbar = -1;
                spare = null;
            }
        }

        // ---- 别的功能占着胸甲槽 ⇒ 按 owner 优先级仲裁（2026-10-19 修正）----
        //
        // 旧规则是「只要槽上有别人的账，本功能一律让位」—— 这条把本功能彻底锁死了：
        // 「自动切换鞘翅」换上鞘翅后会<b>整段滑翔持有账本</b>（等落地才还原），
        // 于是本功能在整个滑翔过程里一次都换不了，用户实测的「无限鞘翅耐久失效」就是它。
        //
        // 新规则：只有<b>真的不能再抢</b>时才让位。
        // 判据交给 {@link ArmorSlotSwap#canPreempt}（它内部已经实现「滑翔同族之间按优先级让位、
        // 异族持有还原债/飞行关键账时不许抢」）：
        //   · 持有者是「自动切换鞘翅」（滑翔同族）⇒ 允许抢占（优先级 50 < 100，
        //     但同族内部按「谁能推进流程」放行；抢占会先安全地收掉对方的账，
        //     不会把玩家挂在半空中）；
        //   · 持有者是猪灵换金装之类（异族）⇒ 仍然不抢。
        //
        // 关键点：自动切换鞘翅的目的是「让你能滑翔」，本功能换甲后<b>仍会把鞘翅换回身上</b>，
        // 两者目标一致 —— 让位反而两边都做不成。
        if (reuseLedger == false && ArmorSlotSwap.isActive(EquipmentSlot.CHEST))
        {
            String holder = ArmorSlotSwap.ownerOf(EquipmentSlot.CHEST);

            if (ArmorSlotSwap.canPreempt(EquipmentSlot.CHEST, OWNER) == false)
            {
                blocked(gameTime, "foreignLedger", "让位",
                        "胸甲槽的换甲账属于 {}（优先级 {}，{}）；本功能优先级 {}：这一刻不抢，"
                                + "等它收尾后自动恢复换甲",
                        holder, ArmorSlotSwap.priorityOfSlot(EquipmentSlot.CHEST),
                        ArmorSlotSwap.holdsRestoreDebt(EquipmentSlot.CHEST)
                                ? "欠一次还原" : (ArmorSlotSwap.isFlightCritical(EquipmentSlot.CHEST)
                                        ? "飞行关键装备" : "无还原债"),
                        ArmorSlotSwap.priorityOf(OWNER));

                return;
            }

            // ---- 同族（自动切换鞘翅）持账：<b>直接接管账本，不要走「先还原再换」----
            //
            // 为什么不能走 preempt()：那会先调 release() 把玩家的原胸甲换回身上 ——
            // 人当场停止滑翔，本功能这一轮也就无从做起（无限耐久的前提就是一直在飞）。
            //
            // 正确做法：把对方的账「过户」给本功能。对方那笔账里已经存着
            // 「玩家原本的胸甲快照」与「目标装备（鞘翅）」，正是我们要的东西；
            // 过户之后由本功能按自己的节奏换甲（换回鞘翅 → 计数 → 再换出），
            // 滑翔一刻都不会中断。
            if (ArmorSlotSwap.adoptLedger(EquipmentSlot.CHEST, OWNER, holder))
            {
                XtweakLog.debug("鞘翅耐久", "接管",
                        "已从 {} 手里接管胸甲账本（未中断滑翔），本功能开始自己的换甲", holder);

                // ⚠️ 接管后<b>不能</b>直接把 reuseLedger 置 true：
                // 对方那笔账的 bufferHotbar/target 是「换鞘翅」用的（缓冲格里是鞘翅），
                // 而本功能要的是「换备用胸甲」——两者用途不同。
                // 所以这里把接过来的账当成「已记好的原胸甲快照」保留，
                // 备用胸甲仍然按常规流程重新找（下面的 reuseLedger == false 分支）。
                // 换句话说：账本留着（它记着玩家的原胸甲），但这一轮照着新找的备用胸甲走。
                reuseLedger = false;
                hotbar = -1;
                spare = null;
            }
            else
            {
                blocked(gameTime, "adoptFailed", "让位",
                        "胸甲槽的换甲账属于 {}，本功能尝试接管但它不在可接管状态，下一刻再试", holder);

                return;
            }
        }

        if (reuseLedger == false)
        {
            hotbar = findSpareChestplateSlot(player, true);

            if (hotbar >= 0)
            {
                spare = player.getInventory().getItem(hotbar).getItem();
            }
            else
            {
                int mainSlot = findSpareChestplateSlot(player, false);

                if (mainSlot < 0)
                {
                    blocked(gameTime, "noSpare", "阻塞",
                            "背包里没有能当替身的备用胸甲（能穿在胸甲槽、且不是滑翔翼的装备）——"
                                    + "本功能不会为了省耐久去动你的鞘翅");
                    retryCooldown = 40;

                    return;
                }

                spare = player.getInventory().getItem(mainSlot).getItem();
            }
        }

        // 换出前先读一次鞘翅耐久真值（换出后胸甲槽里就不是鞘翅了）
        roundStartDamage = readDamage(player.getItemBySlot(EquipmentSlot.CHEST));
        roundStartItem = player.getItemBySlot(EquipmentSlot.CHEST).getItem();

        String path;
        boolean equipped;

        if (reuseLedger)
        {
            path = "一步（沿用上一轮缓冲格）";
            equipped = ArmorSlotSwap.equip(player, gameMode, EquipmentSlot.CHEST);
        }
        else if (hotbar >= 0)
        {
            path = "一步（备用胸甲已在快捷栏）";
            equipped = ArmorSlotSwap.equipFromHotbar(player, gameMode, EquipmentSlot.CHEST, hotbar, OWNER);
        }
        else
        {
            path = "两步（备用胸甲在主背包）";

            if (ArmorSlotSwap.prepare(player, gameMode, EquipmentSlot.CHEST, spare, OWNER) == false)
            {
                say(gameTime, "失败", "两步换甲第 1 步失败：没能把 {} 挪进快捷栏缓冲格（未换出，鞘翅仍在身上）",
                        itemId(spare));
                retryCooldown = 20;

                return;
            }

            hotbar = ArmorSlotSwap.bufferSlotOf(EquipmentSlot.CHEST);
            equipped = ArmorSlotSwap.equip(player, gameMode, EquipmentSlot.CHEST);
        }

        if (equipped == false)
        {
            say(gameTime, "失败", "换甲点击没有生效：点击后胸甲槽是 {}，期望 {}；已放弃这一轮（鞘翅仍在身上）",
                    itemId(player.getItemBySlot(EquipmentSlot.CHEST)), itemId(spare));
            ArmorSlotSwap.release(player, gameMode, EquipmentSlot.CHEST, OWNER);
            retryCooldown = 20;

            return;
        }

        phase = Phase.ARMORED;
        phaseTicks = 0;
        swapClicks = 1;
        restoreClicks = 0;
        lastSwapPhase = 0;
        ++roundIndex;
        roundPath = path;
        roundSpare = spare;
        roundTriggerTicks = glideTicks;
        roundStartAt = tickCounter;
        roundSawServerStop = false;
        roundStopPhase = -1;
        lastBlockKey = null;

        // ---- 自证 ①：触发（配置值 / 自适应后实际值 / RTT / 路径 / 备用胸甲 item id） ----
        say(gameTime, "触发", "第 {} 轮：客户端滑翔刻数 {}，配置 {}，自适应后 {}（安全上限 {}，RTT 估计 {} 刻），"
                        + "路径 {}，备用胸甲 {}，换出前鞘翅 DAMAGE={}",
                roundIndex, glideTicks, configured, trigger, safeCeiling(), measuredRttTicks,
                path, itemId(spare), damageText(roundStartDamage));

        // ---- 自证 ②：+0 刻胸甲槽（+1/+2/+3 刻在 tickArmored 里打） ----
        logChestProbe(player, gameTime, "换出后+0刻");
    }

    /**
     * D-2：当前允许的换甲触发刻数 = {@code min(配置值, 安全上限)}，且不小于
     * {@link #MIN_TRIGGER_TICKS}。
     *
     * <p>安全上限 = {@link #DAMAGE_TICK}（19）− (实测往返 + {@link #RTT_MARGIN_TICKS})。
     * 含义：从「客户端发换甲包」到「服务端把标志位 7 落下来」要吃掉整整一个往返，
     * 而扣耐久只看服务端该 {@code fallFlyTicks}；只有在往返之外再留 2 刻，
     * 才能保证服务端在 {@code fallFlyTicks == 19} 之前看见「没在滑翔」。</p>
     */
    private static int effectiveGlideTicks(int configured)
    {
        return Math.max(MIN_TRIGGER_TICKS, Math.min(configured, safeCeiling()));
    }

    /** D-2：往返余量允许的最大触发刻数（未与配置值取 min）。 */
    private static int safeCeiling()
    {
        int rtt = Math.min(measuredRttTicks, MAX_SAFE_RTT_TICKS);

        return Math.max(MIN_TRIGGER_TICKS, DAMAGE_TICK - (rtt + RTT_MARGIN_TICKS));
    }

    /**
     * 胸甲已经穿上：等够「刻意停留刻数」+ 3 刻硬下限 + 「看到服务端停滑翔后再保持 2 刻」，
     * 再换回鞘翅并重进滑翔（2026-10-17 D-4）。
     */
    private static void tickArmored(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        ++phaseTicks;

        long gameTime = gameTime(player);
        int configured = PersonalConfig.ElytraDurability.ARMOR_TICKS.getIntegerValue();
        Item target = ArmorSlotSwap.targetOf(EquipmentSlot.CHEST);

        // 自证 ②：换出后 +1/+2/+3 刻的胸甲槽（+0 那一刻在 handleGliding 末尾已经打过）
        if (phaseTicks >= 1 && phaseTicks <= 3)
        {
            logChestProbe(player, gameTime, "换出后+" + phaseTicks + "刻");
        }

        // D-5：+3 刻结算上一枪的包层仪表（整份重推 / 单槽更新各几次、最后看到的胸甲槽是什么）
        if (phaseTicks == 3)
        {
            ArmorSlotSwap.flushClickProbe();
        }

        // D-5：硬上限，绝不允许「点一枪 → 被改回 → 再点」无限跳
        if (phaseTicks > MAX_ARMORED_TICKS)
        {
            say(gameTime, "失败", "换甲窗口超过 {} 刻仍未完成（胸甲槽={}），已放弃这一轮并尝试还原背包",
                    MAX_ARMORED_TICKS, itemId(player.getItemBySlot(EquipmentSlot.CHEST)));
            ArmorSlotSwap.release(player, gameMode, EquipmentSlot.CHEST, OWNER);
            phase = Phase.IDLE;
            roundStartAt = 0;
            roundStopPhase = -1;
            retryCooldown = 20;

            return;
        }

        // ==============================================================
        // D-5 第一段：换出确认。
        // 每一刻都复查胸甲槽 —— 若被权威状态改回，就按阶梯再点一枪：
        //   第 2 枪 = 同一 SWAP 再点（此时 stateId 已被整份重推同步回服务端口径）
        //   第 3 枪 = PICKUP 三段式
        //   第 4 枪 = SWAP 兜底
        // 全部失败就放弃这一轮：此时鞘翅仍在身上，只是耐久继续掉，绝不会把人摔下来。
        // ==============================================================
        if (target == null || ArmorSlotSwap.isActive(EquipmentSlot.CHEST, OWNER) == false)
        {
            String owner = ArmorSlotSwap.ownerOf(EquipmentSlot.CHEST);

            say(gameTime, "失败", "换甲账本在窗口内不见了（胸甲槽={}，现在这一槽的账属于 {}）—— "
                            + "本轮放弃，下一轮重新记账；如果这行反复出现，说明有别的功能在抢胸甲槽",
                    itemId(player.getItemBySlot(EquipmentSlot.CHEST)), owner == null ? "无" : owner);
            phase = Phase.IDLE;
            roundStartAt = 0;
            roundStopPhase = -1;
            retryCooldown = 20;

            return;
        }

        // D-5：光标里有东西 = 上一枪 PICKUP 中途被服务端拒了。先把光标清回胸甲槽，再谈别的。
        if (player.containerMenu != null && player.containerMenu.getCarried().isEmpty() == false)
        {
            String carried = itemId(player.containerMenu.getCarried());
            boolean cleared = ArmorSlotSwap.clearCursor(player, gameMode, EquipmentSlot.CHEST, OWNER);

            say(gameTime, "点击", "光标里还拿着 {}（上一枪 PICKUP 没落干净），{}",
                    carried, cleared ? "已放回胸甲槽" : "尝试复位失败，本轮放弃");

            if (cleared == false)
            {
                ArmorSlotSwap.forget(EquipmentSlot.CHEST, OWNER);
                phase = Phase.IDLE;
                roundStartAt = 0;
                roundStopPhase = -1;
                retryCooldown = 20;
            }

            return;
        }

        if (player.getItemBySlot(EquipmentSlot.CHEST).is(target) == false)
        {
            if (swapClicks >= MAX_SWAP_CLICKS)
            {
                say(gameTime, "失败", "胸甲槽连续 {} 枪都被改回（现在是 {}，期望 {}）：服务端不接受这几次换出，"
                                + "本轮放弃（鞘翅仍在身上，不会把人摔下来）",
                        swapClicks, itemId(player.getItemBySlot(EquipmentSlot.CHEST)), itemId(target));
                ArmorSlotSwap.release(player, gameMode, EquipmentSlot.CHEST, OWNER);
                phase = Phase.IDLE;
                roundStartAt = 0;
                roundStopPhase = -1;
                retryCooldown = 20;

                return;
            }

            // 上一枪的包层统计先结算，再发下一枪（新枪会重开窗口）
            ArmorSlotSwap.flushClickProbe();
            ++swapClicks;

            String plan = switch (swapClicks)
            {
                case 2 -> "SWAP 再点一枪";
                case 3 -> "PICKUP 三段式";
                default -> "SWAP 兜底";
            };

            boolean ok = swapClicks == 3
                    ? ArmorSlotSwap.pickupSwap(player, gameMode, EquipmentSlot.CHEST, OWNER)
                    : ArmorSlotSwap.reclick(player, gameMode, EquipmentSlot.CHEST, OWNER);

            lastSwapPhase = phaseTicks;

            say(gameTime, "点击", "第 {} 枪（{}）：{}；胸甲槽={}，光标={}",
                    swapClicks, plan, ok ? "本地预测成功" : "本地预测没变",
                    itemId(player.getItemBySlot(EquipmentSlot.CHEST)),
                    itemId(player.containerMenu == null ? null : player.containerMenu.getCarried()));

            return;
        }

        boolean serverStoppedGliding = player.isFallFlying() == false;

        // D-2：第一次看到「服务端把标志位 7 落成 false」的那一刻，就是本轮的实测往返。
        // 这一段正是旧实现里被算作「余量」的黑洞：从发换甲包到收到这个信号，
        // 服务端早就在自己那份 fallFlyTicks 上又走了这么多刻。
        if (serverStoppedGliding && roundSawServerStop == false)
        {
            roundSawServerStop = true;
            roundStopPhase = phaseTicks;

            int observed = (int) Math.max(0L, tickCounter - roundStartAt);
            measuredRttTicks = Math.min(40, observed);

            say(gameTime, "观察", "第 {} 轮：看到 isFallFlying=false（发换出包后 {} 刻，phaseTicks={}，"
                            + "本轮 RTT 估计={} 刻）", roundIndex, observed, phaseTicks, measuredRttTicks);
        }

        // 服务端还没停滑翔：最多再等 REGLIDE_WAIT_MAX 刻（兜底，绝不无限挂着）
        if (serverStoppedGliding == false && phaseTicks < lastSwapPhase + configured + REGLIDE_WAIT_MAX)
        {
            if (phaseTicks == lastSwapPhase + configured)
            {
                say(gameTime, "等待", "第 {} 轮：胸甲已停留 {} 刻，仍在等服务端把 isFallFlying 落成 false"
                                + "（最多再等 {} 刻）", roundIndex, phaseTicks - lastSwapPhase, REGLIDE_WAIT_MAX);
            }

            return;
        }

        // ---- 换回条件（D-4 / D-5）：刻意停留 + 3 刻硬下限 + 看到 false 后再保持 2 个完整刻 ----
        // D-5：停留与硬下限都从「最近一枪」算起（重枪之后要重新给服务端留出观察窗口）。
        if (phaseTicks < lastSwapPhase + configured || phaseTicks < lastSwapPhase + EQUIP_MIN_TICKS)
        {
            return;
        }

        if (roundSawServerStop && phaseTicks < roundStopPhase + STOP_SETTLE_TICKS)
        {
            return;
        }

        if (ArmorSlotSwap.canClick(player) == false)
        {
            blocked(gameTime, "windowClick", "阻塞",
                    "换甲窗口内不能点击：{}（已停留 {} 刻）", clickBlockReason(player), phaseTicks);

            // 界面一直开着 ⇒ 点不了。窗口再拖下去就是把人挂在天上往下掉，
            // 到点就丢掉账（背包里物品不少，只是位置可能重排），绝不停在这里。
            if (phaseTicks > configured + REGLIDE_WAIT_MAX + STUCK_GUARD_TICKS)
            {
                say(gameTime, "失败", "换甲窗口超时（{} 刻）一直发不出容器点击，已放弃这一轮；"
                                + "鞘翅在快捷栏第 {} 格，请手动换回",
                        phaseTicks, ArmorSlotSwap.bufferSlotOf(EquipmentSlot.CHEST) + 1);
                ArmorSlotSwap.forget(EquipmentSlot.CHEST, OWNER);
                phase = Phase.IDLE;
                roundStartAt = 0;
                roundStopPhase = -1;
                retryCooldown = 20;
            }

            return;
        }

        int windowTicks = phaseTicks;

        // D-5：换回同样允许多点几枪 —— 此时人正在往下掉，第一次没生效就下一 tick 再试，
        // 绝不能「一次没生效就丢账，然后看着人摔下去」。
        //
        // 2026-10-18 ③：改走 {@link ArmorSlotSwap#restoreChest} ——
        //   · 每一步点击后都读一次实际槽位（胸甲槽 / 缓冲格），成功才推进；
        //   · 失败先把「胸甲槽为空 + 缓冲格有东西」的中间态回滚掉（绝不裸奔）；
        //   · 内部最多重试 5 次、间隔 1 刻，用尽后会把鞘翅放回身上（优先保证还能飞）并清账。
        //
        // ⚠️ <b>外层不要自己再数「失败了几枪」</b>（2026-10-18 实证修正）：
        // {@code restoreChest} 内部有 {@code restoreCooldown}（每次失败后冷却 1 刻），
        // 冷却期间它直接返回 false <b>并不发点击</b>。旧代码在这里按「返回 false = 失败一次」
        // 计数、只给 3 枪额度 —— 于是第 1 枪真发出去、第 2/3 枪全撞在冷却上，
        // 账还没走完就被判失败、把鞘翅放回身上，表现就是用户报的
        // 「切回胸甲后就不操作了」。现在改成：只要账还在，就交给它自己继续走；
        // 它的账被清掉（内部放弃 / 成功）才由下面那两段收尾。
        if (ArmorSlotSwap.restoreChest(player, gameMode, EquipmentSlot.CHEST, OWNER) == false)
        {
            // ⚠️ 关键：`false` 有两种含义 —— 「这一刻在冷却、根本没发枪」与「发了枪但没成功」。
            // 冷却期间它只是没轮到我们，绝不能算作一次失败（否则重试预算被等待吃光，
            // 表现就是「换回胸甲之后就不操作了」）。
            if (ArmorSlotSwap.isRestoreCoolingDown(EquipmentSlot.CHEST))
            {
                return;
            }

            ++restoreClicks;

            if (restoreClicks < MAX_RESTORE_CLICKS && ArmorSlotSwap.isActive(EquipmentSlot.CHEST, OWNER))
            {
                say(gameTime, "点击", "换回第 {} 枪没有生效（胸甲槽={}，缓冲格={}），下一 tick 再试",
                        restoreClicks, itemId(player.getItemBySlot(EquipmentSlot.CHEST)),
                        bufferText(player));

                return;
            }

            // 2026-10-18 ③：最后一档 —— 优先保证「鞘翅在身上、还能继续飞」，
            // 而不是让人停在「穿着备用胸甲、鞘翅在快捷栏里」的状态。
            boolean vital = ArmorSlotSwap.putTargetBackOn(player, gameMode, EquipmentSlot.CHEST, OWNER);

            say(gameTime, "失败", "换回鞘翅这一轮没成功：胸甲槽={}，缓冲格={}；"
                            + "把鞘翅放回身上 {}，已丢掉账本并暂停 1 秒（下一轮重新找备用胸甲）",
                    itemId(player.getItemBySlot(EquipmentSlot.CHEST)), bufferText(player),
                    vital ? "成功" : "失败（请手动穿回）");
            ArmorSlotSwap.forget(EquipmentSlot.CHEST, OWNER);
            phase = Phase.IDLE;
            roundStartAt = 0;
            roundStopPhase = -1;
            retryCooldown = 20;

            return;
        }

        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST, OWNER))
        {
            // 换回成功但账本还在（正常路径不该发生）：收掉，避免下一轮按旧缓冲格点击。
            ArmorSlotSwap.forget(EquipmentSlot.CHEST, OWNER);
        }

        phase = Phase.IDLE;
        roundStartAt = 0;

        // 自证 ④：换回这一刻的胸甲槽（+2 刻再打一次）
        logChestProbe(player, gameTime, "换回鞘翅后");

        if (serverStoppedGliding == false)
        {
            // 服务端一直没看到「未滑翔」⇒ 计数器没归零。
            say(gameTime, "失败", "换甲窗口内服务端没有停止滑翔（本轮计数器没归零）：停留 {} 刻、"
                            + "再等 {} 刻都没看到 isFallFlying=false；已把 RTT 估计 +1 刻",
                    windowTicks, REGLIDE_WAIT_MAX);

            // D-2：这一轮没重置成功 ⇒ 下一轮更早触发（最多到 MIN_TRIGGER_TICKS）。
            measuredRttTicks = Math.min(40, measuredRttTicks + 1);
            retryCooldown = 20;
            roundStopPhase = -1;

            return;
        }

        boolean reGlided = reGlide(player);

        say(gameTime, "换回", "第 {} 轮换回鞘翅（路径 {}，触发刻数 {}，备用 {}；共 {} 枪，停留 {} 刻，"
                        + "看到 false 后再保持 {} 刻）：重进滑翔 {}，胸甲槽={}",
                roundIndex, roundPath, roundTriggerTicks, itemId(roundSpare), swapClicks,
                windowTicks, STOP_SETTLE_TICKS,
                reGlided ? "已发 START_FALL_FLYING" : "失败(已挂重试)",
                itemId(player.getItemBySlot(EquipmentSlot.CHEST)));

        if (reGlided == false)
        {
            // ---- 2026-10-19 修正：不再「一刻定生死」，挂一个重试窗口 ----
            //
            // 【用户报的现象】「有概率不滑翔（鞘翅确实换上去了）」。
            //
            // 【根因】javap 实测 1.21.11 的 {@code Player.tryToStartFallFlying()}：
            //
            // <pre>
            // if (!isFallFlying() && canGlide() && !isInWater()) { startFallFlying(); return true; }
            // return false;
            // </pre>
            //
            // 而 {@code LivingEntity.canGlide()} 的第一条就是 {@code !onGround()}：
            //
            // <pre>
            // if (onGround() || isPassenger() || hasEffect(LEVITATION)) return false;
            // ...再检查各装备槽有没有 GLIDER...
            // </pre>
            //
            // 换回鞘翅这一刻，玩家<b>经常还踩在地上</b>（滑翔贴地终止 / 落地缓冲 / 刚被弹起但
            // onGround 尚未清）。那一刻 {@code canGlide() == false} ⇒ {@code tryToStartFallFlying()}
            // 必然失败 ⇒ 旧的「只试一次」实现就此放弃，只在日志里写一句「按一下跳跃键」。
            // 这就是「有时成功、有时不滑翔」的全部来源 —— 它是<b>时序竞态</b>，不是逻辑错误。
            //
            // 【修法】把「重进滑翔」做成一个有预算的重试，而不是一次尝试：
            //   · 每一刻都重新试（人一旦被重力抬离地面，{@code canGlide()} 就成立了）；
            //   · 只要还在空中就一直试，预算用尽才放弃并如实报失败；
            //   · 人已经落地 / 入水 / 又停止滑翔时立刻收工（不再无意义地试）。
            //
            // 注意这里<b>不</b>伪造按键、也<b>不</b>强改标志位：仍然走
            // {@code tryToStartFallFlying()} + {@code START_FALL_FLYING} 包这条原版路径。
            reglideRetriesLeft = REGLIDE_RETRY_TICKS;
            reglideSent = false;

            return;
        }

        reglideRetriesLeft = 0;
        reglideSent = true;

        // 自证 ④：换回后 +2 刻的探针（由 tick() 在 2 刻后触发）
        restoreProbeAt = tickCounter + 2;
        restoreProbeReglided = reGlided;
        roundStopPhase = -1;
    }

    /**
     * 「换回鞘翅后重进滑翔」的重试（2026-10-19 新增）。
     *
     * <p>见 {@link #tickArmored} 末尾那段注释：{@code tryToStartFallFlying()} 要求
     * {@code canGlide()} 成立，而它要求 {@code !onGround()}。换回那一刻玩家常常还踩在地上，
     * 于是第一次尝试必然失败 —— 但下一秒重力就会把人抬离地面，那时再试就成功了。</p>
     *
     * <p>所以这里每刻重试，直到成功 / 预算用尽 / 玩家已经不需要它（落地、入水、已在滑翔）。</p>
     *
     * @return 是否还在重试（true = 本刻没成，下 tick继续）
     */
    private static boolean retryReGlide(LocalPlayer player, long gameTime)
    {
        if (reglideRetriesLeft <= 0)
        {
            return false;
        }

        // 已经滑翔了（服务端先一步接上 / 玩家自己按了跳）：收工。
        if (player.isFallFlying())
        {
            reglideRetriesLeft = 0;
            say(gameTime, "重试", "重进滑翔已生效（已在滑翔状态），停止重试");

            return false;
        }

        // 已经踩在地上 / 入水 / 在骑乘：不可能再起飞了，如实收工。
        // 注意判 {@code !player.onGround()} 而不是判 canGlide()：canGlide 是 protected，
        // 这里用同样的条件近似表达（onGround 是最常变化的那一条）。
        if (player.onGround() || player.isInWater() || player.isPassenger())
        {
            reglideRetriesLeft = 0;
            say(gameTime, "重试", "重进滑翔放弃重试：{}（再试也不会成功，落地后手动起飞即可）",
                    player.onGround() ? "人已经站在地上" : (player.isInWater() ? "人在水里" : "人在骑乘"));

            return false;
        }

        --reglideRetriesLeft;

        if (reGlide(player))
        {
            reglideRetriesLeft = 0;
            reglideSent = true;
            say(gameTime, "重试", "重进滑翔重试成功（已发 START_FALL_FLYING）");

            return false;
        }

        if (reglideRetriesLeft <= 0)
        {
            say(gameTime, "失败", "重进滑翔重试 {} 刻仍未成功（canGlide 始终不成立）；"
                    + "如果你还在空中，按一下跳跃键即可重新滑翔", REGLIDE_RETRY_TICKS);
        }

        return true;
    }

    /** 自证 ②：打印胸甲槽内容（item id + DAMAGE 真值）。 */
    private static void logChestProbe(LocalPlayer player, long gameTime, String label)
    {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);

        say(gameTime, "胸甲槽", "{}：{}（DAMAGE={}）", label, itemId(chest), damageText(readDamage(chest)));
    }

    /**
     * 缓冲格的一句话描述（2026-10-18 ③：日志里必须同时给出「缓冲格里是什么」，
     * 否则「换回失败」时看不出鞘翅到底在哪儿）。
     */
    private static String bufferText(LocalPlayer player)
    {
        int buffer = ArmorSlotSwap.bufferSlotOf(EquipmentSlot.CHEST);

        if (buffer < 0)
        {
            return "无账本";
        }

        return "第 " + (buffer + 1) + " 格 " + itemId(player.getInventory().getItem(buffer));
    }

    /**
     * <b>绝不裸奔</b>（2026-10-18 ③）：胸甲槽空着时，从背包里找一件胸甲类装备给它穿回去。
     *
     * <p>与 {@link ArmorSlotSwap#enforceInvariant} 的分工很清楚：</p>
     * <ul>
     *   <li>{@code enforceInvariant} 只在<b>账本还在</b>时有效（它知道缓冲格里是什么）；</li>
     *   <li>本方法是<b>账本已经不在</b>时的最后一道兜底 —— 换甲窗口里被服务端回滚、
     *       或者鞘翅被推进背包之后，胸甲槽可能是空的。用户看到的「都脱了下来」就是它。</li>
     * </ul>
     *
     * <p>挑法：优先鞘翅（保证还能继续飞），其次任意能穿在胸甲槽的装备；都找不到就打一条日志，
     * 绝不空点。整个方法只在「胸甲槽为空」时才走，稳态下开销是 0。</p>
     */
    private static void recoverIfBare(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (player.getItemBySlot(EquipmentSlot.CHEST).isEmpty() == false)
        {
            return;
        }

        // 只在「我们自己的换甲窗口里」或「我们自己的账还在」时兜底 ——
        // 玩家平时故意空着胸甲槽、或者别的功能正在换甲，都不该由本功能动手。
        if (phase == Phase.IDLE && ArmorSlotSwap.isActive(EquipmentSlot.CHEST, OWNER) == false)
        {
            return;
        }

        if (ArmorSlotSwap.canClick(player) == false)
        {
            return;
        }

        int glide = -1;
        int anyChest = -1;

        for (int i = 0; i < 36; ++i)
        {
            if (ArmorSlotSwap.isBufferOfOther(EquipmentSlot.CHEST, i) && i < 9)
            {
                continue;
            }

            ItemStack stack = player.getInventory().getItem(i);

            if (stack.isEmpty() || player.isEquippableInSlot(stack, EquipmentSlot.CHEST) == false)
            {
                continue;
            }

            if (stack.has(DataComponents.GLIDER))
            {
                if (glide < 0)
                {
                    glide = i;
                }
            }
            else if (anyChest < 0)
            {
                anyChest = i;
            }
        }

        int source = glide >= 0 ? glide : anyChest;

        if (source < 0)
        {
            blocked(gameTime(player), "bareNoSpare", "不变量",
                    "胸甲槽是空的，背包里也没有能穿回胸甲槽的装备 —— 这一刻先不做任何点击，"
                            + "请手动穿一件胸甲（否则滑翔会中断）");

            return;
        }

        ItemStack stack = player.getInventory().getItem(source);
        boolean ok;

        if (source < 9)
        {
            ok = ArmorSlotSwap.equipFromHotbar(player, gameMode, EquipmentSlot.CHEST, source, OWNER);
        }
        else
        {
            ok = ArmorSlotSwap.prepare(player, gameMode, EquipmentSlot.CHEST, stack.getItem(), OWNER)
                    && ArmorSlotSwap.equip(player, gameMode, EquipmentSlot.CHEST);
        }

        say(gameTime(player), "不变量", "胸甲槽空了：已从{}第 {} 格把 {} 穿回身上 → {}；胸甲槽现在是 {}",
                source < 9 ? "快捷栏" : "主背包", (source < 9 ? source : source) + 1,
                itemId(stack), ok ? "成功" : "失败",
                itemId(player.getItemBySlot(EquipmentSlot.CHEST)));

        if (ok)
        {
            // 这条兜底不是「一轮换甲」，账本要收掉，免得下一轮按错的缓冲格点击。
            ArmorSlotSwap.forget(EquipmentSlot.CHEST, OWNER);
        }
    }

    /**
     * 自证 ④⑤：换回 +2 刻后复查胸甲槽 / 重进滑翔结果 / 本轮鞘翅耐久真值差值。
     *
     * <p>{@code DAMAGE} 是原版组件（{@code DataComponents.DAMAGE}）：换出前读一次、换回后读一次，
     * 差值 &gt; 0 就说明这一轮服务端还是跨过了第 20 刻 —— 直接证据，不需要再猜。</p>
     */
    private static void runRestoreProbe(LocalPlayer player, long gameTime)
    {
        restoreProbeAt = 0;

        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        int damage = readDamage(chest);
        int delta = -1;

        if (roundStartDamage >= 0 && damage >= 0 && chest.getItem() == roundStartItem)
        {
            delta = damage - roundStartDamage;
        }

        logChestProbe(player, gameTime, "换回后+2刻");

        say(gameTime, "耐久", "第 {} 轮：换出前鞘翅 DAMAGE={}，换回后 DAMAGE={}，本轮变化={}",
                roundIndex, damageText(roundStartDamage), damageText(damage),
                delta < 0 ? "不可比" : String.valueOf(delta));

        say(gameTime, "重进滑翔", "换回后+2刻：isFallFlying={}（当时 reGlide {}）",
                player.isFallFlying(), restoreProbeReglided ? "成功" : "失败");

        if (delta > 0)
        {
            say(gameTime, "警告", "本轮鞘翅耐久真的掉了 {} 点：服务端在换出生效前已经跨过第 20 刻，"
                            + "请把这行连同上面的「触发」「观察」「换回」「胸甲槽」一起发回来",
                    delta);
        }

        roundStartDamage = -1;
        roundStartItem = null;
    }

    /**
     * 重新进入滑翔 —— 沿用原版 {@code LocalPlayer.aiStep()} 的三步（不伪造按键）。
     *
     * @return 是否成功把本地滑翔接回来
     */
    private static boolean reGlide(LocalPlayer player)
    {
        if (player.isFallFlying())
        {
            return true;
        }

        if (player.tryToStartFallFlying() == false)
        {
            return false;
        }

        player.connection.send(new ServerboundPlayerCommandPacket(player,
                ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));

        return true;
    }

    // ==================================================================
    // 不在滑翔：落地后的两种收尾
    // ==================================================================

    /**
     * 不在滑翔：收尾。
     *
     * <p><b>2026-10-19：原「落地后切回原胸甲」子项已删除。</b>
     * 它原来在这里做「站在地上就把鞘翅换成备用胸甲」，
     * 与「自动切换鞘翅」职责重叠，而且实际表现是「一跳起来鞘翅就变了」——
     * 现在落地后不再动装备，换甲只由「自动切换鞘翅」在明确时机执行。</p>
     */
    private static void handleNotGliding(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        boolean holdingChestSlot = ArmorSlotSwap.isActive(EquipmentSlot.CHEST, OWNER);

        if (holdingChestSlot && idleTicks >= IDLE_RELEASE_TICKS)
        {
            ArmorSlotSwap.release(player, gameMode, EquipmentSlot.CHEST, OWNER);
        }
    }

    // ==================================================================
    // 安全阀
    // ==================================================================

    /**
     * 第 4 节那几条安全阀（滑翔中调用）。
     *
     * @return 不换甲的原因（中文，同时用作日志节流键）；{@code null} = 这一刻可以换
     */
    private static String unsafeReason(LocalPlayer player)
    {
        if (player.getHealth() <= MIN_HEALTH)
        {
            return "血量 ≤ 3 颗心";
        }

        if (player.hurtTime > 0)
        {
            return "刚挨打（hurtTime>0）";
        }

        if (hasMonsterNearby(player))
        {
            return "8 格内有敌对生物";
        }

        if (hasClearance(player.level(), player) == false)
        {
            return "脚下 8 格不是全空（贴地 / 贴水 / 贴岩浆）";
        }

        return null;
    }

    /** 8 格内有没有敌对生物（与第 4 节安全阀同口径）。 */
    private static boolean hasMonsterNearby(LocalPlayer player)
    {
        Level level = player.level();

        return level.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(DANGER_RADIUS))
                .isEmpty() == false;
    }

    // ==================================================================
    // 2026-10-17 D-4：诊断日志 / 探针小工具
    // ==================================================================

    /** 当前客户端 {@code gameTime}（每个 {@code ClientLevel} 每 tick +1）。 */
    private static long gameTime(LocalPlayer player)
    {
        return player == null || player.level() == null ? 0L : player.level().getGameTime();
    }

    /** 固定前缀日志：{@code [X-Tweak][鞘翅耐久] gameTime=… [步骤] 正文}。 */
    private static void say(long gameTime, String step, String message, Object... args)
    {
        XtweakLog.tagged(LOG_TAG, "gameTime=" + gameTime + " [" + step + "] " + message, args);
    }

    /**
     * 早退原因日志：原因变化时立刻打一条，之后同一原因每 {@link #BLOCK_LOG_INTERVAL} 刻
     * 再打一条 —— 既不静默，也不会每 tick 刷屏。
     */
    private static void blocked(long gameTime, String key, String step, String message, Object... args)
    {
        boolean changed = key.equals(lastBlockKey) == false;

        if (changed || gameTime - lastBlockGameTime >= BLOCK_LOG_INTERVAL)
        {
            lastBlockKey = key;
            lastBlockGameTime = gameTime;
            say(gameTime, step, message, args);
        }
    }

    /** 物品 id（{@code minecraft:iron_chestplate}），空栈返回 {@code air}。 */
    private static String itemId(ItemStack stack)
    {
        return stack == null || stack.isEmpty() ? "air" : stack.getItem().toString();
    }

    /** 物品 id（{@link Item#toString()} 就是注册名）。 */
    private static String itemId(Item item)
    {
        return item == null ? "air" : item.toString();
    }

    /** {@code DataComponents.DAMAGE} 真值；没穿东西返回 -1，没有该组件按 0。 */
    private static int readDamage(ItemStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            return -1;
        }

        Integer value = stack.get(DataComponents.DAMAGE);

        return value == null ? 0 : value;
    }

    private static String damageText(int value)
    {
        return value < 0 ? "无" : String.valueOf(value);
    }

    private static String screenName(Minecraft minecraft)
    {
        return minecraft == null || minecraft.screen == null
                ? "无" : minecraft.screen.getClass().getSimpleName();
    }

    /** 为什么 {@link ArmorSlotSwap#canClick} 是 false（一行诊断，顺序与 canClick 一致）。 */
    private static String clickBlockReason(LocalPlayer player)
    {
        if (player.containerMenu == null)
        {
            return "containerMenu 为空";
        }

        // 2026-10-19：容器判据提到最前面 —— 它才是真正决定「点击会落到哪」的那一条。
        if (player.containerMenu.containerId != ArmorSlotSwap.INVENTORY_MENU_ID)
        {
            Minecraft minecraft = Minecraft.getInstance();

            return "当前容器不是背包（containerId=" + player.containerMenu.containerId
                    + (minecraft != null && minecraft.screen != null
                            ? "，界面 " + screenName(minecraft) : "") + "）";
        }

        Minecraft minecraft = Minecraft.getInstance();

        // 界面开着 + 光标里有东西 = 玩家正在拖拽，让开
        if (minecraft != null && minecraft.screen != null
                && player.containerMenu.getCarried().isEmpty() == false)
        {
            return "界面 " + screenName(minecraft) + " 开着且光标里有 "
                    + player.containerMenu.getCarried().getItem() + "（正在手动操作）";
        }

        if (FarmHotbarSupply.hasOpenLedger())
        {
            return "自动农商 有未收尾的换槽记账";
        }

        return "未知（canClick=false）";
    }

    /**
     * 找一个备用胸甲的 {@link net.minecraft.world.entity.player.Inventory} 槽位。
     *
     * @param hotbarOnly {@code true} = 只扫快捷栏 0~8；{@code false} = 只扫主背包 9~35
     * @return 槽位号；没有返回 -1
     */
    private static int findSpareChestplateSlot(LocalPlayer player, boolean hotbarOnly)
    {
        int start = hotbarOnly ? 0 : 9;
        int end = hotbarOnly ? 9 : 36;

        for (int i = start; i < end; ++i)
        {
            // 猪灵换金装正在用的缓冲格不要抢
            if (ArmorSlotSwap.isBufferOfOther(EquipmentSlot.CHEST, i))
            {
                continue;
            }

            if (isSpareChestplate(player, player.getInventory().getItem(i)))
            {
                return i;
            }
        }

        return -1;
    }

    /** 能不能当替身：能穿在胸甲槽、且<b>不是</b>滑翔翼。 */
    private static boolean isSpareChestplate(LocalPlayer player, ItemStack stack)
    {
        return stack.isEmpty() == false
                && stack.has(DataComponents.GLIDER) == false
                && player.isEquippableInSlot(stack, EquipmentSlot.CHEST);
    }

    /**
     * 脚下 {@link #CLEARANCE_BLOCKS} 格是否全空。
     *
     * <p>没加载的区块 {@code getBlockState} 返回空气 ⇒ 判成「空」（宽松方向：不会因为
     * 区块没加载就永远不生效；代价是「贴着未加载地形低飞」时保护不到）。</p>
     */
    private static boolean hasClearance(Level level, LocalPlayer player)
    {
        int x = player.getBlockX();
        int z = player.getBlockZ();
        int startY = player.getBlockY() - 1;

        for (int i = 0; i < CLEARANCE_BLOCKS; ++i)
        {
            BlockPos pos = new BlockPos(x, startY - i, z);
            BlockState state = level.getBlockState(pos);

            if (state.isAir() == false)
            {
                return false;
            }
        }

        return true;
    }

    /**
     * 找一件「能穿在胸甲槽、且不是滑翔翼」的备用胸甲。
     *
     * <p>判定用原版自己的 {@code isEquippableInSlot(stack, CHEST)}（就是胸甲槽的
     * {@code mayPlace}），再排掉带 {@code DataComponents.GLIDER} 的物品（鞘翅 / 模组滑翔翼）——
     * 换上第二个滑翔翼根本不会让服务端停止滑翔。</p>
     *
     * @return 物品类型；没有返回 null
     */
    public static Item findSpareChestplate(LocalPlayer player)
    {
        if (player == null)
        {
            return null;
        }

        for (int i = 0; i < 36; ++i)
        {
            ItemStack stack = player.getInventory().getItem(i);

            if (isSpareChestplate(player, stack))
            {
                return stack.getItem();
            }
        }

        return null;
    }

    // ==================================================================
    // 给别的功能看的只读状态
    // ==================================================================

    /** 本功能此刻是否占着胸甲槽（④ 猪灵换金装要避开）。 */
    public static boolean holdsChestSlot()
    {
        return ArmorSlotSwap.isActive(EquipmentSlot.CHEST, OWNER);
    }

    /** 当前阶段名（诊断用）。 */
    public static String phaseName()
    {
        return phase.name();
    }

    // ==================================================================
    // 收尾
    // ==================================================================

    /** 功能关掉时：能点的就换回去，不能点的就丢账。 */
    private static void settleAndReset(LocalPlayer player, MultiPlayerGameMode gameMode, String reason)
    {
        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST, OWNER))
        {
            if (player != null && gameMode != null && ArmorSlotSwap.canClick(player))
            {
                ArmorSlotSwap.release(player, gameMode, EquipmentSlot.CHEST, OWNER);
            }
            else
            {
                ArmorSlotSwap.forget(EquipmentSlot.CHEST, OWNER);
            }

            say(gameTime(player), "收尾", "停止换甲（{}），背包已还原", reason);
        }

        phase = Phase.IDLE;
        phaseTicks = 0;
        idleTicks = 0;
        groundTicks = 0;
        retryCooldown = 0;
        roundStartAt = 0;
        roundStopPhase = -1;
        restoreProbeAt = 0;
        roundStartDamage = -1;
        roundStartItem = null;
        lastBlockKey = null;
    }

    /** 换世界 / 死亡：只清账、不点击。 */
    private static void forgetAll()
    {
        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST, OWNER))
        {
            ArmorSlotSwap.forget(EquipmentSlot.CHEST, OWNER);
        }

        phase = Phase.IDLE;
        phaseTicks = 0;
        idleTicks = 0;
        groundTicks = 0;
        retryCooldown = 0;

        // 换世界 / 换维度：本轮的自证基准作废（新世界可能换了一件鞘翅）。
        // 往返估计**不清**：它是连接属性，换维度后仍然有效。
        roundStartAt = 0;
        roundStopPhase = -1;
        roundSawServerStop = false;
        restoreProbeAt = 0;
        roundStartDamage = -1;
        roundStartItem = null;
        lastBlockKey = null;
    }

    /** 账被外部打乱（玩家手动换了胸甲）时收掉，避免下一轮按错的缓冲槽点击。 */
    private static void releaseWhenLedgerBroken(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST, OWNER) == false)
        {
            return;
        }

        Item target = ArmorSlotSwap.targetOf(EquipmentSlot.CHEST);
        int buffer = ArmorSlotSwap.bufferSlotOf(EquipmentSlot.CHEST);
        boolean targetInBuffer = buffer >= 0 && player.getInventory().getItem(buffer).is(target);
        boolean targetWorn = player.getItemBySlot(EquipmentSlot.CHEST).is(target);

        if (targetInBuffer == false && targetWorn == false)
        {
            ArmorSlotSwap.forget(EquipmentSlot.CHEST, OWNER);
        }
    }
}
