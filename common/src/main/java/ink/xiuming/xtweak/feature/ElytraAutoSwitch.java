package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>自动切换鞘翅</b>（无限鞘翅耐久的子设置）—— 本功能自己的行为定义：
 * <b>在空中下落时再按一次跳跃键</b> ⇒ 自动把背包里的鞘翅换上并接上滑翔；<b>落地站稳</b> ⇒ 换回原来那件胸甲。
 *
 * <p><b>本项受一级开关约束</b>：{@code elytraDurability}（总开关）关着时，本功能<b>一个点击都不发</b>
 * —— 它是总开关的子设置，不再独立于总开关运行。</p>
 *
 * <h2>1. 状态机（两个状态 + 一个跳跃键小状态机）</h2>
 *
 * <pre>
 * IDLE   ──（空中按下跳跃 + 正在下落 + 全部安全阀通过 + 胸甲槽里是别的胸甲 + 背包里有鞘翅）──▶  WEARING_ELYTRA
 *         ① 用 ArmorSlotSwap 把鞘翅换上（owner = elytraDurabilityAutoSwitch）
 *         ② 标上「还原债 + 飞行关键」；<b>账本一直保留到落地</b>（2026-10-17 ② 不再 forget）
 *         ③ Player.tryToStartFallFlying() + 原版 START_FALL_FLYING 包（见 {@link ElytraGlideStart}）
 *
 * WEARING_ELYTRA ──（<b>落地站稳</b>：onGround 连续 ≥ {@value #GROUND_SETTLE_TICKS} 刻 + 不再滑翔 +
 *         没有别的换甲窗口）──▶  IDLE
 *         用同一笔账的缓冲格把「原来那件胸甲」换回胸甲槽（ArmorSlotSwap.release，确定性还原）
 *         失败 ⇒ 下一 tick 重试，最多 5 次；5 次仍失败 ⇒ 打明确日志（当前胸甲槽 / 缓冲格）并清账
 * </pre>
 *
 * <h2>1.1 跳跃键：只认「按下的那一瞬」，而且那一刻人必须已经在空中</h2>
 *
 * <p>维护 {@link #lastJumpDown}，只在 {@code isDown() &amp;&amp; !lastJumpDown}（<b>按下沿</b>）时进判定，
 * 并且按下沿必须满足</p>
 *
 * <pre>
 * 按下那一刻人在空中  ← {@link #wasOnGround}（上一 tick 结束时的地面状态，不是本 tick 的 onGround()）
 * 且 已离地 ≥ {@value #MIN_AIRBORNE_TICKS} 刻  ← {@link #airborneTicks}
 * 且 「正在下落」连续 ≥ {@value #MIN_DESCENT_TICKS} 刻成立  ← {@link #descentTicks}
 * </pre>
 *
 * <p><b>为什么用上一 tick 的地面状态</b>：本功能在 {@code Minecraft.tick()} 的 TAIL 采样，
 * 那一刻本 tick 的 {@code aiStep()} 早已跑完 —— 玩家在地面按下跳跃的同一 tick，
 * {@code onGround()} 已经是 false（人已经被弹起来了），直接读它会把「起跳的那一次按键」
 * 误判成「空中按下」。{@link #wasOnGround} 记的是<b>本 tick 开始前</b>的状态，才是
 * 「按下这一瞬人在不在空中」的真值；{@code airborneTicks ≥ 2} 是第二道保险。</p>
 *
 * <p>⇒ 目标行为：<b>跳起来（第一下按键在地面，作废）→ 空中停留 ≥ {@value #MIN_AIRBORNE_TICKS} 刻 →
 * 再按一次跳跃键</b>才换鞘翅；<b>只按一次起跳键绝不切</b>，刚起跳就连点也不切
 * （离地刻数不够），按住不放也不会切（没有新的按下沿）。</p>
 *
 * <h2>1.2 判定与时机</h2>
 *
 * <p><b>换上鞘翅</b>（全部条件同时成立才换，任何一条不满足就一个点击都不发）：</p>
 *
 * <pre>
 * ① 跳跃键「按下沿」，且按下那一刻人已在空中、离地 ≥ {@value #MIN_AIRBORNE_TICKS} 刻（见 1.1）
 * ② 本 tick 也还在空中：{@code !onGround()} 且 {@code airborneTicks ≥ MIN_AIRBORNE_TICKS}
 * ③ 「正在下落」<b>连续 ≥ MIN_DESCENT_TICKS（{@value #MIN_DESCENT_TICKS}）刻</b>成立
 *    —— 上升段（起跳 / 粘液块弹起 / 被抬升）一律不切；单帧竖直速度抖动也凑不出连续计数
 * ④ 没在滑翔（{@code !isFallFlying()}）+ 逐条安全阀全部通过（见第 3 节）
 * ⑤ 胸甲槽里是一件「不是鞘翅的装备」—— 已经是鞘翅就不动（滑翔交给原版跳跃分支）
 * ⑥ 背包里有可用的鞘翅 + 胸甲槽的换甲窗口归自己（见第 2 节）
 * </pre>
 *
 * <p><b>换回原胸甲</b>（只做「落地站稳」，绝不在空中换下鞘翅）：</p>
 *
 * <pre>
 * ① {@code onGround()} 连续成立 ≥ {@value #GROUND_SETTLE_TICKS} 刻（{@link #groundTicks}）
 * ② 不再处于滑翔（{@code !isFallFlying()}）—— 因为已经换上了鞘翅，落地后必须先等共享标志 7 落下
 *    （连续站地超过 {@value #RESTORE_FLYING_FLAG_GRACE_TICKS} 刻还没落下就不再等，避免超时）
 * ③ 不在骑乘；竖直速度没有把这次触地顶成正数（让开「鞘翅弹跳」弹起来的那一刻）
 * ④ 胸甲槽里还是鞘翅（玩家自己换回去了就直接收尾）+ 点击窗口可用 + 账本归自己
 * </pre>
 *
 * <p>第 ② 条是这次修正的重点之一：<b>以「不再滑翔」而不是「刚触地」为换回口径</b>。
 * 刚触地那一刻人可能还在 glide 状态、竖直速度也可能还是正的（被弹跳顶起），
 * 那一刻换下鞘翅会同时掐断弹跳与重新起飞；而等滑翔真正结束再换，观感就是「一落地（含弹跳结束）就把胸甲还给你」。</p>
 *
 * <p>第 ① 条取 {@value #GROUND_SETTLE_TICKS} 刻的<b>连续</b>计数，是为了让判定落在「站在地上」而不是
 * 「某一帧恰好擦到地面」：落地中途蹭一下地面也会被算成站稳。计数在离地那一刻立刻归零，
 * 所以不会出现「刚起跳就被换回」。</p>
 *
 * <h2>2. 账本：整段滑翔都持有</h2>
 *
 * <p>从换上到落地还原<b>整段持有这笔账</b>：缓冲格里就是原胸甲，落地
 * {@link ArmorSlotSwap#release} 一次 SWAP 就能确定性换回（必要时还把鞘翅放回它原来的主背包格）。
 * 如果换上成功后立刻 {@link ArmorSlotSwap#forget}，<b>「原来那件胸甲在哪」就只剩
 * 「物品 + 组件完全相同」这条不可靠的线索</b>：耐久功能可能把同一件胸甲选去当备用甲、
 * 玩家可能动过背包、服务端回滚可能让位置错开。所以账本必须持有到落地。</p>
 *
 * <p>与耐久功能的冲突改用 {@link ArmorSlotSwap} 的 <b>owner 优先级 + 还原债</b>仲裁：</p>
 *
 * <ul>
 *   <li>本功能的账带「还原债」（{@code markRestoreDebt}）与「飞行关键」（{@code markFlightCritical}），
 *       <b>任何别的功能都不许抢占 / 不许 forget</b> —— 谁持有 owner 谁负责还原；</li>
 *   <li>本功能优先级 100（最高）：玩家在空中按跳时，如果耐久 / 猪灵正占着胸甲槽，
 *       走 {@link ArmorSlotSwap#preempt} 让它们<b>先还原、再收账</b>（不是删账），然后本功能接管；</li>
 *   <li>反向不成立：耐久若在滑翔中抢占本功能的账，会先把原胸甲换回身上、鞘翅进快捷栏，
 *       人立刻停止滑翔 —— 所以本功能持账期间耐久<b>让位</b>（每刻一条节流日志），
 *       落地还原、账本清掉后耐久自动恢复。</li>
 * </ul>
 *
 * <p><b>互斥仍然成立</b>：任何点击之前都检查 {@code ArmorSlotSwap.isActive(CHEST)}；
 * 别人的账收不掉就一个点击都不发。</p>
 *
 * <h2>3. 安全阀（宁可这一刻不动，绝不把人摔下去）</h2>
 *
 * <p>「动」只有两个动作：<b>换上鞘翅</b>（不会中断任何滑翔 —— 此刻本来就没在滑翔）与
 * <b>落地站稳后换回胸甲</b>（只在 {@code onGround} 连续成立时做）。任何一条不满足就一个点击都不发：</p>
 *
 * <ol>
 *   <li><del>血量 ≤ 3 颗心 / 正在挨打（{@code hurtTime > 0}）/ 8 格内有敌对生物</del>
 *       —— <b>2026-10-19 已按用户要求全部删除</b>，见 {@link #unsafeReason}；</li>
 *   
 *   <li>胸甲槽被别的换甲账占着且按优先级收不掉（见第 2 节）；</li>
 *   <li>玩家不满足「空中」：在地面 / 水里 / 岩浆里 / 梯子上 / 骑乘 / 创造飞行 /
 *       漂浮效果 / 旁观 / 已经在滑翔；</li>
 *   <li>跳跃键是<b>空中按下的那一瞬</b>（见第 1.1 节），离地 ≥ {@value #MIN_AIRBORNE_TICKS} 刻，
 *       且<b>「正在下落」连续 ≥ {@value #MIN_DESCENT_TICKS} 刻</b> —— 上升段（跳起 / 粘液块弹起）一律不切；</li>
 *   <li>身上没有穿着胸甲（胸甲槽为空）—— 没有「原来那件」可以换回，索性不动；</li>
 *   <li>背包里没有可用的鞘翅（带 {@code GLIDER}、能穿胸甲槽、且不是「下一次伤害就碎」的）；</li>
 *   <li>真正换上后 {@code tryToStartFallFlying()} 失败 —— 只记日志，<b>不会</b>在空中把它换下，
 *       等落地再还胸甲（玩家还可以再按一次跳跃重新起飞）。</li>
 * </ol>
 *
 * <h2>4. 落地还原的补救</h2>
 *
 * <ul>
 *   <li>主路径：{@link ArmorSlotSwap#release} 按账本还原（缓冲格 → 胸甲槽），确定性、不靠物品身份搜索；</li>
 *   <li>失败：<b>下一 tick 立刻重试</b>，最多 {@value #MAX_RESTORE_ATTEMPTS} 次；账本路连续失败 2 次后
 *       再切「快照补救」（按物品快照重新找原胸甲，用 equipFromHotbar / prepare+equip）；</li>
 *   <li>5 次都失败 / 落地等够 {@value #MAX_RESTORE_TICKS} 刻：打一条明确日志
 *       （当前胸甲槽物品、账本缓冲格与其中物品、背包里还能不能找到原胸甲），<b>清掉账本</b>
 *       不再自动点击 —— 物品一件都不会丢，只是要玩家手动把胸甲换回；</li>
 *   <li>落地等待用 <b>{@value #GROUND_SETTLE_TICKS} 刻</b>的<b>连续</b> onGround 计数（不是累计），
 *       所以「跳到一半碰到地面又弹起来」不会把它当成站稳。</li>
 * </ul>
 *
 * <h2>5. 已知限制</h2>
 *
 * <ul>
 *   <li>与无限鞘翅耐久同时打开时：自动切换持账的<b>这一轮滑翔</b>里耐久不换甲（原因见第 2 节），
 *       落地还原后自动恢复；因此开着自动切换飞行时鞘翅仍会按原版每 20 刻掉 1 点耐久；</li>
 *   <li>落地还原期间如果玩家把缓冲格换成「不能穿在胸甲槽」的东西，账本路会连续失败，
 *       之后走快照补救；两条路都失败才放弃（日志里给出格号）；</li>
 *   <li>原版没有「按身份记住某个槽位」的 API，快照补救仍可能用的是背包里另一件
 *       完全相同的胸甲（功能上无差别）；</li>
 *   <li>关掉<b>总开关</b>（{@code elytraDurability}）或关掉本子项时，都<b>不会</b>在空中/落地替你换回胸甲
 *       （避免关功能反而触发一次换甲），账本直接丢掉、鞘翅继续穿着，原胸甲在快捷栏里，手动换回即可。</li>
 * </ul>
 *
 * <p><b>纯客户端</b>：只用原版 {@code MultiPlayerGameMode.handleInventoryMouseClick}（经
 * {@link ArmorSlotSwap}）、{@code Player.tryToStartFallFlying()}、
 * {@code ServerboundPlayerCommandPacket(START_FALL_FLYING)}（经 {@link ElytraGlideStart}）；
 * 不含任何自定义包。</p>
 */
public final class ElytraAutoSwitch
{
    /** 功能标识（日志 / 故障隔离用）—— 与子设置配置名一致。 */
    public static final String FEATURE_ID = "elytraDurabilityAutoSwitch";


    /**
     * <b>换回口径</b>（2026-10-19 新增，为「鞘翅弹跳」的自动换鞘翅复用同一套实现）。
     *
     * <p>两个父功能的换入动作完全一样（空中按跳 ⇒ 换鞘翅 + 接滑翔），
     * 只有「什么时候换回原胸甲」不同：</p>
     *
     * <ul>
     *   <li>{@link #GROUND_SETTLE}：「落地站满 N 刻就换回」—— 给「无限鞘翅耐久」的自动切换用；</li>
     *   <li>{@link #SNEAK_ON_GROUND}：「落地<b>且按下潜行键</b>才换回」—— 给「鞘翅弹跳」用。
     *       落地后没按 Shift 就继续穿鞘翅，玩家可以接着弹跳过坎；按 Shift 才是「这次真的落地」。</li>
     * </ul>
     *
     * <p>把差异收敛成这一个枚举，而不是复制一份类：换入路径（找鞘翅 / 换甲 / 接滑翔）、
     * 安全阀、快照还原、失败补救全部共用 —— 那些是真正容易改坏的部分。</p>
     */
    public enum RestorePolicy
    {
        /** 落地站满 {@link #GROUND_SETTLE_TICKS} 刻就换回（「无限鞘翅耐久」的自动切换）。 */
        GROUND_SETTLE,
        /** 落地 + 按下潜行键才换回（「鞘翅弹跳」的自动切换）。 */
        SNEAK_ON_GROUND
    }

    /** 离地至少这么多刻之后，按下的跳跃键才算「空中按跳」。 */
    private static final int MIN_AIRBORNE_TICKS = 2;

    /**
     * 「起跳那一下」的按下沿，距离现在至少要过这么多刻，空中那次按下才算数。
     *
     * <p>见 {@link #lastGroundJumpTick} 与 {@link #tick()} 里的双护门说明。</p>
     */
    private static final int MIN_TICKS_SINCE_GROUND_PRESS = 2;

    /**
     * 「正在下落」至少要连续这么多刻，才认为玩家真的跳起来在往下掉（默认 <b>2</b> 刻）。
     *
     * <p>与 {@link #MIN_AIRBORNE_TICKS} 是两个独立维度：后者管「人离地了多久」，
     * 本项管「竖直速度连续为负了多久」。上升段（跳跃 / 粘液块 / 抬升）永远凑不满这个计数，
     * 所以「刚起跳的那一下按键」与「跳起来但还在上升」都不会换鞘翅。</p>
     */
    private static final int MIN_DESCENT_TICKS = 2;

    /**
     * 换回原胸甲所需的<b>连续</b>落地刻数（默认 <b>3</b> 刻 = 150 ms）。
     *
     * <p>口径是「已经在滑翔落地之后，再连续站在地上这么多刻」，而不是「触地那一刻」。
     * 两个理由：</p>
     *
     * <ul>
     *   <li>触地那一刻竖直速度可能还是正的（被「鞘翅弹跳」顶起来），也可能正处在落地缓冲里，
     *       这一刻换下鞘翅会掐断弹跳 / 重新起飞；</li>
     *   <li>连续计数在离地那一刻立刻归零（见 {@link #airborneTicks}），所以「贴地蹭一下又弹起来」
     *       不会误判成「站稳了」，观感上仍然是「落地就把胸甲还给你」。</li>
     * </ul>
     */
    private static final int GROUND_SETTLE_TICKS = 3;

    /**
     * <b>换回之前优先等「已经不滑翔」</b>（共享标志 7 已落下）。
     *
     * <p>站到地上的那一刻，服务端的滑翔状态可能还没同步下来（客户端 {@code isFallFlying()} 仍是 true）。
     * 若这时就把鞘翅换下，会出现「人还挂在滑翔里、装备却已经被换掉」的中间态；
     * 而且 {@code isFallFlying()} 为 true 时竖直速度可能仍是正的（弹跳那一支），
     * 换下鞘翅会同时掐断弹跳与后续起飞。所以换回的条件里要先等这条标志落下。</p>
     *
     * <p>原版这条标志由服务端权威清掉（{@code canGlide()} 在 {@code onGround()} 时返回 false
     * ⇒ 服务端 {@code setSharedFlag(7, false)} ⇒ 同步给客户端），因此这条路也顺带覆盖了
     * 「弹跳期间不还原」——弹跳全程 {@code isFallFlying()} 都是 true，而弹跳的触地只有 1 刻，
     * 凑不满下面那个宽限刻数。</p>
     */
    private static final boolean RESTORE_ONLY_WHEN_NOT_FLYING = true;

    /**
     * 等「滑翔标志落下」的宽限刻数（默认 <b>8</b> 刻 = 400 ms）。
     *
     * <p>正常落地时这条标志在 1 个网络往返内就落下了，所以实际换回仍是「落地后很快」。
     * 但服务端与客户端的落地判定偶尔会错开（击退 / 卡在方块边缘 / 高延迟），
     * 那时不能无限等 —— 连续站满 {@value RESTORE_FLYING_FLAG_GRACE_TICKS} 刻就认为「人确实已经站在地上」，
     * 不再拿这条标志当拦路石，避免还原被拖到 {@value #MAX_RESTORE_TICKS} 刻的超时上限。</p>
     */
    private static final int RESTORE_FLYING_FLAG_GRACE_TICKS = 8;

    /**
     * 竖直速度 ≥ 这个值时不在落地还原（格/刻）。
     *
     * <p>「鞘翅弹跳」会在触地那一刻把竖直速度顶成正数（默认 +0.55）并保持滑翔标志，
     * 这时 {@code onGround()} 仍是 true —— 若这一刻就把鞘翅换下，等于把弹跳掐断。
     * 让开这一刻即可：弹起来之后马上又是 airborne。</p>
     */
    private static final double BOUNCE_GUARD_VELOCITY = 0.1D;

    /** 落地后最多等这么多刻（约 10 秒）还没法还原就放弃本次还原。 */
    private static final int MAX_RESTORE_TICKS = 200;

    /**
     * 落地还原最多尝试几次（2026-10-17 ②）。
     *
     * <p>失败后<b>下一 tick 立刻重试</b>（不设 1 秒冷却）；连续 {@value} 次仍失败才放弃，
     * 打一条含「当前胸甲槽 / 缓冲格物品 / 原胸甲还能不能找到」的日志并清账。</p>
     */
    private static final int MAX_RESTORE_ATTEMPTS = 5;

    /** 换上鞘翅失败后的冷却（刻）：避免每 tick 反复点同一个换不了的槽。 */
    private static final int RETRY_COOLDOWN_TICKS = 20;

    /** 账本路连续失败几次之后切「快照补救」（按物品快照重新找原胸甲）。 */
    private static final int SNAPSHOT_AFTER_LEDGER_FAILURES = 2;

    // ==================================================================
    // 运行期状态
    // ==================================================================

    /** 是否正处在「我们换上了鞘翅、还欠一次落地还原」的状态。 */
    private static boolean active;

    /** 换上鞘翅之前胸甲槽里那件装备的快照（只在快照补救 / 日志里用；主路径靠账本）。 */
    private static ItemStack originalChest = ItemStack.EMPTY;

    /** 换下来的原胸甲当时落在哪个快捷栏格（0~8，-1 = 不知道）：只作为快照补救的优先候选。 */
    private static int chestHome = -1;

    /** 进入 {@link #active} 之后站在地上过了多少刻（落地等待超时用）。 */
    private static int activeTicks;

    /** 连续踩在地上多少刻。 */
    private static int groundTicks;

    /** 连续离地多少刻。 */
    private static int airborneTicks;

    /**
     * 连续<b>下落</b>多少刻（竖直速度 &lt; 0）。
     *
     * <p>换上鞘翅要求「正在下落」持续到这么多刻，而不是「这一帧竖直速度恰好 &lt; 0」：
     * 起跳的那一瞬、被粘液块弹起的上升段、以及跳跃键与 {@code aiStep()} 的采样相位差，
     * 都会让单帧的竖直速度短暂为负。{@value #MIN_DESCENT_TICKS} 刻的连续确认把这类抖动挡掉，
     * 语义回到「跳起来之后正在往下掉，这时再按跳跃」。离地 / 触地 / 竖直速度转正都立刻归零。</p>
     */
    private static int descentTicks;

    /** 换上失败 / 还原点击失败后的冷却（刻）。 */
    private static int cooldown;

    /**
     * 上一刻跳跃键是不是按下状态。
     *
     * <p>2026-10-17 ①：只认「按下沿」（{@code isDown() && !lastJumpDown}）——
     * 按住不放时这个字段一直是 true，永远凑不出新的按下沿，所以不会误触发。</p>
     */
    private static boolean lastJumpDown;

    /**
     * 本 tick 是否收到一个「<b>人已经在空中</b>时按下跳跃」的按下沿（只在该 tick 有效）。
     *
     * <p>由 {@link #wasOnGround} 与 {@link #airborneTicks} 共同判定，见类注释第 1.1 节。</p>
     */
    private static boolean airJumpPressed;

    /**
     * 上一 tick 结束（= 本 tick 开始）时玩家是否站在地上。
     *
     * <p>TAIL 采样时本 tick 的 {@code onGround()} 已经被移动 / 起跳改写，不能拿它判断
     * 「按下那一瞬在不在空中」。这个字段才是那一刻的真值。</p>
     */
    private static boolean wasOnGround = true;

    /**
     * 上一次「在地面按下跳跃键」发生在哪一刻（{@link #tickSerial} 口径；-1 = 还没发生过）。
     *
     * <h2>为什么光有 airborneTicks 不够（这个问题反复出现三次的真正原因）</h2>
     *
     * <p>「跳起就换鞘翅」的本质是：<b>起跳那一次按下，被当成了「空中再按一次」</b>。
     * 之前几轮我一直在调 {@code airborneTicks} 的门槛（2 刻），但它有两个漏洞：</p>
     *
     * <ol>
     *   <li><b>连点</b>：玩家起跳时按住跳键不放或连点两下（跳跃键在 MC 里按住会连续起跳），
     *       第二次按下沿落地的同一刻就可能是「已离地 2 刻」，于是被判成空中按跳。</li>
     *   <li><b>相位差</b>：本功能在 {@code Minecraft.tick()} 的 TAIL 采样，
     *       {@code airborneTicks} 是<b>本 tick 移动之后</b>才更新的；
     *       而 {@code minecraft.options.keyJump.isDown()} 读的是<b>本 tick 输入处理时</b>的状态。
     *       两者差一刻，正好能把「起跳」与「空中按」混淆。</li>
     * </ol>
     *
     * <p><b>真正的判据是「这两次按下之间隔了多久」</b>，而不是「离地多久」：
     * 起跳那次按下的时刻记在这里，空中那次按下必须与它<b>相隔至少
     * {@value #MIN_TICKS_SINCE_GROUND_PRESS} 刻</b>。</p>
     */
    private static long lastGroundJumpTick = -1L;

    /** 客户端 tick 序号（只用于量「两次按下相隔几刻」，换世界/关功能时重置）。 */
    private static long tickSerial;

    /** 落地还原已经连续失败了几次（最多 {@value #MAX_RESTORE_ATTEMPTS} 次）。 */
    private static int restoreAttempts;

    /** 账本路连续失败后是否已切到「快照补救」路径。 */
    private static boolean snapshotFallback;

    /** 上一次看到的世界 / 维度（换世界就清状态）。 */
    private static ClientLevel lastLevel;
    private static ResourceKey<Level> lastDimension;

    /**
     * 当前这一轮换甲是用哪套口径开的（{@code null} = 没有在跑）。
     *
     * <p><b>为什么需要它</b>：本类现在服务<b>两个</b>父功能 ——
     * 「无限鞘翅耐久」的自动切换（{@link RestorePolicy#GROUND_SETTLE}）与
     * 「鞘翅弹跳」的自动切换（{@link RestorePolicy#SNEAK_ON_GROUND}）。
     * 换入动作完全相同，只有换回口径不同，所以共用一份状态与代码；
     * 这个字段记住「这一轮该按哪套口径换回」。</p>
     *
     * <p><b>为什么共用一份状态是安全的</b>：两个父功能
     * （{@code elytraDurability} 与 {@code elytraBounce}）<b>互斥</b>，
     * {@code ElytraDurabilityGuard.enforceBounceExclusivity()} 在每个 tick 的最前面
     * 就把两个都开着的情况收敛成一个，而它排在本类之前执行。
     * 所以任一时刻最多只有一个父功能在跑，状态不会互相踩。</p>
     *
     * <p>万一模式真的变了（玩家中途切换父功能），见 {@link #tick()} 里的处理：
     * 丢掉这一轮（不点击、不换甲），与新开功能时的行为一致。</p>
     */
    private static ActiveMode activeMode;

    /**
     * 一个「换甲模式」= 一组（owner, 换回口径, 日志标签）。
     *
     * @param owner  这笔账归谁（决定别的功能能不能抢占）
     * @param policy 换回原胸甲的口径
     * @param logTag 日志里显示的功能名
     */
    private record ActiveMode(String owner, RestorePolicy policy, String logTag)
    {
    }

    /** 「无限鞘翅耐久」的自动切换：落地站满 3 刻就换回。 */
    private static final ActiveMode MODE_DURABILITY = new ActiveMode(
            ArmorSlotSwap.OWNER_ELYTRA_AUTO_SWITCH, RestorePolicy.GROUND_SETTLE, "自动切换鞘翅");

    /** 「鞘翅弹跳」的自动切换：落地 + 按下潜行键才换回。 */
    private static final ActiveMode MODE_BOUNCE = new ActiveMode(
            ArmorSlotSwap.OWNER_ELYTRA_BOUNCE_SWITCH, RestorePolicy.SNEAK_ON_GROUND, "弹跳自动换鞘翅");

    /** 当前模式的 owner（没在跑时退回「无限鞘翅耐久」的 owner，保证兜底逻辑有个确定值）。 */
    private static String owner()
    {
        return activeMode != null ? activeMode.owner() : ArmorSlotSwap.OWNER_ELYTRA_AUTO_SWITCH;
    }

    /** 当前模式的换回口径（没在跑时按「落地站满」处理）。 */
    private static RestorePolicy policy()
    {
        return activeMode != null ? activeMode.policy() : RestorePolicy.GROUND_SETTLE;
    }

    /** 当前模式的日志标签。 */
    private static String logTag()
    {
        return activeMode != null ? activeMode.logTag() : "自动切换鞘翅";
    }

    private ElytraAutoSwitch()
    {
    }

    // ==================================================================
    // 每 tick 驱动（由 MinecraftTickMixin 在 Minecraft.tick() 的 TAIL 调用）
    // ==================================================================

    /** 客户端 tick 入口（异常按功能隔离）。 */
    public static void onClientTick()
    {
        FeatureGuard.run(FEATURE_ID, "每 tick 检查", ElytraAutoSwitch::tick);
    }

    /**
     * 判断这一刻该用哪个模式，返回 {@code null} = 这个功能这一刻不工作。
     *
     * <p>两个父功能各有一把「总开关 + 子项」双门：</p>
     * <ul>
     *   <li>无限鞘翅耐久（{@code elytraDurability}）+ 它的 {@code AUTO_SWITCH}；</li>
     *   <li>鞘翅弹跳（{@code elytraBounce}）+ 它的 {@code AUTO_SWITCH}
     *       <b>且</b> {@code STOP_WHEN_SNEAKING} 开着（否则没有「按 Shift 落地」这个流程，
     *       换上去就没人负责换回来）。</li>
     * </ul>
     *
     * <p>两个都满足时取「无限鞘翅耐久」——它优先级更高（飞行关键），
     * 而且那种情况本来就应当由 {@code enforceBounceExclusivity()} 收敛掉，这里只是排序兜底。</p>
     */
    private static ActiveMode resolveMode()
    {
        if (XTweakConfigs.Features.ELYTRA_DURABILITY.getBooleanValue()
                && PersonalConfig.ElytraDurability.AUTO_SWITCH.getBooleanValue())
        {
            return MODE_DURABILITY;
        }

        if (XTweakConfigs.Features.ELYTRA_BOUNCE.getBooleanValue()
                && PersonalConfig.ElytraBounce.STOP_WHEN_SNEAKING.getBooleanValue()
                && PersonalConfig.ElytraBounce.AUTO_SWITCH.getBooleanValue())
        {
            return MODE_BOUNCE;
        }

        return null;
    }

    private static void tick()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null)
        {
            return;
        }

        ActiveMode mode = resolveMode();
        LocalPlayer player = minecraft.player;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        ClientLevel level = minecraft.level;

        if (mode == null)
        {
            // 关功能不发任何点击：鞘翅继续穿着，原胸甲在快捷栏里（见类注释第 5 节）。
            resetState(null);
            // 不重置 lastJumpDown：它是「按键当前状态」的记忆，置 false 会凭空造出一个按下沿，
            // 下一刻若按键正被按住就会被误判成「空中按跳」（2026-10-19 第五次修正）。
            airJumpPressed = false;
            lastGroundJumpTick = -1L;
            wasOnGround = true;
            descentTicks = 0;

            return;
        }

        // 模式中途换了（玩家切换了父功能）：丢掉这一轮，不在半途改口径。
        // 不点击 = 物品一件都不会丢，最坏情况是鞘翅继续穿着、玩家手动换回。
        if (activeMode != null && activeMode.equals(mode) == false && active)
        {
            XtweakLog.tagged(activeMode.logTag(),
                    "[收尾] 换甲模式变了（{} -> {}），丢弃这一轮（不点击，物品都在背包里）",
                    activeMode.logTag(), mode.logTag());

            resetState(null);
        }

        activeMode = mode;

        if (player == null || gameMode == null || level == null)
        {
            resetState(null);
            // 不重置 lastJumpDown：它是「按键当前状态」的记忆，置 false 会凭空造出一个按下沿，
            // 下一刻若按键正被按住就会被误判成「空中按跳」（2026-10-19 第五次修正）。
            airJumpPressed = false;
            lastGroundJumpTick = -1L;
            descentTicks = 0;

            return;
        }

        if (level != lastLevel
                || (lastDimension != null && lastDimension.equals(level.dimension()) == false))
        {
            resetState(null);
            lastLevel = level;
            lastDimension = level.dimension();
        }

        if (player.isRemoved() || player.isDeadOrDying() || player.isSpectator())
        {
            resetState(null);
            // 不重置 lastJumpDown：它是「按键当前状态」的记忆，置 false 会凭空造出一个按下沿，
            // 下一刻若按键正被按住就会被误判成「空中按跳」（2026-10-19 第五次修正）。
            airJumpPressed = false;
            lastGroundJumpTick = -1L;
            descentTicks = 0;

            return;
        }

        // 兜底：没在 active 状态却还留着本功能的账（例如上一刻中途抛了异常）⇒ 静默丢账，
        // 绝不拿一笔来历不明的账去点背包。
        if (active == false && ArmorSlotSwap.isActive(EquipmentSlot.CHEST, owner()))
        {
            ArmorSlotSwap.forget(EquipmentSlot.CHEST, owner());
        }

        long gameTime = level.getGameTime();

        if (cooldown > 0)
        {
            --cooldown;
        }

        // ---- 1) 先更新「离地 / 触地 / 连续下落」计数（后面的按下沿判定要用本 tick 的值） ----
        boolean onGround = player.onGround();
        boolean descending = player.getDeltaMovement().y < 0.0D;

        if (onGround)
        {
            ++groundTicks;
            airborneTicks = 0;
            descentTicks = 0;
        }
        else
        {
            groundTicks = 0;
            ++airborneTicks;

            // 「正在下落」要求连续成立：上升段（起跳 / 粘液块弹起 / 被抬升）一律归零，
            // 单帧抖动凑不出连续计数，所以起跳那一下不会被当成「空中下落」。
            descentTicks = descending ? descentTicks + 1 : 0;
        }

        // ---- 2) 跳跃键：必须是「起跳之后的第二次按下」，不是起跳那一次 ----
        ++tickSerial;

        boolean jumpDown = minecraft.options.keyJump.isDown();
        boolean jumpEdge = jumpDown && lastJumpDown == false;
        lastJumpDown = jumpDown;

        airJumpPressed = false;

        if (jumpEdge)
        {
            // 按下这一瞬人在地上 ⇒ 这是「起跳」，记下时刻，绝不换鞘翅。
            // TAIL 采样时本 tick 的 aiStep 已经跑完，起跳会让人在本 tick 就变成「离地」，
            // 所以这里必须用上一 tick 的状态（wasOnGround）判断「按下那一刻」。
            if (wasOnGround)
            {
                lastGroundJumpTick = tickSerial;
            }
            else
            {
                // 按下这一瞬已经在空中 —— 候选的「空中按跳」。还要过两道：
                //
                // ① 离地够久：排除「起跳同 tick 被弹起后立即读到离地」的相位差。
                // ② 距上一次地面起跳够久：排除连点 / 按住连续起跳时，
                //    第二次按下沿立刻被当成「空中按」。
                //
                // ★★ 2026-10-19 第五次修正（关键）：基准点不存在时<b>必须不放行</b>。
                //    旧写法是 `lastGroundJumpTick < 0 || 差 >= 2` —— 基准点不存在就放行，
                //    这正好给「伪造的按下沿」开了一扇门：还原时 {@code resetState()}
                //    把基准点清成 -1，同一刻或下一刻若出现一个按下沿（哪怕人是刚被弹起来、
                //    或者上一刻的按键状态没被采到），第 ② 道门直接通过，只剩 ① 一道门，
                //    于是「跳起就换鞘翅」。
                //
                //    现在的语义是：<b>必须先看到过一次「在地面按下跳跃」，空中那次按下才算数。</b>
                //    没有基准点 ⇒ 不知道上一次地面起跳是什么时候 ⇒ 无从判断这是不是「第二次」⇒
                //    保守地不动手。代价是「从台阶边缘直接走下去、再在空中按跳」这一次不触发，
                //    但那种情况下玩家按第一次时已经在空中，本来也不该算「跳起之后再次按跳」。
                boolean longEnoughAirborne = airborneTicks >= MIN_AIRBORNE_TICKS;
                boolean hasGroundReference = lastGroundJumpTick >= 0;
                boolean farEnoughFromGroundPress = hasGroundReference
                        && tickSerial - lastGroundJumpTick >= MIN_TICKS_SINCE_GROUND_PRESS;

                airJumpPressed = longEnoughAirborne && farEnoughFromGroundPress;

                if (airJumpPressed == false)
                {
                    blocked("jumpTooEarly", "判定",
                            "空中按跳被忽略：离地 {} 刻（需 ≥{}）、距地面起跳 {}（需 ≥{}）"
                                    + "—— 这是「跳起的那一下」，不是「空中再按」",
                            airborneTicks, MIN_AIRBORNE_TICKS,
                            hasGroundReference ? String.valueOf(tickSerial - lastGroundJumpTick) : "无基准点",
                            MIN_TICKS_SINCE_GROUND_PRESS);
                }
            }
        }

        wasOnGround = onGround;

        // ---- 3) 第一优先级：欠着一次「落地换回胸甲」 ----
        if (active)
        {
            // 超时只统计「已经站在地上」的刻数：滑翔再久也不该把还原预算耗光。
            if (onGround)
            {
                ++activeTicks;
            }

            handleRestore(player, gameMode, minecraft, gameTime);

            return;
        }

        // 已经在滑翔（原版自己起飞的）⇒ 不碰装备
        if (player.isFallFlying())
        {
            return;
        }

        if (airJumpPressed == false || cooldown > 0)
        {
            return;
        }

        // 再确认「现在」也还在空中，并且<b>已经离地足够久</b>。
        //
        // 2026-10-19（第二次修正）：与 {@code airJumpPressed} 恢复同一套口径。
        // 上一轮这里也被我一起放宽了，两道保护同时失效 ⇒「跳起来就换鞘翅」。
        // 现在两道都要求 {@code airborneTicks >= MIN_AIRBORNE_TICKS}：
        // 前者管「按下那一瞬」，这里管「真正执行的这一瞬」，两边一致才动手。
        if (onGround || airborneTicks < MIN_AIRBORNE_TICKS)
        {
            return;
        }

        // ③ 不再要求「正在下落」：人在空中上升段 / 平飞时按空格也应该生效
        //（用户口径）——「起跳那一瞬」与「刚离地就连点」由上面两道
        // {@code airborneTicks >= MIN_AIRBORNE_TICKS} 挡住，不需要再靠竖直速度判断。

        // ---- 空中按跳：逐条安全阀，任何一条不过就一个点击都不发 ----
        String unsafe = unsafeReason(player);

        if (unsafe != null)
        {
            blocked("unsafe:" + unsafe, "安全阀", unsafe);

            return;
        }

        // 别的功能的换甲窗口（无限鞘翅耐久 / 猪灵换金装）：按 owner 优先级仲裁。
        // 本功能是飞行关键（优先级 100），可以要求它们「先还原、再收账」，但绝不直接删账。
        boolean preempted = false;

        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST))
        {
            if (ArmorSlotSwap.preempt(player, gameMode, EquipmentSlot.CHEST, owner()) == false)
            {
                blocked("foreignLedger", "让位",
                        "胸甲槽的换甲账属于 {}（优先级 {}），这一刻收不掉它的账 —— 本功能一个点击都不发",
                        ArmorSlotSwap.ownerOf(EquipmentSlot.CHEST),
                        ArmorSlotSwap.priorityOfSlot(EquipmentSlot.CHEST));

                return;
            }

            preempted = true;
        }

        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);

        if (chest.isEmpty())
        {
            blocked("noChest", "不换", "胸甲槽是空的：没有「原来那件胸甲」可以换回，本功能不动装备");

            return;
        }

        if (chest.has(DataComponents.GLIDER))
        {
            // 身上已经是鞘翅：滑翔由原版 aiStep 的跳跃键分支接管，不需要我们换甲。
            // 例外：刚刚按优先级收掉了别人的换甲窗口，鞘翅是「换回来」的 —— 顺手把滑翔接上
            // （三步与自动切换同一套），免得等原版下一 tick 的跳跃键分支（那时按键可能已经松开）。
            if (preempted)
            {
                boolean started = startGliding(player);

                blocked("preemptedGlide", "接管", started
                        ? "已按优先级收掉别人的换甲窗口，胸甲槽里已经是鞘翅，已发 START_FALL_FLYING 续上滑翔"
                        : "已按优先级收掉别人的换甲窗口，胸甲槽里已经是鞘翅，但 tryToStartFallFlying() 没成功");
            }

            return;
        }

        if (ArmorSlotSwap.canClick(player) == false)
        {
            blocked("cannotClick", "不能点击", "现在不能发容器点击（界面 / 容器 / 别的记账）");

            return;
        }

        tryEquip(player, gameMode, gameTime);
    }

    // ==================================================================
    // 换上鞘翅并起飞
    // ==================================================================

    private static void tryEquip(LocalPlayer player, MultiPlayerGameMode gameMode, long gameTime)
    {
        int hotbar = findElytra(player, true);
        int main = hotbar >= 0 ? -1 : findElytra(player, false);

        if (hotbar < 0 && main < 0)
        {
            XtweakLog.once("elytraAutoSwitch.noElytra", logTag(), "找鞘翅",
                    "背包里没有可用的鞘翅（要带滑翔组件、能穿在胸甲槽、且不是只剩 1 点耐久的那件）——"
                            + "这一刻不换装备");

            return;
        }

        // 换之前先记住「原来那件胸甲」（账本里还会再存一份；这里的快照只给「快照补救」用）。
        ItemStack original = player.getItemBySlot(EquipmentSlot.CHEST).copy();
        boolean equipped;
        int home;

        if (hotbar >= 0)
        {
            equipped = ArmorSlotSwap.equipFromHotbar(player, gameMode, EquipmentSlot.CHEST, hotbar, owner());
            home = hotbar;
        }
        else
        {
            Item elytra = player.getInventory().getItem(main).getItem();

            if (ArmorSlotSwap.prepare(player, gameMode, EquipmentSlot.CHEST, elytra, owner()) == false)
            {
                XtweakLog.once("elytraAutoSwitch.prepareFailed", logTag(), "换甲",
                        "没能把鞘翅挪进快捷栏缓冲格（服务端可能拒绝了这次 SWAP），这一刻放弃");

                cooldown = RETRY_COOLDOWN_TICKS;

                return;
            }

            home = ArmorSlotSwap.bufferSlotOf(EquipmentSlot.CHEST);
            equipped = ArmorSlotSwap.equip(player, gameMode, EquipmentSlot.CHEST);
        }

        if (equipped == false)
        {
            ArmorSlotSwap.forget(EquipmentSlot.CHEST, owner());
            XtweakLog.once("elytraAutoSwitch.equipFailed", logTag(), "换甲",
                    "换甲点击没有生效（胸甲槽现在是 {}），这一刻放弃", itemId(player.getItemBySlot(
                            EquipmentSlot.CHEST)));

            cooldown = RETRY_COOLDOWN_TICKS;

            return;
        }

        // ---- 2026-10-19 用户口径定稿：换上鞘翅后<b>立刻释放换甲账本</b> ----
        //
        // 用户指出这两个功能本来就不冲突：
        //   自动换鞘翅只做两件事 —— ① 空中按空格：记快照 + 换鞘翅 + 切滑翔；
        //                          ② 落地：按快照切回原胸甲。
        //   <b>这两件事之间它什么都不做</b>，所以没有理由长期占着胸甲槽的账本。
        //   鞘翅无限耐久在那段「无事发生」的时间里换甲，与它完全互不干扰。
        //
        // 旧实现把账本一直持到落地（还标了「还原债 + 飞行关键」），于是：
        //   · 鞘翅耐久每次想换甲都被「别让位」拦住 ⇒ 用户实测「一次都不换」；
        //   · 两个功能互相锁死，谁都不干活。
        // 现在改成：换完之后立刻 forget（账本清掉），**只用自己记的快照**（originalChest）
        // 在落地时还原 —— 按物品快照查找，本来就不需要账本。
        ArmorSlotSwap.forget(EquipmentSlot.CHEST, owner());

        active = true;
        originalChest = original;
        chestHome = home;
        activeTicks = 0;
        groundTicks = 0;
        descentTicks = 0;
        restoreAttempts = 0;
        snapshotFallback = false;

        boolean glided = startGliding(player);

        XtweakLog.tagged(logTag(), "gameTime={} [换上] 空中按跳：胸甲槽 {} -> {}（原胸甲 {} 落在快捷栏第 {} 格），"
                        + "重进滑翔 {}",
                gameTime, itemId(original), itemId(player.getItemBySlot(EquipmentSlot.CHEST)),
                itemId(original), home + 1, glided ? "成功（已发 START_FALL_FLYING）" : "失败");

        if (glided == false)
        {
            XtweakLog.once("elytraAutoSwitch.glideFailed", logTag(), "起飞",
                    "鞘翅已经穿上，但 tryToStartFallFlying() 失败（入水 / 在地面 / 被拴住 / 鞘翅快坏）——"
                            + "不会在空中把它换下，落地后再还胸甲；你还可以再按一次跳跃");
        }

        // ②：耐久功能在「本功能持账」的整段滑翔里会主动让位（见类注释第 2 节）。
        // 这里只打一条，避免玩家以为耐久失效了。
        if (XTweakConfigs.Features.ELYTRA_DURABILITY.getBooleanValue())
        {
            XtweakLog.once("elytraAutoSwitch.durabilityPaused", logTag(), "互斥",
                    "本轮滑翔的胸甲槽由自动切换持有（落地要用这笔账还原原胸甲）；无限鞘翅耐久会等到"
                            + "落地还原完成后再恢复换甲 —— 这一轮滑翔里鞘翅会按原版每 20 刻掉 1 点耐久");
        }
    }

    /**
     * 重新进入滑翔（2026-10-17 ②：与「鞘翅弹跳」共用 {@link ElytraGlideStart} 的三步）。
     *
     * <p>原版口径见 {@code LocalPlayer.aiStep()}：{@code tryToStartFallFlying()} 成功后必须再发
     * {@code ServerboundPlayerCommandPacket(START_FALL_FLYING)}，否则只有客户端本地标志位，
     * 下一帧就被服务端覆盖。</p>
     *
     * @return 是否已经处在滑翔状态（本来就在 / 这一次成功接上）
     */
    private static boolean startGliding(LocalPlayer player)
    {
        if (player.isFallFlying())
        {
            return true;
        }

        return ElytraGlideStart.start(player);
    }

    // ==================================================================
    // 落地：换回原来那件胸甲
    // ==================================================================

    /**
     * 落地还原（2026-10-17 ② 重写；2026-10-19 支持两种换回口径）。
     *
     * <p>主路径 = 按账本 {@link ArmorSlotSwap#release}（确定性）；失败下一 tick 重试，
     * 账本路连续失败 {@value #SNAPSHOT_AFTER_LEDGER_FAILURES} 次后切快照补救；
     * 累计 {@value #MAX_RESTORE_ATTEMPTS} 次仍失败就清账并打一条明确日志。</p>
     *
     * <p><b>「什么时候算可以换回」由 {@link #policy()} 决定</b>：</p>
     * <ul>
     *   <li>{@link RestorePolicy#GROUND_SETTLE}：落地连续站满 {@value #GROUND_SETTLE_TICKS} 刻；</li>
     *   <li>{@link RestorePolicy#SNEAK_ON_GROUND}：落地<b>且按下潜行键</b>。
     *       落地后没按 Shift 就继续穿鞘翅（玩家还能接着弹跳过坎），
     *       按 Shift 才是「这次真的要落地了」。</li>
     * </ul>
     *
     * @return 是否已经处理完（true = 这一刻不用再看别的了）
     */
    private static boolean handleRestore(LocalPlayer player, MultiPlayerGameMode gameMode, Minecraft minecraft,
            long gameTime)
    {
        // 滑翔中绝不换下鞘翅（会中断滑翔，可能把人摔下去）。
        if (player.isPassenger())
        {
            return false;
        }

        if (policy() == RestorePolicy.SNEAK_ON_GROUND)
        {
            return handleSneakRestore(player, gameMode, minecraft, gameTime);
        }

        // 落地口径 = 「连续站在地上 ≥ GROUND_SETTLE_TICKS 刻」。
        // 用连续计数而不是「触地那一刻」：触地瞬间可能还在滑翔状态 / 还在落地缓冲，
        // 而且「跳到一半蹭到地面」也不该被当成站稳（离地那一刻计数就归零）。
        if (player.onGround() == false || groundTicks < GROUND_SETTLE_TICKS)
        {
            return false;
        }

        // 站到地上不代表这个人的滑翔状态已经结束：客户端那条共享标志要等服务端同步。
        // 还在滑翔时不换回 —— 否则会造出「人在滑翔、装备已被换掉」的中间态，
        // 并且会掐断同刻由「鞘翅弹跳」接上的滑翔（弹跳期间 isFallFlying() 一直是 true）。
        // 宽限理由见 RESTORE_FLYING_FLAG_GRACE_TICKS：标志迟迟不落时不能无限等。
        if (RESTORE_ONLY_WHEN_NOT_FLYING
                && player.isFallFlying()
                && groundTicks < RESTORE_FLYING_FLAG_GRACE_TICKS)
        {
            return false;
        }

        // 触地那一刻竖直速度还是正的 ⇒ 可能刚被弹起来，让开这一刻
        if (player.getDeltaMovement().y >= BOUNCE_GUARD_VELOCITY)
        {
            return false;
        }

        ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);

        // 玩家自己已经换回原胸甲（或脱了鞘翅）：本次自动切换目标达成，清状态即可。
        if (matchesOriginal(worn))
        {
            resetState("胸甲槽里已经是原来那件胸甲，本次自动切换完成");

            return true;
        }

        if (worn.has(DataComponents.GLIDER) == false)
        {
            resetState("胸甲槽里已经不是鞘翅（玩家手动换了装备），丢弃这次还原");

            return true;
        }

        if (activeTicks > MAX_RESTORE_TICKS)
        {
            giveUpRestore(player, gameTime, "落地后等了 " + MAX_RESTORE_TICKS + " 刻仍无法还原"
                    + "（界面一直开着 / 别的功能一直在换甲）");

            return true;
        }

        // 判定做完了，交给共用的还原动作（与 SNEAK_ON_GROUND 口径同一套）。
        return doRestore(player, gameMode, minecraft, gameTime);
    }

    /**
     * <b>「落地 + 按下潜行键」才换回</b>（{@link RestorePolicy#SNEAK_ON_GROUND}，
     * 2026-10-19 新增 —— 给「鞘翅弹跳」的自动换鞘翅用）。
     *
     * <h2>为什么判定是「落地 + Shift」而不是「落地」</h2>
     *
     * <p>用户口径：弹跳的价值就是「贴地连续飞」。如果落地就换回胸甲，
     * 弹跳过坎时会被换甲打断，然后落地 → 换胸甲 → 还得手动换回鞘翅才能再飞。</p>
     *
     * <p>所以落地只是<b>必要条件</b>，还要按下 Shift 才换回 ——
     * Shift 在这里充当「这次真的要落地了」的手动确认。落地后不按 Shift，
     * 鞘翅继续穿着，玩家可以接着弹跳。</p>
     *
     * <h2>与 {@link RestorePolicy#GROUND_SETTLE} 的复用关系</h2>
     *
     * <p>本方法只做「什么时候可以换回」的判定，真正的换回动作完全复用
     * {@link #doRestore}（账本优先、失败切快照补救、次数上限、失败日志全部同一套）。
     * 这样两套口径的唯一差异就只有「触发时机」这一处，改动面最小。</p>
     *
     * @return 是否已经处理完（true = 这一刻不用再看别的了）
     */
    private static boolean handleSneakRestore(LocalPlayer player, MultiPlayerGameMode gameMode,
            Minecraft minecraft, long gameTime)
    {
        // ① 必须站在地上。空中滑翔时按 Shift 只是在下降，不是「要落地」。
        if (player.onGround() == false)
        {
            return false;
        }

        // ② 按着潜行键 —— 本口径的<b>唯一</b>触发条件。
        //
        // 2026-10-19（用户口径）：不设任何额外等待。
        // 之前这里还有一道 {@code groundTicks >= 3}，本意是排除「弹跳触地那一瞬」，
        // 但用户指出：<b>按 Shift 本身就意味着弹跳已经被 STOP_WHEN_SNEAKING 停掉了</b>，
        // 不存在「弹跳还在弹」的可能；多加一道等待只会让换回变慢、甚至出现
        // 「按了 Shift 却没换回来」。
        // 所以现在就是「落地 + 按下 Shift」两条，按下的那一刻就能动手。
        if (player.isShiftKeyDown() == false)
        {
        // 落地了但没按 Shift：什么都不做，鞘翅继续穿着，玩家可以继续弹跳。
        // 不打节流日志（这是正常状态，不是异常）。
            return false;
        }

        // ③ 还在滑翔时不换：客户端那条共享标志要等服务端同步落下。
        //    这<b>不是</b>安全阀，而是防「人在滑翔、装备已被换掉」的中间态 ——
        //    但也不能无限等，所以给一个宽限刻数（超过就直接换）。
        if (RESTORE_ONLY_WHEN_NOT_FLYING
                && player.isFallFlying()
                && groundTicks < RESTORE_FLYING_FLAG_GRACE_TICKS)
        {
            return false;
        }

        ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);

        // 玩家自己已经换回原胸甲（或脱了鞘翅）：目标达成，清状态即可。
        if (matchesOriginal(worn))
        {
            resetState("胸甲槽里已经是原来那件胸甲（玩家自己换回了），本次自动切换完成");

            return true;
        }

        if (worn.has(DataComponents.GLIDER) == false)
        {
            resetState("胸甲槽里已经不是鞘翅（玩家手动换了装备），丢弃这次还原");

            return true;
        }

        // 超时：这里同样只统计「站在地上」的刻数，滑翔再久也不耗预算。
        if (activeTicks > MAX_RESTORE_TICKS)
        {
            giveUpRestore(player, gameTime, "落地并按住潜行后等了 " + MAX_RESTORE_TICKS + " 刻仍无法还原"
                    + "（界面一直开着 / 别的功能一直在换甲）");

            return true;
        }

        return doRestore(player, gameMode, minecraft, gameTime);
    }

    /**
     * 真正执行一次还原尝试（账本优先 → 快照补救），两种换回口径共用。
     *
     * <p>调用方负责判定「现在可以换回了吗」（{@link RestorePolicy#GROUND_SETTLE} 的落地刻数 /
     * {@link RestorePolicy#SNEAK_ON_GROUND} 的落地 + Shift），本方法只做动作。</p>
     */
    private static boolean doRestore(LocalPlayer player, MultiPlayerGameMode gameMode, Minecraft minecraft,
            long gameTime)
    {
        // 别的功能的账：等它收尾，绝不在别人的窗口里抢胸甲槽。
        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST)
                && ArmorSlotSwap.isActive(EquipmentSlot.CHEST, owner()) == false)
        {
            blocked("restoreForeignLedger", "还原",
                    "胸甲槽的账属于 {}（优先级 {}），等它收尾后再还原胸甲",
                    ArmorSlotSwap.ownerOf(EquipmentSlot.CHEST),
                    ArmorSlotSwap.priorityOfSlot(EquipmentSlot.CHEST));

            return false;
        }

        // 2026-10-19：不再自己判 {@code screen != null} —— 交给 {@code canClick}。
        // 后者已经按「界面是否真的占着容器」判断：背包 / 聊天 / ESC 菜单允许，
        // 箱子等容器界面禁止。这里再判一次会导致「换上能成、换回不成」。
        if (ArmorSlotSwap.canClick(player) == false)
        {
            return false;
        }

        boolean ok;

        // ---- 2026-10-19：主路径是「按快照还原」，不再依赖账本 ----
        //
        // 用户口径：自动换鞘翅只做「空中按空格换上」与「落地按快照换回」两件事，
        // 中间不占账本。所以换上时已经 forget 了账，落地这里直接走快照还原。
        //
        // （账本分支保留着：万一某个旧版本留下的账还在、或者快照补救过程中又建了新账，
        //   仍然能把它收掉。但它不再是主路径。）
        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST, owner()))
        {
            int buffer = ArmorSlotSwap.bufferSlotOf(EquipmentSlot.CHEST);

            ArmorSlotSwap.markFlightCritical(EquipmentSlot.CHEST, owner(), false);

            ok = ArmorSlotSwap.release(player, gameMode, EquipmentSlot.CHEST, owner());

            if (ok)
            {
                XtweakLog.tagged(logTag(), "gameTime={} [还原] 按账本换回原胸甲 {}：鞘翅落在第 {} 格"
                                + "（第 {} 次尝试）",
                        gameTime, itemId(originalChest), buffer + 1, restoreAttempts + 1);

                resetState(null);

                return true;
            }

            if (ArmorSlotSwap.isRestoreCoolingDown(EquipmentSlot.CHEST))
            {
                return false;
            }
        }

        // 快照还原（主路径）：按物品快照在背包里找原胸甲，脱掉鞘翅、把原胸甲穿回。
        ok = restoreFromSnapshot(player, gameMode);

        if (ok)
        {
            XtweakLog.tagged(logTag(), "gameTime={} [还原] 按快照换回原胸甲 {}（胸甲槽现在是 {}）",
                    gameTime, itemId(originalChest), itemId(player.getItemBySlot(EquipmentSlot.CHEST)));

            resetState(null);

            return true;
        }

        ++restoreAttempts;

        if (restoreAttempts >= MAX_RESTORE_ATTEMPTS)
        {
            giveUpRestore(player, gameTime, "按快照还原连续失败 " + restoreAttempts + " 次");

            return true;
        }

        XtweakLog.debug(logTag(), "还原", "按快照还原第 {} 次没成功，下一 tick 重试", restoreAttempts);

        return true;
    }

    /** 快照还原：按物品快照在背包里找原胸甲，把它换回胸甲槽（不依赖账本）。 */
    private static boolean restoreFromSnapshot(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        // 胸甲槽被别的功能占着（例如无限鞘翅耐久正在换甲）⇒ 等它收尾，别抢。
        // 注意这里的判据是「有账且不是自己的」，自己的账在上面那个分支已经处理过了。
        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST))
        {
            return false;
        }

        int hotbar = findOriginal(player, true);
        int main = hotbar >= 0 ? -1 : findOriginal(player, false);

        if (hotbar < 0 && main < 0)
        {
            return false;
        }

        if (hotbar >= 0)
        {
            return ArmorSlotSwap.equipFromHotbar(player, gameMode, EquipmentSlot.CHEST, hotbar, owner());
        }

        if (ArmorSlotSwap.prepare(player, gameMode, EquipmentSlot.CHEST, originalChest.getItem(), owner()) == false)
        {
            return false;
        }

        boolean ok = ArmorSlotSwap.equip(player, gameMode, EquipmentSlot.CHEST);

        // 快照补救不欠还原：换上了就把账收掉（鞘翅会落在缓冲格，日志里会写清格号）。
        if (ok)
        {
            ArmorSlotSwap.forget(EquipmentSlot.CHEST, owner());
        }

        return ok;
    }

    /**
     * 放弃本次还原：打一条<b>能直接照着修</b>的日志，然后清账（不再自动点击）。
     *
     * <p>物品一件都不会丢：胸甲槽里是鞘翅，原胸甲要么在账本缓冲格、要么在背包某个格子。
     * 「保证不会把玩家的胸甲永久留在错误状态」的落地形式 = 不留下任何还会乱点背包的账本，
     * 并把「现在身上是什么 / 缓冲格是什么 / 原胸甲还找不找得到」一次写清楚。</p>
     */
    private static void giveUpRestore(LocalPlayer player, long gameTime, String reason)
    {
        int buffer = ArmorSlotSwap.bufferSlotOf(EquipmentSlot.CHEST);
        ItemStack buffered = buffer >= 0 ? player.getInventory().getItem(buffer) : ItemStack.EMPTY;
        boolean found = findOriginal(player, true) >= 0 || findOriginal(player, false) >= 0;

        XtweakLog.tagged(logTag(), "gameTime={} [还原失败] {}：连续 {} 次没能换回原胸甲 {}。"
                        + "当前胸甲槽={}；账本缓冲格={}；背包里还能找到原胸甲={}。已清掉账本（不再自动点击），"
                        + "请手动把胸甲换回（物品都在背包里，不会丢）",
                gameTime, reason, restoreAttempts, itemId(originalChest), itemId(player.getItemBySlot(
                        EquipmentSlot.CHEST)),
                buffer < 0 ? "无" : (buffer + 1) + " 格=" + itemId(buffered),
                found ? "能" : "不能");

        ArmorSlotSwap.forget(EquipmentSlot.CHEST, owner());
        resetState(null);
    }

    // ==================================================================
    // 查找
    // ==================================================================

    /** 背包里的鞘翅（0~8 或 9~35）。 */
    private static int findElytra(LocalPlayer player, boolean hotbarOnly)
    {
        int start = hotbarOnly ? 0 : 9;
        int end = hotbarOnly ? 9 : 36;

        for (int i = start; i < end; ++i)
        {
            if (ArmorSlotSwap.isBufferOfOther(EquipmentSlot.CHEST, i))
            {
                continue;
            }

            if (isUsableElytra(player, player.getInventory().getItem(i)))
            {
                return i;
            }
        }

        return -1;
    }

    /** 能不能当这次起飞用的鞘翅：带滑翔组件、能穿胸甲槽、且不是「下一次伤害就碎」。 */
    private static boolean isUsableElytra(LocalPlayer player, ItemStack stack)
    {
        return stack.isEmpty() == false
                && stack.has(DataComponents.GLIDER)
                && player.isEquippableInSlot(stack, EquipmentSlot.CHEST)
                && stack.nextDamageWillBreak() == false;
    }

    /** 找「原来那件胸甲」：先看当时落脚的快捷栏格，再扫全背包。 */
    private static int findOriginal(LocalPlayer player, boolean hotbarOnly)
    {
        int start = hotbarOnly ? 0 : 9;
        int end = hotbarOnly ? 9 : 36;

        if (hotbarOnly && chestHome >= 0 && chestHome <= 8 && matchesOriginal(
                player.getInventory().getItem(chestHome)))
        {
            return chestHome;
        }

        for (int i = start; i < end; ++i)
        {
            if (matchesOriginal(player.getInventory().getItem(i)))
            {
                return i;
            }
        }

        return -1;
    }

    /** 这件物品是不是「原来那件胸甲」（物品 + 组件完全相同，且本身不是滑翔翼）。 */
    private static boolean matchesOriginal(ItemStack stack)
    {
        return originalChest.isEmpty() == false
                && stack.isEmpty() == false
                && stack.has(DataComponents.GLIDER) == false
                && ItemStack.isSameItemSameComponents(stack, originalChest);
    }

    // ==================================================================
    // 前置条件（不是「安全阀」）
    // ==================================================================

    /**
     * @return 这一刻不能换成鞘翅的原因（中文，同时用作日志节流键）；{@code null} = 可以换
     *
     * <p><b>2026-10-19（用户口径）：删除全部「安全阀」类判定</b> —— 血量 ≤ 3 颗心、
     * 刚挨打（{@code hurtTime > 0}）、8 格内有敌对生物，这三条已经<b>全部移除</b>。</p>
     *
     * <p>用户的原话是「我们不需要这些安全阀」。回想它们解决的是「换甲时被人打死」这类
     * 顾虑，但那属于玩家自己的战斗判断，不是模组该替他决定的事；
     * 而且它们有实际副作用：贴地弹跳时旁边常有怪、被打一下就无法起飞，
     * 表现出来就是「功能有时不工作」。删掉之后判定变得可预测。</p>
     *
     * <p>这里剩下的几条<b>不是</b>「安全阀」，而是<b>物理前置条件</b> ——
     * 这些状态下原版 {@code tryToStartFallFlying()} 本来就不可能成功
     *（水里 / 岩浆里滑翔不成立、骑乘中不能滑翔、创造飞行不需要鞘翅、
     * 漂浮效果会覆盖滑翔、梯子上原版走攀爬分支），
     * 提前判掉只是省一次必然失败的点击，不影响「空中按跳就换」的语义。</p>
     */
    private static String unsafeReason(LocalPlayer player)
    {
        if (player.isInWater())
        {
            return "在水里";
        }

        if (player.isInLava())
        {
            return "在岩浆里";
        }

        if (player.onClimbable())
        {
            return "在梯子 / 藤蔓上";
        }

        if (player.isPassenger())
        {
            return "在骑乘";
        }

        if (player.getAbilities().flying)
        {
            return "在创造飞行";
        }

        if (player.hasEffect(MobEffects.LEVITATION))
        {
            return "身上有漂浮效果";
        }

        return null;
    }

    // ==================================================================
    // 状态 / 日志小工具
    // ==================================================================

    /** 清掉状态（不发任何点击）。 */
    private static void resetState(String reason)
    {
        if (reason != null)
        {
            XtweakLog.tagged(logTag(), "[收尾] {}", reason);
        }

        // 本功能自己的账：清状态时一律丢掉（不点击）。物品都在背包里，
        // 最坏情况是「原胸甲停在缓冲格」，日志里会给出具体格号。
        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST, owner()))
        {
            ArmorSlotSwap.forget(EquipmentSlot.CHEST, owner());
        }

        active = false;
        originalChest = ItemStack.EMPTY;
        chestHome = -1;
        activeTicks = 0;
        groundTicks = 0;
        descentTicks = 0;
        cooldown = 0;
        restoreAttempts = 0;
        snapshotFallback = false;

        // ---- 2026-10-19 ④：跳跃判定的基准点必须一起清 ----
        //
        // 【用户实测的现象】「只有第一次能正常按两次跳跃 + 滑翔；落地复原之后，
        // 再跳起来就会直接换鞘翅；开关一次功能又能好一次，然后就又坏了。」
        //
        // 【根因（两层）】
        //
        // <b>第一层：还原分支 return 掉了跳跃采样。</b>
        // 还原发生在 {@link #tick()} 的 `if (active) { handleRestore(...); return; }` 分支里，
        // 那个 `return` 让本 tick 的「跳跃按下沿采样」整段跳过 —— 于是滑翔与还原期间
        // 按键怎么变都没人记。
        //
        // <b>第二层（真正让「跳起就换」的部分）：重置 {@code lastJumpDown} 会伪造按下沿。</b>
        // 早先这里（以及 `mode == null` 分支）把 {@code lastJumpDown} 置为 false。
        // 若玩家在落地那一刻<b>仍按着跳跃键</b>（弹跳/连跳时很常见，也可能刚被重置成
        // 假 false 的下一刻就按了），下一 tick 会算出
        // {@code jumpDown == true && lastJumpDown == false} ⇒ <b>凭空出现一个「按下沿」</b>；
        // 而那时 {@code lastGroundJumpTick} 又被重置成 -1，第二道门「距起跳够久」
        // 发现基准点不存在就<b>直接放行</b> —— 两道门同时失守，于是「跳起就换鞘翅」。
        //
        // 【修法】
        //   ① 这里<b>不</b>碰 {@code lastJumpDown}：它是「按键当前状态的记忆」，
        //      必须交给 {@link #tick()} 每刻如实更新，重置它只会造出假边沿；
        //   ② {@code lastGroundJumpTick = -1} 保留（确实要重新开始计基准），
        //      但判定侧改成「基准点不存在 ⇒ 不放行」，见 {@link #tick()}。
        lastGroundJumpTick = -1L;
    }

    /** 早退原因：同一条原因只记一次（避免每 tick 刷屏）。 */
    private static void blocked(String key, String step, String message, Object... args)
    {
        XtweakLog.once(logTag() + "." + key, logTag(), step, message, args);
    }

    private static String itemId(ItemStack stack)
    {
        return stack == null || stack.isEmpty() ? "air" : stack.getItem().toString();
    }
}
