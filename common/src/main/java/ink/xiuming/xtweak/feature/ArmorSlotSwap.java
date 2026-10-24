package ink.xiuming.xtweak.feature;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;


/**
 * <b>换甲</b>（盔甲槽 ↔ 快捷栏缓冲槽）的容器点击原语 —— ③ 无限鞘翅耐久与 ④ 猪灵防仇恨共用。
 *
 * <h2>1. 为什么必须走容器点击</h2>
 *
 * <p>胸甲槽在 1.21.11 里已经不是 {@code Inventory} 的普通槽位，而是
 * {@code EntityEquipment}（{@code Inventory.getItem(36..39)} 只是转发过去，javap 实测
 * {@code Inventory.getItem} 在 {@code index >= items.size()} 时查
 * {@code EQUIPMENT_SLOT_MAPPING}）。客户端唯一合法的「改装备槽」本地 API 就是原版背包界面
 * 自己用的那条路：{@code MultiPlayerGameMode.handleInventoryMouseClick(...)}。</p>
 *
 * <p>javap 实测（1.21.11 官方映射，证据见报告）：</p>
 * <ul>
 *   <li>{@code handleInventoryMouseClick(int, int, int, ClickType, Player)} 在
 *       <b>偏移 117</b> 就先调了 {@code AbstractContainerMenu.clicked(...)} —— 也就是
 *       <b>客户端先本地预测执行</b>，再把「变动的槽位 + HashedStack」打成
 *       {@code ServerboundContainerClickPacket} 发出去。所以本类的每一次点击
 *       <b>调用返回后立刻</b>就能读到结果（{@code player.getItemBySlot(...)} 已是新值）。</li>
 *   <li>{@code AbstractContainerMenu.clicked} 的 {@code ClickType.SWAP} 分支（偏移 1073 起）：
 *       要求 {@code button} 在 0~8（快捷栏）或 40（副手），然后
 *       {@code if (slot.mayPickup(player) && slot.mayPlace(bufferStack))} 才真的把
 *       {@code 装备槽} 与 {@code 快捷栏[button]} 对调。装备槽的 {@code mayPlace} 是
 *       {@code LivingEntity.isEquippableInSlot(stack, slot)}（{@code ArmorSlot.mayPlace} 原文），
 *       所以「把一个剑换进胸甲槽」会被原版直接拒绝 —— 换上去的东西必须是能穿在该槽的装备。
 *       {@code ArmorSlot.mayPickup} 还会被 {@code PREVENT_ARMOR_CHANGE}（绑定诅咒）拦下。</li>
 *   <li>{@code InventoryMenu} 的槽位号（javap {@code -constants}）：
 *       {@code ARMOR_SLOT_START = 5}，头盔 5 / 胸甲 6 / 护腿 7 / 靴子 8；
 *       快捷栏按钮就是 {@code Inventory} 的 0~8；主背包的菜单槽号就是 {@code Inventory} 的 9~35。</li>
 * </ul>
 *
 * <h2>2. 换甲搬运：主路径 = 背包内直传（光标 PICKUP，不经过快捷栏）</h2>
 *
 * <p><b>2026-10-19 重写搬运层</b>（用户要求「切换物品能否在背包内执行，不然鞘翅 / 胸甲一直在
 * 快捷栏切来切去还是挺烦的」）。SWAP 只能对「装备槽 ↔ 快捷栏某一格」生效，够不到主背包；
 * 旧实现只能先把主背包里的装备 SWAP 进快捷栏缓冲格，于是每次换甲都会往快捷栏塞一件、再塞回来。
 * 现在改用原版背包界面的「左键拾起 → 左键放下」：</p>
 *
 * <pre>
 * ① PICKUP(装备槽)        身上的装备 → 光标（装备槽变空）
 * ② PICKUP(主背包目标格)   光标 ↔ 那一格互换：目标装备进光标，换下来的装备落到那一格
 * ③ PICKUP(装备槽)        目标装备穿上身，光标变空
 * </pre>
 *
 * <p>三步只碰<b>装备槽和主背包格</b>，快捷栏 0~8 一个索引都不碰；装备槽原本空着时省略 ①，
 * 两步就够。目标 / 原装备本来就在快捷栏（0~8）时，先把那一格 SWAP 进一个空的主背包格，
 * 再走同样的三步 —— 这样「换下来的那件」也落在主背包，不会在快捷栏里来回跳。
 * 反向（换回原装备）是同一套动作，只是 ② 里那一格装的是原装备。</p>
 *
 * <p><b>安全阀</b>：每一步之后都读 {@code containerMenu.getCarried()} 与两个槽位的实际内容，
 * 与预期不符就立刻用 {@link #normalizeCursor} 把光标复位（放回装备槽）并放弃这一次搬运 ——
 * 宁可回退，也绝不让玩家的光标停在「悬挂」状态。光标路径不可用时（有主背包空格缺失、
 * 玩家背包被外力改动、或某一步被服务端回滚）<b>回退到旧的快捷栏 SWAP 路径</b>
 * （{@link #equipFromHotbar} / {@link #hotbarSwapEquip} / {@link #restoreChest} 里的老分支）。</p>
 *
 * <h2>2.1 旧机制（保留为回退路径）</h2>
 *
 * <p>SWAP 只能对「装备槽 ↔ 快捷栏某一格」生效，够不到主背包。所以主背包里的装备要先做一次
 * {@code SWAP(主背包槽, 快捷栏槽)}（与 {@link FarmHotbarSupply} 的背包换出同一种点击），
 * 把那件装备挪进缓冲槽。完整流程（{@code B} = 缓冲快捷栏格，{@code M} = 装备原本所在的主背包格）：</p>
 *
 * <pre>
 * prepare:  SWAP(M, B)      目标装备 M → B（B 里原来的东西落到 M）
 * equip:    SWAP(装备槽, B)  目标装备 B → 装备槽（换下来的原装备落到 B）
 * unequip:  SWAP(装备槽, B)  对调回来
 * release:  先 unequip，再 SWAP(M, B) 把目标装备放回 M
 * </pre>
 *
 * <p>目标装备本来就在快捷栏里时 {@code prepare} 一个点击都不发（{@code sourceMain = -1}）；
 * 本来就已经穿在身上时 {@code equip} 一个点击都不发。</p>
 *
 * <p><b>2026-10-17 D-4：一次点击</b> —— 目标装备本来就在快捷栏时走
 * {@link #equipFromHotbar}：直接 {@code SWAP(装备槽, 快捷栏索引)}，<b>一个包</b>完成，
 * 不需要缓冲格、也没有「第一步成功第二步被拒」的中间态。无限鞘翅耐久优先走这条；
 * 只有备用胸甲在主背包里时才退回上面那套两步（javap 实测 {@code doClick} 的 SWAP 分支：
 * {@code button} 恒为快捷栏索引 0~8，取 {@code Inventory.getItem(button)} 与被点槽位对调，
 * 与被点槽位属于哪个容器无关）。</p>
 *
 * <h2>3. 账本（每个装备槽最多一笔）</h2>
 *
 * <p>记下 {@code (装备槽, 目标物品, 目标当前所在格, 原装备快照)}。收尾 {@link #release}
 * 一定先把原装备换回装备槽，<b>净效果 = 背包复原</b>（换下来的目标装备落在原装备那一格）。
 * 服务端拒绝（HashedStack 不匹配 → 回滚）时点击的本地预测会被服务端的同步包覆盖，
 * 调用方在下一 tick 用 {@link #isEquipped} 复查即可发现。</p>
 *
 * <p><b>纯客户端</b>：只用原版客户端 API，不发任何自定义包。所有点击都门控在
 * {@link #canClick}：没有界面打开（{@code Minecraft.screen == null}）、当前容器就是
 * {@code InventoryMenu}（containerId 0）、并且 {@link FarmHotbarSupply} 没有未收尾的记账。</p>
 *
 * <p><b>边界</b>：一笔账最长只能活一整轮（几刻到几十刻）。玩家中途死亡 / 换维度 / 关功能时
 * 只清账不做点击（{@link #forgetAll}）—— 物品不会丢，最坏情况是「目标装备停在主背包某一格」。</p>
 *
 * <h2>4. D-5（2026-10-17）：账本<b>按功能归属</b>（真凶：跨功能抢账）</h2>
 *
 * <p>用户实测日志的形状是「<b>+0 刻胸甲槽已经是备用甲（本地预测成功），+1 刻又被改回鞘翅</b>」，
 * 而且每一轮都这样、DAMAGE 一直涨。对照源码后定位到<b>不是服务端拒绝</b>，而是
 * {@link PiglinGoldArmor} 的每刻检查在同一 tick 里把鞘翅耐久的账<b>收掉了</b>：</p>
 *
 * <pre>
 * 历史故障（2026-10-23 重构前，相关的三个旧类已删除）：
 * Minecraft.tick() TAIL（MinecraftTickMixin，顺序固定）：
 *   1) 旧「无限耐久」类.onClientTick()   → equip() 发 SWAP，本地预测胸甲槽=备用甲，打「+0 刻」
 *   2) PiglinGoldArmor.onClientTick()    → 没有猪灵在范围（滑翔时必然）→ restore()
 *                                        → 遍历 SLOTS = {HEAD, CHEST, LEGS, FEET}
 *                                        → CHEST 上有账（是鞘翅耐久建的）→ release(CHEST)
 *                                        → unequip() 再发一次 SWAP，把鞘翅换回来 + 删账
 * 下一 tick：胸甲槽=elytra（「+1 刻」）、服务端从未看见过「没穿鞘翅」、
 *           ARMORED 窗口结束时 unequip 发现账已不存在 → 「换回鞘翅的点击没有生效」
 * </pre>
 *
 * <p>所以 {@code ArmorSlotSwap} 的账本现在带 <b>owner</b>：{@link #prepare} / {@link #equipFromHotbar}
 * 记账时必须说明是哪个功能，{@link #release} / {@link #forget} / {@link #isActive} / {@link #hasAny}
 * 也只认自己的账。<b>别的功能的账，宁可拒绝也不许碰</b> —— 这正是「一次点击明明发出去了、
 * 下一刻却被还原」的根因。</p>
 *
 * <h2>5. D-5：包层仪表（哪一层拒的一眼看出来）</h2>
 *
 * <p>每次点击前打印 {@code containerId} / {@code stateId} / 光标内容；点击后约 300ms 内把收到的
 * {@code ClientboundContainerSetContentPacket}（整份重推）与 {@code ClientboundContainerSetSlotPacket}
 * （单槽更新）逐条打成 {@code [包]} 日志，并给出一行汇总。<b>判读</b>：</p>
 * <ul>
 *   <li>整份重推 = 服务端 {@code handleContainerClick} 里 {@code packet.stateId() != menu.getStateId()}
 *       （javap 实测：<b>不拒绝</b>点击，只额外推一份全量）；</li>
 *   <li>单槽更新且内容是「旧的东西」= 服务端的 {@code doClick} 没改成 ⇒ 服务端背包与客户端预测不一致；</li>
 *   <li>两个都没有 = 服务端没回任何东西（注意：containerId 不符 / 槽位非法都会<b>静默 return</b>）。</li>
 * </ul>
 *
 * <h2>6. 2026-10-17 ②：owner 优先级 + 「欠还原」的账不可抢占</h2>
 *
 * <p><b>根因</b>：自动切换鞘翅在「换上鞘翅成功」后立刻 {@code forget} 把胸甲槽让给无限鞘翅耐久。
 * 账本一丢，<b>缓冲格里那件「玩家原本的胸甲」就只剩一个物品快照</b>，落地只能按
 * 「物品 + 组件完全相同」去背包里找回来 —— 玩家中途动过背包 / 耐久功能把同一件胸甲挪去当备用甲 /
 * 服务端回滚，都会让还原失败。用户实测「换回原胸甲有概率失败」就是这条路径。</p>
 *
 * <p><b>修法</b>：自动切换<b>整段滑翔都持有这笔账</b>（{@link #markRestoreDebt} 标上还原债），
 * 落地直接用 {@link #release} 收尾 —— 缓冲格里就是原胸甲，一次 SWAP 就能确定性换回。
 * 两个功能同时打开时的冲突不再靠「谁先动手」，而是靠下面这套<b>写在代码里的仲裁规则</b>：</p>
 *
 * <ol>
 *   <li>每笔账带 owner 优先级：自动切换（100，飞行关键）&gt; 无限鞘翅耐久（50）&gt;
 *       猪灵换金装（10）&gt; 未知（0），见 {@link #priorityOf}；</li>
 *   
 *   <li><b>{@link Entry#flightCritical}（飞行关键）</b>：账上的目标装备是当前维持滑翔的那件鞘翅，
 *       空中抢占 = 把鞘翅换下来 = 把人留在半空往下掉。所以空中一律不可抢占；
 *       只有 owning 功能在<b>落地</b>开始还原时才把它降下来；</li>
 *   <li>其余情况按数值优先级：高优先级可以调 {@link #preempt} 把低优先级的账
 *       <b>先还原、再收掉</b>（绝不直接删账），然后自己用这个槽；低优先级看到高优先级的账则让位。
 *       例：玩家在空中按跳时，自动切换可以把耐久的一次换甲窗口收尾（耐久会把鞘翅换回身上、
 *       自己的状态机看到「账本在窗口内不见了」就安全放弃这一轮）。</li>
 *   <li><b>反向（耐久抢占正在滑翔的自动切换账）在物理上不可行</b>：收掉自动切换的账会先把
 *       玩家的原胸甲换回身上、把鞘翅塞进快捷栏，人立刻停止滑翔；耐久那一轮也无法保证重新起飞。
 *       所以自动切换持账期间耐久<b>让位</b>（每刻一条节流日志），落地还原、账本清掉后自动恢复。
 *       这条已在旧「无限耐久」类的「让位」日志与交付报告里明确写出。
 *       （2026-10-23 重构后，两个鞘翅功能已改为各留一道单向护栏：
 *        {@code ElytraAutoSwitchSimple} 与 {@code ElytraDurabilityCycle}，
 *        不再共用这套账本仲裁。）</li>
 * </ol>
 */
public final class ArmorSlotSwap
{
    /** 原版背包界面的容器 id（{@code InventoryMenu.CONTAINER_ID = 0}，javap 实测）。 */
    public static final int INVENTORY_MENU_ID = InventoryMenu.CONTAINER_ID;

    /** 账本归属：③ 无限鞘翅耐久。 */
    public static final String OWNER_ELYTRA_DURABILITY = "elytraDurability";

    /** 账本归属：④ 猪灵防仇恨自动换金装。 */
    public static final String OWNER_PIGLIN_GOLD_ARMOR = "piglinGoldArmor";

    /**
     * 账本归属：无限鞘翅耐久的子功能「自动切换鞘翅」（2026-10-17 新增）。
     *
     * <p><b>2026-10-17 ② 修订</b>：它从「换上鞘翅」到「落地还原原胸甲」<b>整段持有这笔账</b>
     * （不再 {@code forget}）—— 缓冲格里就是玩家原来那件胸甲，落地时一次
     * {@link #release} 就能确定性还原，不依赖「按物品身份去背包里找」。
     * 与 {@link #OWNER_ELYTRA_DURABILITY} 的冲突由下面的 owner 优先级 + 还原债规则仲裁
     * （见类注释第 6 节）。</p>
     */
    public static final String OWNER_ELYTRA_AUTO_SWITCH = "elytraDurabilityAutoSwitch";

    /**
     * 账本归属：「鞘翅弹跳」的「蹲下时停止弹跳」子功能自带的自动换鞘翅
     * （2026-10-19 新增）。
     *
     * <p>它与 {@link #OWNER_ELYTRA_AUTO_SWITCH} 的<b>换入动作完全同源</b>（空中按跳 ⇒ 换鞘翅 +
     * 接滑翔），区别只在<b>何时换回</b>：</p>
     *
     * <ul>
     *   <li>{@link #OWNER_ELYTRA_AUTO_SWITCH}：落地站满 3 刻就换回胸甲；</li>
     *   <li>本 owner：<b>落地 + 按下潜行键</b>才换回（那是玩家在说「这次真的落地了」）。</li>
     * </ul>
     *
     * <p>两者不会同时存在（自动切换是「无限鞘翅耐久」的子项，本项是「鞘翅弹跳」的子项，
     * 而这两个父功能互斥），所以本 owner 只按普通优先级参与仲裁。</p>
     */
    public static final String OWNER_ELYTRA_BOUNCE_SWITCH = "elytraBounceSwitch";

    /**
     * owner 优先级：<b>自动切换鞘翅最高</b>（飞行关键，不能因为换甲把人留在半空）。
     *
     * <p>数值越大越优先，只影响「谁能把别人的账收掉」；同优先级之间永不互相抢占。
     * 详见类注释第 6 节。</p>
     */
    public static final int PRIORITY_ELYTRA_AUTO_SWITCH = 100;

    /** owner 优先级：无限鞘翅耐久（地面/滑翔中周期性换甲，可被飞行关键账挡住）。 */
    public static final int PRIORITY_ELYTRA_DURABILITY = 50;

    /**
     * owner 优先级：「鞘翅弹跳」自带的自动换鞘翅（2026-10-19）。
     *
     * <p>与 {@link #PRIORITY_ELYTRA_DURABILITY} 同档：两者都只在「滑翔中」工作，
     * 也都不可能同时存在（父功能互斥），同档意味着谁也不会抢占谁，行为最可预测。</p>
     */
    public static final int PRIORITY_ELYTRA_BOUNCE_SWITCH = 50;

    /** owner 优先级：猪灵防仇恨自动换金装（最低，避免和飞行/耐久抢胸甲槽）。 */
    public static final int PRIORITY_PIGLIN_GOLD_ARMOR = 10;

    /** 未知 owner 的优先级。 */
    public static final int PRIORITY_UNKNOWN = 0;

    /** 包层仪表的观察窗口（毫秒）。1 刻 = 50ms，300ms ≈ 6 刻，足够覆盖「+1~+3 刻」。 */
    private static final long PROBE_WINDOW_MS = 300L;

    /** 每个装备槽最多一笔账。 */
    private static final Map<EquipmentSlot, Entry> ENTRIES = new EnumMap<>(EquipmentSlot.class);

    /**
     * 一笔账最多连续还原失败几次就放弃（2026-10-17 D-3）。
     *
     * <p>旧行为是「一次收尾失败就 {@code ENTRIES.remove}」，于是金装可能永远留在身上
     * 却再也没人记得原装备在哪。现在失败会保留账本、下一刻重试，但也不能无限重试
     * （缓冲格被玩家换成穿不上的东西时会每 tick 点一次），所以给 3 次上限。</p>
     */
    private static final int MAX_RELEASE_FAILURES = 3;

    /**
     * 换回方向的<b>点击重试次数</b>（2026-10-18 ③）。
     *
     * <p>用户要求「换回失败时重试，最多 5 次」—— 这里是换回点击的重试上限；本方法是每 tick
     * 被调用的，所以「一刻一枪、枪与枪之间隔 {@link #RESTORE_RETRY_INTERVAL_TICKS} 刻」
     * 天然就是「间隔 1 刻重试」（见 {@link Entry#restoreCooldown}，用刻计数，绝不在客户端
     * tick 线程上 sleep）。</p>
     */
    private static final int RESTORE_RETRIES = 5;

    /**
     * 换回失败后的重试间隔（刻）。
     *
     * <p><b>保持 1 刻</b>：本方法每 tick 被调用，失败后冷却 1 刻等于「最多每 2 刻发一枪」，
     * 这给服务端留出回包时间，也避免连发容器点击被服务端限流。
     *
     * <p>⚠️ 2026-10-18 曾短暂改成 0，结果是<b>所有换甲功能一起坏</b>：冷却消失后每刻都发枪，
     * 连续失败会瞬间耗光 {@link #RESTORE_RETRIES} 与调用方的重试预算，
     * 猪灵金装 / 自动切换鞘翅都变成「换出去就不换回来」。已回滚。
     *
     * <p>真正需要修的是<b>调用方别把「冷却中返回 false」当成失败</b> ——
     * 它们应当用 {@link #isRestoreCoolingDown(EquipmentSlot)} 区分「没发枪」与「发了没成功」。
     */
    private static final int RESTORE_RETRY_INTERVAL_TICKS = 1;

    // ---- D-5 包层仪表（只用于日志，不参与任何判定） ----

    /** 观察窗口的截止时刻（{@link System#currentTimeMillis()}）；0 = 没在观察。 */
    private static long probeDeadline;

    /** 观察窗口的起点（毫秒），用来算「+Nms」。 */
    private static long probeArmedAt;

    /** 这一枪点的槽位 / 容器 / 点击前的 stateId。 */
    private static int probeMenuSlot = -1;
    private static int probeContainerId = -1;
    private static int probeStateId = -1;

    /** 这一枪属于哪个功能（决定日志标签）。 */
    private static String probeTag = "换甲";

    /** 窗口内收到的包计数。 */
    private static int probeContentCount;
    private static int probeSlotCount;
    private static int probeOtherCount;

    /** 窗口内最后一次看到的「胸甲槽」内容（整份重推或槽位更新里的值）。 */
    private static String probeLastChest = "?";

    private ArmorSlotSwap()
    {
    }

    /** 一笔换甲记账。 */
    private static final class Entry
    {
        final EquipmentSlot slot;
        final int menuSlot;
        final Item target;

        /**
         * 谁开的这笔账（{@link #OWNER_ELYTRA_DURABILITY} / {@link #OWNER_PIGLIN_GOLD_ARMOR}）。
         *
         * <p>D-5 的根因就是没有这个字段：猪灵功能收尾时把「所有槽上有账」都当成自己的，
         * 于是把鞘翅耐久刚换上的胸甲又换回鞘翅。现在只有 owner 相同才准动。</p>
         */
        final String owner;

        /**
         * 目标装备当前所在的 {@link Inventory} 下标（0~35；-1 = 还不知道）。
         *
         * <p><b>2026-10-19 语义变更</b>：以前这里是「专属快捷栏缓冲格」的格号 —— {@code prepare}
         * 必须先把目标从主背包 SWAP 进快捷栏，每次换甲都往快捷栏塞一件、再塞回来，
         * 玩家看到「鞘翅 / 胸甲一直在快捷栏切来切去」。现在换装改走<b>背包内直传</b>
         * （光标 PICKUP，见 {@link #cursorEquipFrom}），不再需要缓冲格：
         * 这里只记「目标装备此刻在哪一格」，{@code equip} / {@code reclick} 按它去直传。
         * 仍然允许是快捷栏下标 0~8 —— 玩家把备用装备放在快捷栏时，直传会先把它换进主背包空格。</p>
         */
        int bufferHotbar = -1;

        /** 目标装备第一次被准备时所在的格（诊断用；搬运已经全部按 {@link #bufferHotbar} 现查）。 */
        int sourceMain = -1;
        ItemStack original = ItemStack.EMPTY;
        boolean equipped;

        /** 连续还原失败的次数（{@link #release} 用，到 {@link #MAX_RELEASE_FAILURES} 就放弃）。 */
        int failures;

        /**
         * 换回方向已经失败了几次（2026-10-18 ③，{@link #restoreChest} 用，成功后清零）。
         *
         * <p>与 {@link #failures} 分开记：{@code failures} 是「整个收尾」的失败计数（到 3 就丢账），
         * 而这里是「这一轮换回点击」的失败计数，用来在日志里说清「第几次没成」，
         * 并在到 {@link #RESTORE_RETRIES} 时触发「放弃还原、把目标装备放回身上」。</p>
         */
        int restoreFailures;

        /** 下一次允许发换回点击还要等几刻（0 = 这一刻就可以点）。 */
        int restoreCooldown;

        /**
         * 这笔账是否<b>欠一次「把玩家原本那件装备还原」</b>（2026-10-17 ②）。
         *
         * <p>只有「自动切换鞘翅」会把它置 true：它的 target 是鞘翅、缓冲格里是玩家原本的胸甲，
         * 账本丢了就没人知道原胸甲在哪（这正是上一版落地还原有概率失败的根因）。
         * 带还原债的账<b>只允许它的 owner 自己收尾</b>，别的功能既不许抢占也不许 {@code forget}。</p>
         */
        boolean restoreDebt;

        /**
         * 这笔账上的目标装备是不是「当前维持飞行的关键」（滑翔翼，2026-10-17 ②）。
         *
         * <p>空中抢占一笔 flightCritical 的账 = 把鞘翅从身上换下来 = 把人留在半空里掉下去。
         * 所以它和 {@link #restoreDebt} 一样是<b>不可抢占</b>的；只在落地还原时由 owner 自己降下来。</p>
         */
        boolean flightCritical;

        Entry(EquipmentSlot slot, int menuSlot, Item target, String owner)
        {
            this.slot = slot;
            this.menuSlot = menuSlot;
            this.target = target;
            this.owner = owner == null ? "unknown" : owner;
        }
    }

    // ==================================================================
    // 槽位映射 / 状态查询
    // ==================================================================

    /**
     * 装备槽 → {@code InventoryMenu} 槽位号（5 头盔 / 6 胸甲 / 7 护腿 / 8 靴子）。
     *
     * @return 非盔甲槽返回 -1
     */
    public static int armorMenuSlot(EquipmentSlot slot)
    {
        if (slot == null)
        {
            return -1;
        }

        return switch (slot)
        {
            case HEAD -> InventoryMenu.ARMOR_SLOT_START;
            case CHEST -> InventoryMenu.ARMOR_SLOT_START + 1;
            case LEGS -> InventoryMenu.ARMOR_SLOT_START + 2;
            case FEET -> InventoryMenu.ARMOR_SLOT_START + 3;
            default -> -1;
        };
    }

    // ------------------------------------------------------------------
    // 原子换装原语（2026-10-23 新增，供 ElytraSwapState 使用）
    // ------------------------------------------------------------------

    /**
     * <b>把胸甲槽与背包某一格一次 SWAP 对调</b>（原子操作）。
     *
     * <h2>为什么必须用 SWAP</h2>
     *
     * <p>旧实现把「穿鞘翅」拆成「先脱胸甲 → 再穿鞘翅」两个包。任何一步失败
     * （服务端回滚 / 状态 id 不匹配）就会停在<b>脱了但没穿上</b>的中间态 ——
     * 正是用户报的「空中按空格有概率把胸甲脱了，不穿鞘翅」。</p>
     *
     * <p>SWAP（{@code ClickType.SWAP}，button = 快捷栏 0~8）在服务端是<b>一次原子结算</b>：
     * 两个槽位内容直接对调。但它只能对「装备槽 ↔ 快捷栏」生效，够不到主背包，
     * 所以主背包里的物品要先搬进快捷栏缓冲格（见 {@link #inventoryMenuSlotOf}）。</p>
     *
     * <p>本方法为了<b>保持原子性</b>，只做「装备槽 ↔ 快捷栏」这一种 SWAP；
     * 目标在主背包时返回 false，由调用方决定是否先搬运（
     * {@code ElytraSwapState} 只在快捷栏/背包直接命中时使用，避免多步中间态）。</p>
     *
     * @param inventoryIndex 背包下标（0~8 = 快捷栏，9~35 = 主背包）
     * @return 是否发出了 SWAP
     */
    public static boolean swapChestWithInventory(LocalPlayer player, int inventoryIndex)
    {
        if (player == null || player.containerMenu == null || net.minecraft.client.Minecraft.getInstance().gameMode == null)
        {
            return false;
        }

        // 只在原版背包容器上操作（槽位号才和 InventoryMenu 常量一致）。
        if (player.containerMenu != player.inventoryMenu)
        {
            return false;
        }

        // 光标必须为空，SWAP 才有确定语义。
        if (player.containerMenu.getCarried().isEmpty() == false)
        {
            return false;
        }

        int menuSlot = inventoryMenuSlotOf(inventoryIndex);

        if (menuSlot < 0)
        {
            return false;
        }

        int chestSlot = armorMenuSlot(EquipmentSlot.CHEST);

        try
        {
            if (inventoryIndex < 9)
            {
                // 快捷栏：一次 SWAP 直接对调（装备槽 ↔ 快捷栏格）。
                net.minecraft.client.Minecraft.getInstance().gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, chestSlot,
                        inventoryIndex, ClickType.SWAP, player);

                return true;
            }

            // 主背包：SWAP 够不到，用 PICKUP 两段（取起 → 放到装备槽）。
            // 这是唯一能触达主背包的原版点击组合。
            net.minecraft.client.Minecraft.getInstance().gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, menuSlot, 0,
                    ClickType.PICKUP, player);
            net.minecraft.client.Minecraft.getInstance().gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, chestSlot, 0,
                    ClickType.PICKUP, player);
            net.minecraft.client.Minecraft.getInstance().gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, menuSlot, 0,
                    ClickType.PICKUP, player);

            return true;
        }
        catch (Throwable e)
        {
            XtweakLog.error("鞘翅自动换装", "换装失败", "SWAP 抛出异常", e);

            return false;
        }
    }

    /**
     * <b>把胸甲槽的东西脱到背包空位</b>（快照为空、或找不到快照物品时用）。
     *
     * @return 是否成功发出点击
     */
    public static boolean unequipChestToInventory(LocalPlayer player)
    {
        if (player == null || player.containerMenu == null || net.minecraft.client.Minecraft.getInstance().gameMode == null)
        {
            return false;
        }

        if (player.containerMenu != player.inventoryMenu)
        {
            return false;
        }

        if (player.getItemBySlot(EquipmentSlot.CHEST).isEmpty())
        {
            // 本来就没穿：视为已完成。
            return true;
        }

        int empty = findEmptyInventorySlot(player);

        if (empty < 0)
        {
            // 背包满了：宁可不脱，也不能把鞘翅弄丢。
            return false;
        }

        return swapChestWithInventory(player, empty);
    }

    /** 这个装备槽上是否有一笔账（= 本模组动过它、还没收尾）。 */
    public static boolean isActive(EquipmentSlot slot)
    {
        return slot != null && ENTRIES.containsKey(slot);
    }

    /** 这一槽上的账是不是<b>指定功能</b>开的（D-5：别的功能的账一律不认）。 */
    public static boolean isActive(EquipmentSlot slot, String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry != null && entry.owner.equals(owner);
    }

    /** 这个槽上的账是哪个功能开的（没有账返回 null）。 */
    public static String ownerOf(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry == null ? null : entry.owner;
    }

    /** 是否有任何一笔账没清。 */
    public static boolean hasAny()
    {
        return ENTRIES.isEmpty() == false;
    }

    /** 是否有<b>指定功能</b>的账没清（D-5：收尾判定只算自己的账）。 */
    public static boolean hasAny(String owner)
    {
        for (Entry entry : ENTRIES.values())
        {
            if (entry.owner.equals(owner))
            {
                return true;
            }
        }

        return false;
    }

    /** 这一槽这笔账里「目标装备此刻所在的背包格」（{@link Inventory} 下标 0~35；没有账 / 不知道时返回 -1）。 */
    public static int bufferSlotOf(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry == null ? -1 : entry.bufferHotbar;
    }

    /**
     * 把这一槽的账本<b>过户</b>给另一个 owner（2026-10-19 新增）。
     *
     * <h2>用途：滑翔同族功能之间的无缝交接</h2>
     *
     * <p>「自动切换鞘翅」换上鞘翅后整段滑翔持有账本；「无限鞘翅耐久」也需要在滑翔中换甲。
     * 如果走 {@link #preempt}（先 {@link #release} 还原再换），玩家会当场停止滑翔 ——
     * 而无限耐久的前提正是「一直在飞」，等于两边都做不成。</p>
     *
     * <p>过户只改 {@code owner} 字段，<b>它的其它一切都保留</b>：</p>
     * <ul>
     *   <li>目标装备（{@code target}，即鞘翅）不变；</li>
     *   <li>原装备快照（{@code original}，玩家本来那件胸甲）不变 ——
     *       这是还原的唯一依据，绝不能丢；</li>
     *   <li>缓冲格 / 来源格（{@code bufferHotbar} / {@code sourceMain}）不变；</li>
     *   <li>{@code restoreDebt} / {@code flightCritical} 也保留 ——
     *       新 owner 同样受「滑翔关键」保护。</li>
     * </ul>
     *
     * <p>过户之后由新 owner 负责最终还原：它换甲时会按快照找原装备，照样能换回玩家那件胸甲。</p>
     *
     * @param expectedHolder 期望的当前 owner（不匹配就拒绝，避免误夺别人的账）
     * @return 是否过户成功
     */
    public static boolean adoptLedger(EquipmentSlot slot, String newOwner, String expectedHolder)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || newOwner == null)
        {
            return false;
        }

        if (expectedHolder != null && entry.owner.equals(expectedHolder) == false)
        {
            return false;
        }

        // 只保留「身份类」信息：装备槽、菜单槽、目标装备、原装备快照、还原债标记。
        // <b>不保留</b> bufferHotbar / sourceMain —— 那是原 owner 为它自己的换甲流程准备的格号，
        // 新 owner 的换甲时机与缓冲格选择完全不同，沿用会点错格子。
        // （还原时走的是按快照查找，本来也不需要格号。）
        Entry adopted = new Entry(entry.slot, entry.menuSlot, entry.target, newOwner);
        adopted.original = entry.original;
        adopted.equipped = entry.equipped;
        adopted.restoreDebt = entry.restoreDebt;
        adopted.flightCritical = entry.flightCritical;

        ENTRIES.put(slot, adopted);

        XtweakLog.tagged("换甲", "[过户] {} 槽的账从 {} 移交给 {}（目标={}，原装备快照={}，格号已清空）",
                slot, entry.owner, newOwner, itemId(entry.target),
                entry.original.isEmpty() ? "无" : itemId(entry.original));

        return true;
    }

    /** 这一槽这笔账的目标物品（没有账时返回 null）。 */
    public static Item targetOf(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry == null ? null : entry.target;
    }

    /** 这一槽这笔账换下来的原装备快照（没有账时返回 {@link ItemStack#EMPTY}）。 */
    public static ItemStack originalOf(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry == null ? ItemStack.EMPTY : entry.original;
    }

    /** 这一槽的目标物品此刻是否真的穿在身上（服务端回滚后的复查口）。 */
    public static boolean isEquipped(LocalPlayer player, EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry != null && player != null && player.getItemBySlot(slot).is(entry.target);
    }

    // ==================================================================
    // owner 优先级 / 还原债（2026-10-17 ②）
    // ==================================================================

    /**
     * owner 的优先级（数值越大越优先）。未知 owner 按 {@link #PRIORITY_UNKNOWN} 处理。
     *
     * <p>顺序：自动切换鞘翅 100 &gt; 无限鞘翅耐久 50 &gt; 猪灵换金装 10 &gt; 未知 0。
     * 这个顺序只用于「能否收掉别人的账」，不做别的判定。</p>
     */
    public static int priorityOf(String owner)
    {
        if (OWNER_ELYTRA_AUTO_SWITCH.equals(owner))
        {
            return PRIORITY_ELYTRA_AUTO_SWITCH;
        }

        if (OWNER_ELYTRA_DURABILITY.equals(owner))
        {
            return PRIORITY_ELYTRA_DURABILITY;
        }

        if (OWNER_ELYTRA_BOUNCE_SWITCH.equals(owner))
        {
            return PRIORITY_ELYTRA_BOUNCE_SWITCH;
        }

        if (OWNER_PIGLIN_GOLD_ARMOR.equals(owner))
        {
            return PRIORITY_PIGLIN_GOLD_ARMOR;
        }

        return PRIORITY_UNKNOWN;
    }

    /** 这一槽上这笔账的 owner 优先级（没有账时返回 {@link #PRIORITY_UNKNOWN}）。 */
    public static int priorityOfSlot(EquipmentSlot slot)
    {
        String owner = ownerOf(slot);

        return owner == null ? PRIORITY_UNKNOWN : priorityOf(owner);
    }

    /** 这一槽的账是否「欠一次还原」（见 {@link Entry#restoreDebt}）。 */
    public static boolean holdsRestoreDebt(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry != null && entry.restoreDebt;
    }

    /**
     * 这一槽的换回是不是正处在「重试冷却」中（<b>本刻不会发枪</b>）。
     *
     * <p>为什么要暴露这个：{@link #restoreChest} 在冷却期间直接返回 {@code false}，
     * 但那个 {@code false} 的语义是「这一刻没动」而<b>不是</b>「换回失败了」。
     * 调用方若把两者混为一谈（每次 {@code false} 记一次失败），重试预算很快会被
     * 「等冷却」的刻数吃光，表现就是「换出去之后不换回来」。
     * 所以调用方应当在拿到 {@code false} 后先问一次这里：</p>
     *
     * <pre>
     * if (ArmorSlotSwap.restoreChest(...) == false) {
     *     if (ArmorSlotSwap.isRestoreCoolingDown(slot)) return;   // 只是没轮到，不算失败
     *     ++failures;                                             // 真的发了枪但没成功
     * }
     * </pre>
     */
    public static boolean isRestoreCoolingDown(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry != null && entry.restoreCooldown > 0;
    }

    /** 这一槽的账上的目标装备是不是「当前维持飞行的关键」（见 {@link Entry#flightCritical}）。 */
    public static boolean isFlightCritical(EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        return entry != null && entry.flightCritical;
    }

    /**
     * 把「这笔账欠一次还原」标记到<b>自己</b>的账上（owner 不匹配时什么都不做）。
     *
     * <p>自动切换鞘翅换上鞘翅后调用：从那以后这笔账只能由本身 {@link #release}。</p>
     */
    public static void markRestoreDebt(EquipmentSlot slot, String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry != null && entry.owner.equals(owner))
        {
            entry.restoreDebt = true;
        }
    }

    /**
     * 标记 / 取消「目标装备是当前维持飞行的关键装备」（owner 不匹配时什么都不做）。
     *
     * <p>自动切换鞘翅换上鞘翅后置 true；落地开始还原前置 false。
     * 为 true 期间，任何别的功能都不能抢占这笔账。</p>
     */
    public static void markFlightCritical(EquipmentSlot slot, String owner, boolean value)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry != null && entry.owner.equals(owner))
        {
            entry.flightCritical = value;
        }
    }

    /**
     * {@code requester} 现在能不能把这一槽的账收掉（按 owner 优先级仲裁）。
     *
     * <pre>
     * 没有账 / 就是自己的账                → true
     * 对方的账欠还原（restoreDebt）        → false（只有它的 owner 能收）
     * 对方的目标是飞行关键（flightCritical）→ false（空中收掉 = 把人留在半空）
     * 自己优先级更高                       → true
     * 否则                                 → false
     * </pre>
     */
    public static boolean canPreempt(EquipmentSlot slot, String requester)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || entry.owner.equals(requester))
        {
            return true;
        }

        // ---- 2026-10-19：滑翔「同族」功能之间<b>互相允许接管</b> ----
        //
        // 背景（用户实测：「无限鞘翅耐久一次都不会换」）：
        // 自动切换鞘翅换上鞘翅后会<b>整段滑翔持有还原债</b>（等落地才把胸甲换回来），
        // 而下面那条「还原债 ⇒ 谁也不许抢」把它锁死 ⇒ 鞘翅耐久整个滑翔期一次都换不了。
        //
        // 为什么同族可以互相接管：两者目的完全一致 ——
        // 「为了滑翔暂时借走胸甲槽，随后一定会把鞘翅换回身上」。
        // 鞘翅耐久换甲后依然会让玩家继续滑翔（它自己就负责换回鞘翅），
        // 也不会破坏自动切换鞘翅「落地还胸甲」的意图：那笔还原债、缓冲格里的原胸甲都没动，
        // 落地时它照样能收尾。
        //
        // 所以同族之间<b>不再比较优先级</b>，直接放行（优先级只用来对外族仲裁）。
        // 仍然禁止：猪灵换金装这类异族功能去抢飞行关键账 —— 空中把鞘翅换下来会把人摔死。
        if (isGlideOwner(requester) && isGlideOwner(entry.owner))
        {
            return true;
        }

        if (entry.restoreDebt || entry.flightCritical)
        {
            return false;
        }

        return priorityOf(requester) > priorityOf(entry.owner);
    }

    /**
     * 这个 owner 是不是「滑翔相关」的功能（无限鞘翅耐久 / 自动切换鞘翅）。
     *
     * <p>它们共享同一条语义：<b>为了滑翔暂时借走胸甲槽，随时会换回鞘翅</b>。
     * 所以彼此之间可以让位，而不会被对方的「还原债」永久挡住。</p>
     */
    private static boolean isGlideOwner(String owner)
    {
        return OWNER_ELYTRA_DURABILITY.equals(owner) || OWNER_ELYTRA_AUTO_SWITCH.equals(owner);
    }

    /**
     * 按 owner 优先级把这一槽<b>别人的</b>账收尾（先还原对方的原装备、再清账），给本功能腾位置。
     *
     * <p>这是「谁优先级高谁先用槽」的唯一入口；它<b>不</b>直接删账：
     * 走 {@link #release}，所以对方的原装备一定会先被换回去（不会丢物品）。
     * 认还原债 / 飞行关键账（{@link #canPreempt} 返回 false）时一个点击都不发。</p>
     *
     * @return 这一槽现在是空的（可以开始自己的换甲）时 true
     */
    public static boolean preempt(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String requester)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || entry.owner.equals(requester))
        {
            return true;
        }

        if (canPreempt(slot, requester) == false)
        {
            XtweakLog.once("armorSlotSwap.preemptRefused." + slot + "." + entry.owner,
                    "换甲", "优先级仲裁",
                    "{} 想接管 {} 槽，但这个槽的账属于 {}（优先级 {}，{}）—— 按 owner 优先级规则不抢",
                    requester, slot, entry.owner, priorityOf(entry.owner),
                    entry.restoreDebt ? "欠一次还原" : (entry.flightCritical ? "飞行关键装备" : "无还原债"));

            return false;
        }

        boolean released = release(player, gameMode, slot, entry.owner);

        XtweakLog.tagged("换甲", "[优先级] {}（优先级 {}）接管 {} 槽：先收尾 {} 的账（优先级 {}）→ {}",
                requester, priorityOf(requester), slot, entry.owner, priorityOf(entry.owner),
                released ? "已还原并清账" : "收尾失败，这一刻不接管");

        return released;
    }

    // ==================================================================
    // 能不能点
    // ==================================================================

    /**
     * 现在允不允许发容器点击。
     *
     * <p>三条门：① 当前打开的容器必须是 {@code InventoryMenu}（containerId 0）；
     * ② 没有「会抢同一个容器」的界面挡着（见 {@link #isScreenBlocking}）；
     * ③ {@link FarmHotbarSupply} 没有未收尾的换槽记账（不抢它那一刻）。</p>
     *
     * <p><b>2026-10-19 放宽（用户需求 A+B）</b>：以前这里是「任何界面打开就一律不点」。
     * 现在改成按<b>界面类型</b>判断：</p>
     *
     * <ul>
     *   <li><b>背包界面</b>（{@code InventoryScreen}）：<b>允许</b>换甲 —— 它用的就是
     *       {@code InventoryMenu}（containerId 0），与服务端认定的容器完全一致；
     *       风险是可能与玩家的手动拖拽抢同一个槽，所以仍要求
     *       {@link #isPlayerInteracting} 为 false（光标上没有东西）。</li>
     *   <li><b>聊天 / ESC 菜单 / 设置 / 模组配置</b>等<b>非容器界面</b>：<b>允许</b> ——
     *       它们都没有替换 {@code containerMenu}，服务端那边仍是背包。</li>
     *   <li><b>箱子 / 熔炉 / 工作台 / 铁砧 / 附魔台 / 末影箱</b>等容器界面：<b>仍然禁止</b> ——
     *       这时 {@code containerMenu.containerId} 不是 0，点击会落到那个容器里，
     *       把装备塞进箱子。</li>
     * </ul>
     *
     * <p>判据统一用 {@code containerMenu.containerId == INVENTORY_MENU_ID}：
     * 它是「服务端认为你在操作哪个容器」的唯一真值，比判断界面类名更可靠。</p>
     */
    public static boolean canClick(LocalPlayer player)
    {
        if (player == null || player.containerMenu == null)
        {
            return false;
        }

        // ---- 2026-10-19 审计修正①：判据从「containerId == 0」改成「就是 inventoryMenu」----
        //
        // containerId == 0 不等于「背包菜单」：<b>创造模式的物品选择菜单
        // {@code ItemPickerMenu} 的 containerId 也是 0</b>（它的构造器调 super(null, 0)），
        // 而它的槽位布局和 InventoryMenu 完全不同 —— 0~44 是创造物品列表、45~53 才是快捷栏，
        // 没有护甲槽也没有主背包槽。
        //
        // 后果（真实会发生）：创造模式开着背包滑翔时，本类的「本地预测」会把 SWAP 打在
        // <b>创造物品列表</b>上，但同一个包发到服务端后服务端按自己的 InventoryMenu 解释同一组索引
        // ⇒ <b>服务端真的把鞘翅换下来了</b>，客户端本地校验却读不到变化、判失败丢账，
        // 玩家看到「滑翔突然断了」而日志什么都没说。典型「以为没换、其实换了」。
        //
        // 直接用「当前菜单对象就是 player.inventoryMenu」当判据，天然排除创造背包、
        // 也排除其它把 containerMenu 换成自定义菜单（同样 containerId 可能撞 0）的模组界面。
        // 注意创造模式的官方旁路（{@code ServerboundSetCreativeModeSlotPacket}）作用的<b>就是</b>
        // inventoryMenu，所以这个判据不会误伤创造模式本身。
        if (player.containerMenu != player.inventoryMenu)
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null)
        {
            return false;
        }

        // 「任意界面」是<b>固定行为</b>（2026-10-19 用户确认可用后去掉了配置项）：
        //   背包 / 聊天 / ESC 菜单 / 设置界面 ⇒ 允许换甲
        //   （这些界面不替换 containerMenu，服务端那边仍是背包容器）；
        //   唯一的例外是「玩家正在拖拽」——光标里有东西时让开这一刻。
        if (isPlayerInteracting(player, minecraft))
        {
            return false;
        }

        // ---- 2026-10-19 审计修正②：让行判据从「账本开着」改成「这一刻真的动过手」----
        //
        // 农商那份账本按设计<b>跨 tick 长期持有</b>（切到种子 / 骨粉后一直留在手上连续用），
        // 所以旧判据 {@code hasOpenLedger()} 的实际语义是「开了自动农商的整段时间里，
        // 换甲功能全部停摆」—— 猪灵金甲不穿、空中按跳不换鞘翅、无限鞘翅耐久的换甲窗口
        // 被一路拖到超时上限。而这条判据原本想表达的只是「别抢它那一刻」。
        //
        // 改成「本刻是否认领」正好对上原意：农商这一刻真要动手就让开，其余 tick 放行。
        return FarmHotbarSupply.claimedThisTick() == false;
    }

    /**
     * 玩家是不是「正在手动操作背包」。
     *
     * <p>判据：界面开着，且光标（{@code containerMenu.getCarried()}）上有东西。
     * 空格光标 = 玩家只是打开界面看，随时可以让模组动手；
     * 光标有东西 = 玩家正在拖拽，这一刻必须让开（否则会抢同一个槽，物品可能错位）。</p>
     *
     * <p>为什么不用「鼠标按键是否按下」：客户端读不到「按键当前是否按住」的可靠状态
     *（{@code Screen} 的鼠标事件是瞬时的），而光标是否为空是菜单上的真实状态。</p>
     */
    private static boolean isPlayerInteracting(LocalPlayer player, Minecraft minecraft)
    {
        if (minecraft.screen == null)
        {
            return false;
        }

        return player.containerMenu.getCarried().isEmpty() == false;
    }

    // ==================================================================
    // 换甲：准备（记账）→ 直传（穿上）→ 还原
    // ==================================================================

    /**
     * 第一步：确定 {@code target} 现在在哪一格并记账（<b>2026-10-19 起一个点击都不发</b>）。
     *
     * <p>真正的搬运在 {@link #equip} 里走 {@link #cursorEquipFrom}（光标 PICKUP，不经过快捷栏）。
     * 这样即使后面某一步失败，也不会留下「物品已经被挪进快捷栏」的半截状态。</p>
     *
     * @param owner 哪个功能在记账（{@link #OWNER_ELYTRA_DURABILITY} / {@link #OWNER_PIGLIN_GOLD_ARMOR}）
     * @return 是否已就绪；{@code false} = 背包里没有这件装备 / 这一槽被别的功能占着
     */
    public static boolean prepare(LocalPlayer player, MultiPlayerGameMode gameMode,
            EquipmentSlot slot, Item target, String owner)
    {
        int menuSlot = armorMenuSlot(slot);

        if (player == null || gameMode == null || target == null || menuSlot < 0)
        {
            return false;
        }

        Entry existing = ENTRIES.get(slot);

        if (existing != null)
        {
            // D-5：别的功能的账绝不碰（真凶就是这里被当成了自己的账）。
            if (existing.owner.equals(owner) == false)
            {
                XtweakLog.once("armorSlotSwap.foreignLedger." + slot.getName() + "." + owner,
                        "换甲", "记账",
                        "{} 槽已经被功能 {} 占用（{} 的换甲还没收尾），{} 这一刻不抢这个槽",
                        slot, existing.owner, existing.target, owner);

                return false;
            }

            if (existing.target == target)
            {
                return true;
            }

            release(player, gameMode, slot, owner);
        }

        // ---- 2026-10-19：不再把目标装备搬进快捷栏缓冲格 ----
        //
        // 旧实现这里一定要先把目标 SWAP 进一个快捷栏格（拿不到空格还会直接失败），
        // 于是每次换甲都会往快捷栏塞一件、再塞回来。现在搬运改到 {@link #cursorEquipFrom}
        // 里用光标 PICKUP 完成，本方法只负责「找到它在哪 + 记账」，一个点击都不发。
        int source = findInventorySlotFor(player, slot, target);

        if (source < 0)
        {
            return false;
        }

        Entry entry = new Entry(slot, menuSlot, target, owner);
        entry.bufferHotbar = source;
        entry.sourceMain = source;
        ENTRIES.put(slot, entry);

        return true;
    }

    /**
     * 第二步：把目标装备穿到装备槽上（<b>主路径 = 背包内直传</b>，失败回退旧的快捷栏 SWAP）。
     *
     * @return 装备槽上是否真的换成功了（调用返回后立刻按本地预测复查）
     */
    public static boolean equip(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || player == null || gameMode == null)
        {
            return false;
        }

        if (player.getItemBySlot(slot).is(entry.target))
        {
            entry.equipped = true;

            return true;
        }

        if (canClick(player) == false)
        {
            return false;
        }

        // 目标装备现在可能在任意一格（prepare 起就不再搬动它了）—— 先定位；
        // 背包被玩家动过（原格已经换了东西）就按物品重新找，绝不按旧格号乱点。
        int source = findInventorySlotFor(player, slot, entry.target);

        if (source < 0)
        {
            XtweakLog.once("armorSlotSwap.bufferLost", "换甲", "换上装备",
                    "背包里已经找不到 {} 了（背包被动过），本次换甲放弃", entry.target);

            return false;
        }

        entry.bufferHotbar = source;
        entry.original = player.getItemBySlot(slot).copy();

        // ---- 主路径：背包内直传（光标 PICKUP，全程不经过快捷栏 0~8）----
        if (cursorEquipFrom(player, gameMode, entry, source))
        {
            entry.equipped = true;

            return true;
        }

        // ---- 回退：旧的热键格 SWAP 路径（光标路径不可用时才会走到这里）----
        if (hotbarSwapEquip(player, gameMode, entry, source))
        {
            entry.equipped = true;

            return true;
        }

        entry.equipped = false;
        XtweakLog.once("armorSlotSwap.equipFailed", "换甲", "换上装备",
                "换甲点击没有生效（目标槽 {} 不接受的物品，或服务端拒绝了这次点击）", slot);

        return false;
    }

    /**
     * 第三步：把原装备换回装备槽（对调回来）。
     *
     * @param owner 调用方功能（只认自己的账，D-5）
     * @return 原装备是否已经回到装备槽（或本来就不在 / 账不是你的）
     */
    public static boolean unequip(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        // ---- 2026-10-19：统一委托给「按快照还原」----
        //
        // 旧实现按 {@code entry.bufferHotbar}（记死的快捷栏格号）做 SWAP 换回，
        // 玩家一动背包就会换错或换不回来。现在两处（这里与 release）都走同一个入口：
        // {@link #restoreChest} —— 它<b>不记任何格号</b>，只记：
        //   ① 目标装备（要换下来的那件）是什么；
        //   ② 原装备的完整快照（物品 id + 除耐久外的组件）。
        // 还原时先把目标装备脱到任意空格，再按快照在背包里找原装备换上去。
        return restoreChest(player, gameMode, slot, owner);
    }

    /**
     * 换回原装备：把身上的目标装备换成背包里那件原装备。<b>带逐步校验 + 重试 + 回滚</b>。
     *
     * <p>2026-10-18 ③ 新增。背景是用户实测的两种坏结果：</p>
     * <ul>
     *   <li><b>盔甲/鞘翅不切换</b>：换回那一枪点了，但本地预测没变（服务端拒绝 / 被权威状态改回），
     *       账本被直接丢掉，于是鞘翅永远停在背包里、身上穿着备用甲；</li>
     *   <li><b>都脱了下来</b>：点击连点两次（第一步成功、第二步失败/被回滚）时，
     *       第二次把「已经换回来的装备」又推进背包，中间态就是「胸甲槽空着」。</li>
     * </ul>
     *
     * <p>本方法的做法（<b>每一步点击后都读一次实际槽位与光标</b>，成功才推进，失败就回滚到安全态）：</p>
     * <ol>
     *   <li>装备槽里已经是原装备 ⇒ 直接成功；</li>
     *   <li>点不了（界面 / 别的容器 / 另一路换槽）⇒ <b>不动账</b>，返回 false 等下一刻；</li>
     *   <li>主路径是 {@link #cursorEquipFrom} 的<b>背包内直传</b>（光标 PICKUP，不经过快捷栏）；
     *       它每步都对光标做校验，失败会复位光标并返回 false；</li>
     *   <li>直传用不了时回退旧的快捷栏 SWAP 路径（{@code dump} → 中转 → SWAP），保留失败计数与冷却
     *       （{@value #RESTORE_RETRIES} 次、每次间隔 {@value #RESTORE_RETRY_INTERVAL_TICKS} 刻）；</li>
     *   <li>重试用尽 ⇒ <b>清掉账本</b>，让调用方（无限鞘翅耐久 / 自动切换）按
     *       「账本不在了」自行收尾 —— 宁可把鞘翅留在身上能继续飞，也不留下一个会乱点背包的账。</li>
     * </ol>
     */
    public static boolean restoreChest(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || player == null || gameMode == null || entry.owner.equals(owner) == false)
        {
            return false;
        }

        // 已经是原装备 / 空的（本来就没换上）：本轮不需要再做任何点击。
        if (player.getItemBySlot(slot).is(entry.target) == false)
        {
            entry.equipped = false;
            entry.restoreFailures = 0;

            return true;
        }

        if (canClick(player) == false)
        {
            XtweakLog.once("armorSlotSwap.restoreNoClick", logTag(owner), "换回",
                    "现在不能发容器点击，{} 槽的换回留到下一刻", slot);

            return false;
        }

        // ---- 一次调用只做一次搬运；两次之间隔 RESTORE_RETRY_INTERVAL_TICKS 刻 ----
        // 本方法是每 tick 被调用的，所以「重试」天然就是一刻一次：
        // 失败 ⇒ 计数 +1、置冷却 ⇒ 下一步的回滚与下一枪都留到后面的 tick。
        if (entry.restoreCooldown > 0)
        {
            --entry.restoreCooldown;

            return false;
        }

        if (canClick(player) == false)
        {
            return false;
        }

        // 每次点击前都重新确认前提：目标装备（金装/鞘翅）确实还穿在该槽上。
        // 它已经不在身上了 ⇒ 说明还原其实已经完成（或玩家自己换了），本轮结束。
        if (player.getItemBySlot(slot).is(entry.target) == false)
        {
            entry.equipped = false;
            entry.restoreFailures = 0;
            entry.restoreCooldown = 0;

            return true;
        }

        // ---- 按<b>物品</b>换回原装备（2026-10-19 用户要求，替代旧的「按记死的格号」）----
        //
        // 旧设计把「原装备落在哪一格」记死（bufferHotbar / sourceMain），玩家一动背包就换不回来。
        // 现在做两件事：
        //   ① 在背包里<b>按快照找那件原装备</b>（排除金装，绝不把它当原装备又穿回去）；
        //   ② <b>背包内直传</b>：光标 PICKUP 把身上的目标装备和背包里那件原装备直接对调 ——
        //      装备槽收到原装备，换下来的目标装备落到原装备那一格，<b>快捷栏一格都不碰</b>。
        // 找不到原装备时同样用光标把目标装备直接脱到主背包空格（装备槽保持空）。
        int originalIndex = entry.original.isEmpty()
                ? -1
                : findSnapshotSlot(player, entry.original, -1);
        boolean originalWearable = originalIndex >= 0
                && player.isEquippableInSlot(player.getInventory().getItem(originalIndex), slot);

        // ---- 主路径：背包内直传（不经过快捷栏 0~8）----
        if (originalWearable)
        {
            if (cursorEquipFrom(player, gameMode, entry, originalIndex))
            {
                // 直传已经把「原装备」穿上身（目标装备落到原装备那一格）。
                // 这里再按快照复核一次：同类型但附魔 / 名字不同的不算还原成功。
                if (matchesSnapshot(player.getItemBySlot(slot), entry.original))
                {
                    entry.equipped = false;
                    entry.restoreFailures = 0;
                    entry.restoreCooldown = 0;

                    XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽换回成功"
                                    + "（背包内直传，未经过快捷栏）：装备槽={}",
                            slot, itemId(player.getItemBySlot(slot)));

                    return true;
                }

                // 直传完成了但快照对不上（理论上不会发生）：不能再走下面的旧路径 ——
                // 那会把刚刚穿好的原装备又脱下来。按失败处理，让下一刻重新找。
                ++entry.restoreFailures;
                entry.restoreCooldown = RESTORE_RETRY_INTERVAL_TICKS;

                return false;
            }
        }
        else if (cursorTakeOffToEmpty(player, gameMode, entry))
        {
            // 没有原装备可还原 ⇒「装备槽空着」就是正确终态（玩家原本就没戴）；
            // 目标装备已经用光标直接放进主背包空格，快捷栏一格没动。
            entry.equipped = false;
            entry.restoreFailures = 0;
            entry.restoreCooldown = 0;

            XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽已脱下 {}（背包内直传，未经过快捷栏）；"
                            + "没有找到可还原的原装备（可能玩家原本就没戴，或已被移出背包）—— 保持空槽",
                    slot, itemId(entry.target));

            return true;
        }

        // ---- 回退：旧路径（经快捷栏 SWAP）----
        // 光标路径的每一步都做过复位，所以到这里时光标一定是空的、物品位置也已还原；
        // 万一连光标都没能复位（极端情况），这一刻什么都不做，宁可下一刻重来。
        if (carried(player).isEmpty() == false)
        {
            return false;
        }

        // 重新现查一次原装备格号（光标路径可能把它从快捷栏挪进过主背包）。
        originalIndex = entry.original.isEmpty() ? -1 : findSnapshotSlot(player, entry.original, -1);
        originalWearable = originalIndex >= 0
                && player.isEquippableInSlot(player.getInventory().getItem(originalIndex), slot);

        // 第 ① 步：把金装脱到一个空格（优先空快捷栏格，其次背包任意空格）
        int dump = findEmptyHotbarSlot(player, slot);

        if (dump < 0)
        {
            dump = findEmptyInventorySlot(player);

            // 背包全满、且还想再搬一件原装备进来 ⇒ 需要两个空位，做不到就放弃这一刻。
            // 但如果原装备不存在（玩家本来就没戴）或原装备就在装备槽里，只要一个位就够。
            if (dump < 0)
            {
                XtweakLog.once("armorSlotSwap.noRoom." + slot.getName(), logTag(owner), "换回",
                        "背包里一个空格都没有：无法把 {} 从 {} 槽上脱下来，保持现状（请腾出一个空位）",
                        itemId(player.getItemBySlot(slot)), slot);

                return false;
            }
        }

        // 脱金装：SWAP(装备槽, 目标格)。若目标格 < 0 说明拿不到格号，已在上面处理。
        int dumpButton = dump < 9 ? dump : -1;

        if (dumpButton < 0)
        {
            // 只能搬到主背包：先把主背包空格的东西 SWAP 到某个快捷栏格再脱 —— 太绕且容易出错，
            // 直接放弃这一刻更好（反正下一刻背包状态可能就变了）。
            XtweakLog.once("armorSlotSwap.noHotbarRoom." + slot.getName(), logTag(owner), "换回",
                    "快捷栏 9 格都占着，无法把 {} 从 {} 槽上脱下来，保持现状（请腾出一个快捷栏格）",
                    itemId(player.getItemBySlot(slot)), slot);

            return false;
        }

        if (click(gameMode, player, entry.menuSlot, dumpButton, owner) == false)
        {
            entry.restoreCooldown = RESTORE_RETRY_INTERVAL_TICKS;

            return false;
        }

        // 第 ① 步校验：金装应该已经落到 dump 那一格、装备槽空出来了
        if (player.getItemBySlot(slot).isEmpty() == false)
        {
            // 没脱下来（服务端拒绝 / stateId 不同步）⇒ 计数、冷却、下一刻再试
            ++entry.restoreFailures;
            entry.restoreCooldown = RESTORE_RETRY_INTERVAL_TICKS;

            if (entry.restoreFailures >= RESTORE_RETRIES)
            {
                XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽连续 {} 次脱不下 {}，"
                                + "放弃还原（保持现状，请手动处理）",
                        slot, entry.restoreFailures, itemId(entry.target));

                ENTRIES.remove(slot);
            }

            return false;
        }

        // ---- 第 ② 步：原装备存在就换回去；不存在（玩家本来没戴 / 被扔了）就保持空槽 ----
        if (originalWearable == false)
        {
            // 没有原装备可还原 ⇒ 「装备槽空着」就是正确终态（玩家原本就没戴）
            entry.equipped = false;
            entry.restoreFailures = 0;
            entry.restoreCooldown = 0;

            XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽已脱下 {}；"
                            + "没有找到可还原的原装备（可能玩家原本就没戴，或已被移出背包）—— 保持空槽",
                    slot, itemId(entry.target));

            return true;
        }

        // 把原装备挪进刚才那个空出来的快捷栏格（如果它不在快捷栏的话），再 SWAP 到装备槽
        int originalMenuSlot = originalIndex < 9
                ? InventoryMenu.USE_ROW_SLOT_START + originalIndex
                : originalIndex;

        if (originalIndex >= 9)
        {
            // 主背包 → 快捷栏（dump 现在空着）
            if (click(gameMode, player, originalMenuSlot, dumpButton, owner) == false)
            {
                entry.restoreCooldown = RESTORE_RETRY_INTERVAL_TICKS;

                return false;
            }

            originalMenuSlot = InventoryMenu.USE_ROW_SLOT_START + dumpButton;
        }

        // SWAP(装备槽, 装着原装备的快捷栏格)
        if (click(gameMode, player, entry.menuSlot,
                originalIndex < 9 ? originalIndex : dumpButton, owner) == false)
        {
            entry.restoreCooldown = RESTORE_RETRY_INTERVAL_TICKS;

            return false;
        }

        // 校验：装备槽里现在应该是原装备。
        // 用<b>快照比对</b>（物品 id + 除耐久外的组件），不是只比类型 ——
        // 同类型但附魔/名字不同的装备不算还原成功（否则会把别的那件当成原装备收工）。
        if (matchesSnapshot(player.getItemBySlot(slot), entry.original))
        {
            entry.equipped = false;
            entry.restoreFailures = 0;
            entry.restoreCooldown = 0;

            XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽换回成功：装备槽={}",
                    slot, itemId(player.getItemBySlot(slot)));

            return true;
        }

        ++entry.restoreFailures;
        entry.restoreCooldown = RESTORE_RETRY_INTERVAL_TICKS;

        if (entry.restoreFailures >= RESTORE_RETRIES)
        {
            XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽连续 {} 次换回没成功"
                            + "（装备槽={}），放弃还原（保持现状）",
                    slot, entry.restoreFailures, itemId(player.getItemBySlot(slot)));

            ENTRIES.remove(slot);
        }

        return false;
    }

    /**
     * 换回彻底失败时，<b>把目标装备放回身上</b>（2026-10-18 ③）。
     *
     * <p>用户要求：「换回失败时……仍失败要把鞘翅放回身上（优先保证能继续飞）」。
     * 情况有两种：</p>
     * <ul>
     *   <li>目标装备还在装备槽里 ⇒ 什么都不做（已经是最安全的状态，能继续滑翔）；</li>
     *   <li>目标装备在背包里、装备槽是别的装备或空 ⇒ 先走<b>背包内直传</b>（光标 PICKUP，
     *       不经过快捷栏），用不了再回退一次 SWAP 换回来。</li>
     * </ul>
     *
     * @return 目标装备此刻是否穿在身上
     */
    public static boolean putTargetBackOn(LocalPlayer player, MultiPlayerGameMode gameMode,
            EquipmentSlot slot, String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || player == null || gameMode == null || entry.owner.equals(owner) == false)
        {
            return false;
        }

        if (player.getItemBySlot(slot).is(entry.target))
        {
            return true;
        }

        if (canClick(player) == false)
        {
            return false;
        }

        // 2026-10-19：改成按<b>物品</b>找目标装备，不再用记死的缓冲格号
        // （玩家一动背包，旧格号就指向了别的东西）。先主背包、再快捷栏。
        int found = findInventorySlotFor(player, slot, entry.target);

        if (found < 0)
        {
            return false;
        }

        // ---- 主路径：背包内直传（不经过快捷栏 0~8）----
        if (cursorEquipFrom(player, gameMode, entry, found))
        {
            return true;
        }

        // ---- 回退：旧路径（经快捷栏 SWAP）----
        // 光标路径失败时已经做过复位；万一光标没复位成功，这一刻什么都不做。
        if (carried(player).isEmpty() == false)
        {
            return false;
        }

        // 重新现查一次位置。
        found = findInventorySlotFor(player, slot, entry.target);

        if (found < 0)
        {
            return false;
        }

        if (found < 9)
        {
            // 已在快捷栏里 ⇒ 直接 SWAP 到装备槽
            try
            {
                gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, entry.menuSlot, found,
                        ClickType.SWAP, player);
            }
            catch (RuntimeException e)
            {
                XtweakLog.once("armorSlotSwap.putBackFailed", logTag(entry.owner), "换回",
                        "把 {} 放回 {} 槽时抛异常，请手动确认: {}", itemId(entry.target), slot, e.toString());

                return false;
            }

            return player.getItemBySlot(slot).is(entry.target);
        }

        // 在主背包里 ⇒ 先挪进一个空快捷栏格，再 SWAP 到装备槽
        int empty = findEmptyHotbarSlot(player, slot);

        if (empty < 0)
        {
            return false;
        }

        try
        {
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, found, empty, ClickType.SWAP, player);
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, entry.menuSlot, empty, ClickType.SWAP, player);
        }
        catch (RuntimeException e)
        {
            XtweakLog.once("armorSlotSwap.putBackFailed", logTag(entry.owner), "换回",
                    "把 {} 放回 {} 槽时抛异常，请手动确认: {}", itemId(entry.target), slot, e.toString());

            return false;
        }

        return player.getItemBySlot(slot).is(entry.target);
    }

    /** 换回后的实际校验：装备槽里必须<b>不再是</b>目标装备（= 原装备回来了）。 */
    private static boolean verifyRestored(LocalPlayer player, EquipmentSlot slot, Entry entry)
    {
        return player.getItemBySlot(slot).is(entry.target) == false;
    }

    /**
     * <b>回滚到安全态</b>：保证装备槽里有一件能穿的装备，绝不留空。
     *
     * <p>两种补救，按优先级：</p>
     * <ol>
     *   <li>装备槽里已经是能穿的装备（原装备、或目标装备）⇒ 什么都不做，返回 true；</li>
     *   <li>装备槽<b>空</b>了，而账本记着「目标 / 原装备现在在哪一格」里有东西 ⇒
     *       立刻把它放回装备槽：目标格在主背包时走<b>背包内直传</b>（光标 PICKUP，两步），
     *       在快捷栏时回退一次 SWAP。</li>
     * </ol>
     *
     * @return 安全态是否达成（装备槽非空）
     */
    private static boolean restoreSafeState(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            Entry entry, int attempt)
    {
        ItemStack worn = player.getItemBySlot(slot);

        if (worn.isEmpty() == false)
        {
            return true;
        }

        ItemStack bufferStack = player.getInventory().getItem(entry.bufferHotbar);

        XtweakLog.tagged(logTag(entry.owner), "gameTime=- [回滚] {} 槽是空的（第 {} 次尝试后），"
                        + "账本格第 {} 格={} —— 立即恢复，绝不裸奔",
                slot, attempt, entry.bufferHotbar + 1, itemId(bufferStack));

        if (bufferStack.isEmpty() || canClick(player) == false)
        {
            return false;
        }

        // ---- 主路径：背包内直传（目标格在主背包 → 两步 PICKUP，不经过快捷栏）----
        if (entry.bufferHotbar >= 9 && cursorPlaceIntoArmor(player, gameMode, entry, entry.bufferHotbar))
        {
            boolean safe = player.getItemBySlot(slot).isEmpty() == false;

            XtweakLog.tagged(logTag(entry.owner), "gameTime=- [回滚] {} 槽回滚{}（背包内直传）：现在装备槽={}",
                    slot, safe ? "成功" : "仍未成功", itemId(player.getItemBySlot(slot)));

            return safe;
        }

        // ---- 回退：目标格在快捷栏时一发 SWAP（老路径）----
        try
        {
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, entry.menuSlot, entry.bufferHotbar,
                    ClickType.SWAP, player);
        }
        catch (RuntimeException e)
        {
            XtweakLog.once("armorSlotSwap.rollbackFailed", logTag(entry.owner), "回滚",
                    "回滚点击抛异常（服务端可能拒绝），请手动检查 {} 槽: {}", slot, e.toString());

            return false;
        }

        boolean safe = player.getItemBySlot(slot).isEmpty() == false;

        XtweakLog.tagged(logTag(entry.owner), "gameTime=- [回滚] {} 槽回滚{}：现在装备槽={}，账本格第 {} 格={}",
                slot, safe ? "成功" : "仍未成功", itemId(player.getItemBySlot(slot)),
                entry.bufferHotbar + 1, itemId(player.getInventory().getItem(entry.bufferHotbar)));

        return safe;
    }

    /**
     * <b>不变量检查</b>（2026-10-18 ③）：任意时刻只要发现
     * 「装备槽为空 且 缓冲格里有东西」⇒ 立即恢复。
     *
     * <p>这就是用户看到的「都脱了下来」那种状态的兜底：不管是 SWAP 连点两次、还是服务端回滚造出来的
     * 中间态，只要还留着账，就一定会被这条检查拉回来。每个客户端 tick 调一次（由
     * {@code ElytraDurabilityGuard} 在每个阶段入口调用），开销只有几次字段读。</p>
     *
     * @return 是否触发过恢复
     */
    public static boolean enforceInvariant(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || player == null || gameMode == null || entry.owner.equals(owner) == false)
        {
            return false;
        }

        if (player.getItemBySlot(slot).isEmpty() == false)
        {
            return false;
        }

        if (player.getInventory().getItem(entry.bufferHotbar).isEmpty())
        {
            return false;
        }

        XtweakLog.tagged(logTag(owner), "gameTime=- [不变量] 检测到 {} 槽为空、缓冲格第 {} 格={} —— "
                        + "判定为换甲中间态，立即恢复",
                slot, entry.bufferHotbar + 1, itemId(player.getInventory().getItem(entry.bufferHotbar)));

        return restoreSafeState(player, gameMode, slot, entry, 0);
    }

    /**
     * 收尾这一槽：先换回原装备，再把目标装备放回它原来的主背包槽，然后清账。
     *
     * <p>如果当前点不了（有界面打开 / 别的容器 / 另一路正在换槽），<b>账会留着</b>并返回
     * {@code false}，等能点的那一刻再收 —— 绝不「账丢了但装备还穿在身上」。
     * <b>2026-10-17 D-3</b>：点击失败（服务端拒绝、缓冲格被换成穿不上的东西）同样保留账本、
     * 下一刻重试，连续 {@value #MAX_RELEASE_FAILURES} 次才放弃并记一条日志；
     * 真收不了时物品仍都在背包里，只是位置可能重排。</p>
     *
     * <p><b>2026-10-18 ③</b>：换回那一步改走 {@link #restoreChest} —— 每一步点击后都校验实际槽位，
     * 失败先回滚到「装备槽非空」的安全态再重试（内部最多 {@value #RESTORE_RETRIES} 次、间隔
     * {@value #RESTORE_RETRY_INTERVAL_TICKS} 刻）；重试用尽才交回这里按老的失败计数处理。</p>
     *
     * <p><b>D-5</b>：只收 {@code owner} 自己的账；别人的账返回 {@code false} 且<b>一个点击都不发</b>。</p>
     *
     * @return 是否完全复原（{@code false} = 有一步没能做、还没来得及做、或者这账不是你的）
     */
    public static boolean release(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null)
        {
            return true;
        }

        if (entry.owner.equals(owner) == false)
        {
            return false;
        }

        if (player == null || gameMode == null)
        {
            ENTRIES.remove(slot);

            return false;
        }

        // 点不了（有界面打开 / 别的容器 / 另一路正在换槽）⇒ 账留着，等能点的那一刻再收，
        // 绝不「把账丢了但装备还穿在身上」。
        if (canClick(player) == false)
        {
            return false;
        }

        // 2026-10-18 ③：不变量先跑一遍 —— 装备槽空 + 缓冲格有东西 ⇒ 先把人救回来再谈别的。
        enforceInvariant(player, gameMode, slot, owner);

        boolean ok = true;

        if (player.getItemBySlot(slot).is(entry.target))
        {
            // ⚠️ 2026-10-19 关键修正：{@code restoreChest} 在「重试冷却」中会直接返回
            // {@code false} 且<b>不发点击</b>。旧代码把它当成「换回失败」直接返回 false，
            // 而每次失败又重置冷却 ⇒ 永远停在「冷却 → 返回 false → 再冷却」的死循环，
            // 表现就是「金头盔换上了就换不回来」「鞘翅切回胸甲后不再动作」。
            //
            // 正确做法：冷却这一刻<b>什么都别做、也别动账本</b>，直接向上返回「还没完成」，
            // 让调用方下一刻再来（账本留着，装备不会被弄丢）。
            if (isRestoreCoolingDown(slot))
            {
                return false;
            }

            ok = restoreChest(player, gameMode, slot, owner);
        }

        // 2026-10-19：原来这里要做「把目标装备（金装/鞘翅）放回背包原格 sourceMain」。
        // 按物品查找的换回完成后，**目标装备已经在背包里某个空格上**（restoreChest 第①步
        // 就是把它脱到空位），不需要、也不应该再按旧格号搬一次 ——
        // 那个格号随时可能被玩家改过，照它搬只会把别人的东西挤掉。
        // 所以这一步现在直接跳过，账本按「还原完成」收掉即可。

        if (ok)
        {
            ENTRIES.remove(slot);

            return true;
        }

        if (player.getItemBySlot(slot).is(entry.target))
        {
            // 2026-10-18 ③：换回彻底失败时，<b>优先保证还能继续飞</b> —— 目标装备（鞘翅）仍在身上，
            // 这是可用的安全态；不要再每刻重复点击（那正是「不切换」的观感来源）。
            XtweakLog.tagged(logTag(owner), "gameTime=- [换回] {} 槽这一轮换回失败，但 {} 仍在身上 —— "
                            + "保持现状（能继续滑翔），账本留着等下一刻重试",
                    slot, itemId(entry.target));
        }

        // 2026-10-17 D-3：一次点击失败不再直接丢账 —— 金装还在身上时丢了账，
        // 就再也没人记得原装备在哪（用户反馈的「换维度后金头盔不换回」另一条路径）。
        entry.failures++;

        if (entry.failures >= MAX_RELEASE_FAILURES)
        {
            ENTRIES.remove(slot);
            XtweakLog.once("armorSlotSwap.releaseGaveUp", "换甲", "收尾换甲",
                    "{} 槽连续 {} 次还原失败（缓冲格被换成了穿不上的东西 / 服务端拒绝点击），"
                            + "已放弃这次还原；物品都在背包里，请手动换回", slot, entry.failures);
        }
        else
        {
            XtweakLog.debug("换甲", "收尾换甲", "{} 槽还原失败第 {} 次，下一刻重试",
                    slot, entry.failures);
        }

        return false;
    }

    /** 收尾所有账（功能关闭 / 玩家离开时用；只收 {@code owner} 自己的）。 */
    public static void releaseAll(LocalPlayer player, MultiPlayerGameMode gameMode, String owner)
    {
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            if (isActive(slot, owner))
            {
                release(player, gameMode, slot, owner);
            }
        }
    }

    /**
     * 丢掉<b>指定功能</b>的所有账、<b>不</b>发任何点击。
     *
     * <p>换世界 / 玩家死亡 / 无法点击时用：物品都在背包里，只是位置可能被重排
     * （目标装备停在缓冲槽、缓冲槽原来的东西停在来源主背包槽）。</p>
     */
    public static void forgetAll(String owner)
    {
        ENTRIES.values().removeIf(entry -> entry.owner.equals(owner));
    }

    /**
     * 丢掉单个槽位的账、<b>不</b>发任何点击（换世界 / 玩家死亡 / 另一个功能接管这一槽时用）。
     *
     * <p>D-5：只丢 {@code owner} 自己的账；别的功能的账一个字节都不动。</p>
     *
     * @return 是否真的丢掉了一笔账
     */
    public static boolean forget(EquipmentSlot slot, String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || entry.owner.equals(owner) == false)
        {
            return false;
        }

        ENTRIES.remove(slot);

        return true;
    }

    // ==================================================================
    // 查找
    // ==================================================================

    /** 快捷栏里有没有这件装备（且这一格没被别的账当缓冲槽）。 */
    private static int findFreeHotbarSlotFor(LocalPlayer player, EquipmentSlot self, Item target)
    {
        for (int i = 0; i < 9; ++i)
        {
            if (isBufferOfOther(self, i))
            {
                continue;
            }

            if (player.getInventory().getItem(i).is(target))
            {
                return i;
            }
        }

        return -1;
    }

    /** 主背包（9~35）里这件装备在哪一格。 */
    private static int findMainInventorySlotFor(LocalPlayer player, EquipmentSlot self, Item target)
    {
        for (int i = 9; i < 36; ++i)
        {
            if (isBufferOfOther(self, i))
            {
                continue;
            }

            ItemStack stack = player.getInventory().getItem(i);

            if (stack.isEmpty() == false && stack.is(target))
            {
                return i;
            }
        }

        return -1;
    }

    /**
     * 在<b>整个背包（快捷栏 0~8 + 主背包 9~35 + 副手）</b>里找「和快照一致的那件原装备」。
     *
     * <p><b>为什么不再按「格号」找</b>（2026-10-19 用户要求简化）：</p>
     *
     * <p>旧设计把「原装备落在哪一格」（{@code bufferHotbar} / {@code sourceMain}）记死，
     * 玩家一旦把那格的物品挪走、或把原装备放进别的格，换回就会失败 ——
     * 表现是「金头盔戴上了脱不下来」。而正常人背包里不会有几十件同槽位装备，
     * 所以<b>按物品找</b>既简单又稳：找到就用，找不到就按「保持现状 + 打日志」处理。</p>
     *
     * <p><b>为什么用快照（物品 + 组件）而不是只比物品类型</b>：
     * 同一种头盔可能有附魔/耐久不同的好几顶，只比类型会穿错那一顶。
     * 快照用 {@link ItemStack#is(Item)} 比类型 + 组件比对，能精确认回原来那一件。</p>
     *
     * @param snapshot 换装时存下的原装备快照（{@code entry.original}）；空快照返回 -1
     * @param exclude  要<b>排除</b>的物品（金装）—— 绝不允许把刚换下来的金装当成原装备又穿回去
     * @return 物品所在的「背包下标」（0~35，可直接用于 {@code Inventory.getItem}）；找不到返回 -1
     */
    private static int findSnapshotSlot(LocalPlayer player, ItemStack snapshot, int excludeSlot)
    {
        if (snapshot == null || snapshot.isEmpty())
        {
            return -1;
        }

        Inventory inventory = player.getInventory();

        // 0~35 整个背包（含快捷栏）。
        //
        // ⚠️ 「排除金装」不是靠"跳过所有金装"实现的：玩家本来就可能戴着金头盔
        // （那时快照本身就是金装，应该能找回来）。真正要防的是
        // 「把<b>刚换上去的那件</b>目标装备当成原装备又穿回去」——
        // 而目标装备此刻<b>正穿在装备槽上</b>，根本不在背包里，所以天然被排除。
        // 再加上组件精确比对（见 matchesSnapshot），不会认错。
        for (int i = 0; i < 36; ++i)
        {
            if (i == excludeSlot)
            {
                continue;
            }

            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty())
            {
                continue;
            }

            if (matchesSnapshot(stack, snapshot))
            {
                return i;
            }
        }

        return -1;
    }

    /**
     * 这一格是不是「和快照同一件东西」（2026-10-19 用户口径定稿）。
     *
     * <h2>判据：物品 id + 除耐久外的所有组件</h2>
     *
     * <ul>
     *   <li><b>物品 id 必须相同</b>（{@link ItemStack#is(Item)}）—— 金色头盔和铁头盔不是同一件；</li>
     *   <li><b>附魔、自定义名、纹饰、染料等全部要比</b> —— 两顶同名同附魔但纹饰不同的头盔能区分开；</li>
     *   <li><b>唯独排除 {@link DataComponents#DAMAGE}（耐久损耗）</b> ——
     *       用户明确要求：耐久会变（穿过一段就会掉），拿它当判据会导致「换出去再换回来时找不到原装备」。
     *       耐久不是身份，是磨损状态。</li>
     * </ul>
     *
     * <p><b>为什么这样就能从一堆同类头盔里认回原来那一顶</b>：
     * 只要附魔/名字/纹饰有一点点不一样就能区分；完全一样的两顶（同附魔、同名字、同纹饰）
     * 在游戏里本来就是**不可区分的等价物**，换哪一顶对玩家都没有差别。</p>
     *
     * <p><b>为什么不再退化成「只比类型」</b>：那会把别的同类装备（例如另一顶金头盔）
     * 当成原装备穿回去 —— 用户明确说过绝不允许。</p>
     */
    private static boolean matchesSnapshot(ItemStack stack, ItemStack snapshot)
    {
        if (stack.isEmpty() || snapshot.isEmpty())
        {
            return false;
        }

        if (stack.is(snapshot.getItem()) == false)
        {
            return false;
        }

        return componentsWithoutDamage(stack).equals(componentsWithoutDamage(snapshot));
    }

    /**
     * 取出「除耐久以外」的全部数据组件，用于装备身份比对。
     *
     * <p>做法：把 {@link DataComponents#DAMAGE} 与 最大耐久 相关项从组件表里剔掉，剩下的
     * （附魔 / 自定义名 / 纹饰 / 药水 / 染料 / 不可破坏标记……）就是这件装备的「身份」。</p>
     *
     * <p>只剔当前版本真实存在的两个「磨损类」组件：{@code DAMAGE}（损耗）与
     * {@code MAX_DAMAGE}（最大耐久，会因「耐久附魔/属性」变化，同样不是身份）。
     * 其余组件一律参与比对，保证「附魔或名字不同就是不同物品」。</p>
     */
    private static Map<DataComponentType<?>, ?> componentsWithoutDamage(ItemStack stack)
    {
        Map<DataComponentType<?>, Object> kept = new HashMap<>();

        for (DataComponentType<?> type : stack.getComponents().keySet())
        {
            if (type == DataComponents.DAMAGE || type == DataComponents.MAX_DAMAGE)
            {
                continue;
            }

            kept.put(type, stack.getComponents().get(type));
        }

        return kept;
    }

    /**
     * 背包（0~35）里第一个空快捷栏格（0~8）；没有返回 -1。
     *
     * <p>换回原装备时需要一个「中转格」：先把身上的金装 SWAP 到空快捷栏格，
     * 再把原装备从中转格换到装备槽。用空快捷栏格而不是随便某格，是为了不覆盖玩家已有的物品。</p>
     */
    private static int findEmptyHotbarSlot(LocalPlayer player, EquipmentSlot self)
    {
        for (int i = 0; i < 9; ++i)
        {
            if (isBufferOfOther(self, i))
            {
                continue;
            }

            if (player.getInventory().getItem(i).isEmpty())
            {
                return i;
            }
        }

        return -1;
    }

    /**
     * 背包里有没有<b>任何一个空格</b>（快捷栏 0~8 或主背包 9~35）。
     *
     * <p>按物品查找的换回需要两个临时格：一个放脱下来的金装、一个把原装备搬到快捷栏中转。
     * 背包全满时做不到，只能保持现状并打日志（绝不把玩家的东西挤掉）。</p>
     */
    private static int findEmptyInventorySlot(LocalPlayer player)
    {
        for (int i = 0; i < 36; ++i)
        {
            if (player.getInventory().getItem(i).isEmpty())
            {
                return i;
            }
        }

        return -1;
    }

    /**
     * 挑一个快捷栏缓冲槽：先找空的、再退而求其次挑任意一格。
     *
     * <p>刻意跳过<b>当前选中槽</b>（那一格是玩家手上的东西，能不碰就不碰）与别的账占着的格。
     * 从第 9 格往前挑，让重排尽量落在快捷栏最后一格。</p>
     */
    private static int pickBufferSlot(LocalPlayer player, EquipmentSlot self)
    {
        int selected = player.getInventory().getSelectedSlot();

        for (int i = 8; i >= 0; --i)
        {
            if (i == selected || isBufferOfOther(self, i))
            {
                continue;
            }

            if (player.getInventory().getItem(i).isEmpty())
            {
                return i;
            }
        }

        for (int i = 8; i >= 0; --i)
        {
            if (i == selected || isBufferOfOther(self, i))
            {
                continue;
            }

            return i;
        }

        return -1;
    }

    /**
     * 一次点击换甲（<b>2026-10-17 D-4 新增</b>）：把<b>已经在快捷栏</b> {@code hotbar} 格里的装备
     * 与装备槽直接对调。
     *
     * <p>SWAP 的 {@code button} 语义（javap 实测 {@code AbstractContainerMenu.doClick} 偏移
     * 1073~1096）：{@code button} 必须是 0~8（快捷栏索引）或 40（副手），
     * 拿到的永远是 {@code Inventory.getItem(button)}，与被点的槽位属于哪个容器无关。
     * 所以「快捷栏第 h 格 ↔ 胸甲槽」是<b>一个</b> {@code SWAP(armorMenuSlot, h)} 点击就能完成的，
     * 不需要先把物品挪进缓冲格。</p>
     *
     * <p>2026-10-19：这里仍然保留「目标本来就在快捷栏」这个入口（调用方已经按快捷栏找到了装备），
     * 但<b>搬运不再直接 SWAP</b>：{@link #equip} 的主路径会先把那一格换进一个空的主背包格，
     * 再用光标 PICKUP 在背包内完成换装 —— 换下来的旧装备因此落在主背包，不会在快捷栏里来回跳。
     * 只有主背包一个空格都没有时，才回退到「SWAP(装备槽, 快捷栏格)」的老一步点击。</p>
     *
     * @param hotbar 快捷栏索引 0~8
     * @param owner  哪个功能在记账
     * @return 装备槽上是否真的换成功了（调用返回后立刻按本地预测复查）
     */
    public static boolean equipFromHotbar(LocalPlayer player, MultiPlayerGameMode gameMode,
            EquipmentSlot slot, int hotbar, String owner)
    {
        int menuSlot = armorMenuSlot(slot);

        if (player == null || gameMode == null || menuSlot < 0 || hotbar < 0 || hotbar > 8)
        {
            return false;
        }

        // 已经有一笔账（上一轮留下的缓冲格）就不要覆盖它 —— 调用方应优先走 equip()
        if (ENTRIES.containsKey(slot))
        {
            return false;
        }

        ItemStack stack = player.getInventory().getItem(hotbar);

        if (stack.isEmpty() || player.isEquippableInSlot(stack, slot) == false)
        {
            return false;
        }

        Entry entry = new Entry(slot, menuSlot, stack.getItem(), owner);
        entry.bufferHotbar = hotbar;
        entry.sourceMain = -1;
        ENTRIES.put(slot, entry);

        if (equip(player, gameMode, slot))
        {
            return true;
        }

        // 没换成功：账本必须收掉，否则下一轮会按错的缓冲格点击
        ENTRIES.remove(slot);

        return false;
    }

    /**
     * 这一格快捷栏是不是<b>别的</b>装备槽账本占着的格（2026-10-17 D-4 改成 public：
     * 无限鞘翅耐久要用它跳过猪灵换金装正在用的格子）。
     */
    public static boolean isBufferOfOther(EquipmentSlot self, int hotbar)
    {
        for (Entry entry : ENTRIES.values())
        {
            if (entry.slot != self && entry.bufferHotbar == hotbar)
            {
                return true;
            }
        }

        return false;
    }

    // ==================================================================
    // 2026-10-19：背包内直传（光标 PICKUP，不经过快捷栏 0~8）
    //
    // 用户反馈「切换物品能否在背包内执行，不然鞘翅 / 胸甲一直在快捷栏切来切去还是挺烦的」。
    // 旧的搬运原语是 SWAP(装备槽, 快捷栏格) —— 它只能碰到「装备槽 ↔ 快捷栏」，
    // 主背包里的装备必须先被挪进快捷栏缓冲格，于是每次换甲都会往快捷栏塞一件、再塞回来。
    //
    // 现在的主路径改用原版背包界面的「左键拾起 → 左键放下」（ClickType.PICKUP + 光标），
    // 在「装备槽 ↔ 主背包格」之间直接搬运：装备槽原有的装备落到目标装备那一格，
    // 全程不经过快捷栏。旧的 SWAP 路径保留为回退（见 hotbarSwapEquip）。
    // ==================================================================

    /** 当前光标内容（菜单为空时返回空栈）。每一步点击之后都要读它核对，绝不让光标悬挂。 */
    private static ItemStack carried(LocalPlayer player)
    {
        AbstractContainerMenu menu = player == null ? null : player.containerMenu;

        return menu == null ? ItemStack.EMPTY : menu.getCarried();
    }

    /**
     * {@link Inventory} 下标 → {@code InventoryMenu} 的菜单槽号。
     *
     * <p>javap 实测（1.21.11 {@code InventoryMenu -constants}）：主背包 9~35 与菜单槽号一一对应；
     * 快捷栏 0~8 对应 {@code USE_ROW_SLOT_START(36) + i}；副手（Inventory 下标 40）对应
     * {@code SHIELD_SLOT(45)}。本类目前不碰副手，这里把映射写全只是为了避免以后用错。</p>
     */
    private static int inventoryMenuSlotOf(int inventoryIndex)
    {
        if (inventoryIndex < 0)
        {
            return -1;
        }

        if (inventoryIndex < 9)
        {
            return InventoryMenu.USE_ROW_SLOT_START + inventoryIndex;
        }

        if (inventoryIndex < 36)
        {
            return inventoryIndex;
        }

        if (inventoryIndex == 40)
        {
            return InventoryMenu.SHIELD_SLOT;
        }

        return -1;
    }

    /**
     * 在背包里找这件装备：<b>先主背包（9~35）、再快捷栏（0~8）</b>。
     *
     * <p>顺序是刻意的：直传会把「换下来的那件」放到目标装备原来那一格，所以从主背包搬时，
     * 换下来的装备也落在主背包 —— 快捷栏不会出现鞘翅 / 胸甲来回跳（用户反馈的烦点）。</p>
     */
    private static int findInventorySlotFor(LocalPlayer player, EquipmentSlot self, Item item)
    {
        for (int i = 9; i < 36; ++i)
        {
            if (isBufferOfOther(self, i))
            {
                continue;
            }

            if (player.getInventory().getItem(i).is(item))
            {
                return i;
            }
        }

        for (int i = 0; i < 9; ++i)
        {
            if (isBufferOfOther(self, i))
            {
                continue;
            }

            if (player.getInventory().getItem(i).is(item))
            {
                return i;
            }
        }

        return -1;
    }

    /** 主背包（9~35）里第一个空格（跳过别的账占着的格）。 */
    private static int findEmptyMainInventorySlot(LocalPlayer player, EquipmentSlot self)
    {
        for (int i = 9; i < 36; ++i)
        {
            if (isBufferOfOther(self, i))
            {
                continue;
            }

            if (player.getInventory().getItem(i).isEmpty())
            {
                return i;
            }
        }

        return -1;
    }

    /**
     * 直传失败时的统一出口：<b>先把光标复位</b>（放回装备槽），再判断「复位之后是不是反而已经换好了」。
     *
     * <p>为什么必须这样：直传的中间态（例如光标里拿着目标装备、装备槽是空的）只要把光标往装备槽一放，
     * 结果就和成功完全一样。不能因为「第 ③ 步的本地预测看起来没生效」就当成失败再去点第二次，
     * 那会把刚穿好的装备又换下来。所以这里统一「复位 → 按实际状态重新判定」。</p>
     *
     * @return 复位之后是否已经达成「目标穿在身上、光标为空」
     */
    private static boolean abortCursor(LocalPlayer player, MultiPlayerGameMode gameMode, Entry entry,
            int sourceIndex, Item target)
    {
        normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);

        boolean ok = player.getItemBySlot(entry.slot).is(target) && carried(player).isEmpty();

        if (ok)
        {
            entry.bufferHotbar = sourceIndex;
        }

        return ok;
    }

    /**
     * <b>背包内直传</b>：把 {@code sourceIndex} 格里的装备穿到装备槽上，装备槽原有的装备落到那一格。
     *
     * <p>点击序列（全程光标 PICKUP；装备槽空着时省略 ①，两步完成）：</p>
     *
     * <pre>
     * ① PICKUP(装备槽)     身上的旧装备 → 光标（装备槽变空）
     * ② PICKUP(目标格)     光标 ↔ 那一格互换：目标装备进光标，旧装备落到目标格
     * ③ PICKUP(装备槽)     目标装备穿上身，光标变空
     * </pre>
     *
     * <p><b>为什么不会碰快捷栏</b>：①②③ 里的「目标格」永远是主背包下标 9~35。目标装备本来在
     * 快捷栏（0~8）时，先用<b>一次</b> SWAP 把它换进一个空的主背包格，之后依旧全程只碰主背包 ——
     * 这样换下来的旧装备也落在主背包，不会在快捷栏里来回跳。</p>
     *
     * <p><b>安全阀</b>：每一步之后都读 {@code getCarried()} 与两个槽位的实际内容；任何一步与预期
     * 不符（本地预测没生效 / 被服务端回滚 / 目标格被玩家动过）就立刻 {@link #normalizeCursor}
     * 复位光标并返回 false —— 调用方据此回退旧的 SWAP 路径。绝不「方法返回失败但光标还挂着东西」。</p>
     *
     * @return 装备槽上是否已经是目标装备、且光标为空
     */
    private static boolean cursorEquipFrom(LocalPlayer player, MultiPlayerGameMode gameMode, Entry entry,
            int sourceIndex)
    {
        Inventory inventory = player.getInventory();
        EquipmentSlot slot = entry.slot;
        int armorMenuSlot = entry.menuSlot;

        if (sourceIndex < 0 || sourceIndex > 35)
        {
            return false;
        }

        ItemStack source = inventory.getItem(sourceIndex);

        if (source.isEmpty() || player.isEquippableInSlot(source, slot) == false)
        {
            return false;
        }

        AbstractContainerMenu menu = player.containerMenu;

        if (menu == null || menu.getCarried().isEmpty() == false)
        {
            return false;
        }

        // 目标在快捷栏：先换进一个空的主背包格，之后全程不碰快捷栏。
        if (sourceIndex < 9)
        {
            int home = findEmptyMainInventorySlot(player, slot);

            if (home < 0)
            {
                // 主背包一个空格都没有 —— 这一刻交给调用方的旧 SWAP 路径。
                return false;
            }

            if (click(gameMode, player, home, sourceIndex, entry.owner) == false)
            {
                return false;
            }

            if (inventory.getItem(home).is(source.getItem()) == false)
            {
                return false;
            }

            sourceIndex = home;
            source = inventory.getItem(sourceIndex);
        }

        int sourceMenuSlot = inventoryMenuSlotOf(sourceIndex);
        Item target = source.getItem();

        if (sourceMenuSlot < 0)
        {
            return false;
        }

        ItemStack worn = player.getItemBySlot(slot);

        if (worn.isEmpty() == false)
        {
            // ① 身上的旧装备吸到光标
            if (pickup(gameMode, player, armorMenuSlot, entry.owner) == false)
            {
                return abortCursor(player, gameMode, entry, sourceIndex, target);
            }

            if (carried(player).is(worn.getItem()) == false)
            {
                return abortCursor(player, gameMode, entry, sourceIndex, target);
            }

            // ② 光标 ↔ 目标格互换
            if (pickup(gameMode, player, sourceMenuSlot, entry.owner) == false)
            {
                return abortCursor(player, gameMode, entry, sourceIndex, target);
            }

            if (carried(player).is(target) == false
                    || inventory.getItem(sourceIndex).is(worn.getItem()) == false)
            {
                return abortCursor(player, gameMode, entry, sourceIndex, target);
            }
        }
        else
        {
            // 装备槽空着 ⇒ 两步就够：先把目标吸到光标
            if (pickup(gameMode, player, sourceMenuSlot, entry.owner) == false)
            {
                return false;
            }

            if (carried(player).is(target) == false)
            {
                return abortCursor(player, gameMode, entry, sourceIndex, target);
            }
        }

        // ③ 目标装备穿上身
        if (pickup(gameMode, player, armorMenuSlot, entry.owner) == false)
        {
            return abortCursor(player, gameMode, entry, sourceIndex, target);
        }

        boolean ok = player.getItemBySlot(slot).is(target) && carried(player).isEmpty();

        if (ok == false)
        {
            return abortCursor(player, gameMode, entry, sourceIndex, target);
        }

        // 目标装备原来那一格现在放着「换下来的旧装备」（或空气），账本记住它，
        // 供 enforceInvariant / restoreSafeState 使用。
        entry.bufferHotbar = sourceIndex;

        return true;
    }

    /**
     * 背包内直传（补位）：把 {@code sourceIndex} 格里的东西放进<b>空着的</b>装备槽（两步 PICKUP）。
     *
     * <p>只在不变量 / 回滚路径用：装备槽已经空了，不需要互换，吸 → 放两步就够。</p>
     */
    private static boolean cursorPlaceIntoArmor(LocalPlayer player, MultiPlayerGameMode gameMode, Entry entry,
            int sourceIndex)
    {
        Inventory inventory = player.getInventory();
        ItemStack item = inventory.getItem(sourceIndex);
        AbstractContainerMenu menu = player.containerMenu;

        if (item.isEmpty() || menu == null || menu.getCarried().isEmpty() == false)
        {
            return false;
        }

        if (player.getItemBySlot(entry.slot).isEmpty() == false)
        {
            return false;
        }

        int sourceMenuSlot = inventoryMenuSlotOf(sourceIndex);

        if (sourceMenuSlot < 0)
        {
            return false;
        }

        if (pickup(gameMode, player, sourceMenuSlot, entry.owner) == false || carried(player).isEmpty())
        {
            normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);

            return false;
        }

        if (pickup(gameMode, player, entry.menuSlot, entry.owner) == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);

            return false;
        }

        boolean ok = carried(player).isEmpty() && player.getItemBySlot(entry.slot).isEmpty() == false;

        if (ok == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);
            ok = carried(player).isEmpty() && player.getItemBySlot(entry.slot).isEmpty() == false;
        }

        return ok;
    }

    /**
     * 背包内直传（反向）：把装备槽上的目标装备脱到<b>主背包空格</b>（主背包没空格时才退到任意空格）。
     *
     * <p>用于「原装备已经找不到（玩家本来就没戴 / 被扔了）」的收尾：目标装备不能留在身上，
     * 也不该被塞进快捷栏 —— 光标拾起后直接放进主背包空格，光标随即变空。</p>
     */
    private static boolean cursorTakeOffToEmpty(LocalPlayer player, MultiPlayerGameMode gameMode, Entry entry)
    {
        AbstractContainerMenu menu = player.containerMenu;

        if (menu == null || menu.getCarried().isEmpty() == false)
        {
            return false;
        }

        ItemStack worn = player.getItemBySlot(entry.slot);

        if (worn.isEmpty())
        {
            return true;
        }

        int dump = findEmptyMainInventorySlot(player, entry.slot);

        if (dump < 0)
        {
            dump = findEmptyHotbarSlot(player, entry.slot);
        }

        if (dump < 0)
        {
            return false;
        }

        int dumpMenuSlot = inventoryMenuSlotOf(dump);

        if (dumpMenuSlot < 0)
        {
            return false;
        }

        if (pickup(gameMode, player, entry.menuSlot, entry.owner) == false)
        {
            return false;
        }

        if (carried(player).is(worn.getItem()) == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);

            return false;
        }

        if (pickup(gameMode, player, dumpMenuSlot, entry.owner) == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);

            return false;
        }

        boolean ok = carried(player).isEmpty()
                && player.getItemBySlot(entry.slot).isEmpty()
                && player.getInventory().getItem(dump).is(worn.getItem());

        if (ok == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, entry.owner);
        }

        return ok;
    }

    /**
     * <b>回退路径</b>：旧的「快捷栏 SWAP 换甲」。
     *
     * <p>目标装备在快捷栏时一步 {@code SWAP} 完成；在主背包时先挪进一个快捷栏缓冲格、再对调
     * （两步）。只有 {@link #cursorEquipFrom} 用不了（主背包没有空格 / 光标被玩家占着 /
     * 本地预测被回滚）时才会走到这里 —— 它会往快捷栏塞东西，所以永远只作为回退。</p>
     */
    private static boolean hotbarSwapEquip(LocalPlayer player, MultiPlayerGameMode gameMode, Entry entry,
            int sourceIndex)
    {
        if (canClick(player) == false)
        {
            return false;
        }

        // 光标必须是空的才允许发 SWAP —— 直传失败时如果连光标都没能复位（极端情况），
        // 这一刻就什么都别做，交给下一刻的 clearCursor / 不变量路径处理。
        if (carried(player).isEmpty() == false)
        {
            return false;
        }

        if (sourceIndex >= 0 && sourceIndex <= 8)
        {
            if (click(gameMode, player, entry.menuSlot, sourceIndex, entry.owner) == false)
            {
                return false;
            }

            return player.getItemBySlot(entry.slot).is(entry.target);
        }

        if (sourceIndex < 9 || sourceIndex > 35)
        {
            return false;
        }

        int buffer = findFreeHotbarSlotFor(player, entry.slot, entry.target);

        if (buffer < 0)
        {
            buffer = pickBufferSlot(player, entry.slot);

            if (buffer < 0)
            {
                return false;
            }

            if (click(gameMode, player, sourceIndex, buffer, entry.owner) == false
                    || player.getInventory().getItem(buffer).is(entry.target) == false)
            {
                return false;
            }
        }

        entry.bufferHotbar = buffer;

        if (click(gameMode, player, entry.menuSlot, buffer, entry.owner) == false)
        {
            return false;
        }

        return player.getItemBySlot(entry.slot).is(entry.target);
    }

    // ==================================================================
    // D-5：三种点击方式（SWAP / 再点一枪 / PICKUP 三段式）
    // ==================================================================

    /**
     * 方式 2 —— <b>再试一枪</b>（D-5 新增）。
     *
     * <p>用于「第一枪的本地预测被权威状态改回去了」：服务端的整份重推会同时把客户端的
     * {@code stateId} 拉回与服务器一致，此时再点一次用的就是<b>同步后的 stateId</b>，
     * 不会再一次触发 {@code broadcastFullState}。中文说明见 {@link #click} 的日志。</p>
     *
     * <p>2026-10-19：主路径改成再走一次 {@link #cursorEquipFrom}（背包内直传，不经过快捷栏）；
     * 直传用不了时才回退一次旧的 SWAP。</p>
     *
     * @return 本地预测是否已经变成「目标穿在身上」
     */
    public static boolean reclick(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || entry.owner.equals(owner) == false
                || player == null || gameMode == null || canClick(player) == false)
        {
            return false;
        }

        if (player.getItemBySlot(slot).is(entry.target))
        {
            return true;
        }

        // 目标装备现在可能在任意一格（prepare 起不再搬动它）—— 先定位；玩家动过背包就按物品找。
        int source = findInventorySlotFor(player, slot, entry.target);

        if (source < 0)
        {
            return false;
        }

        entry.bufferHotbar = source;

        // ---- 主路径：背包内直传 ----
        if (cursorEquipFrom(player, gameMode, entry, source))
        {
            entry.equipped = true;

            return true;
        }

        // ---- 回退：旧的 SWAP（现查位置；光标已被直传路径复位）----
        source = findInventorySlotFor(player, slot, entry.target);

        if (source < 0 || hotbarSwapEquip(player, gameMode, entry, source) == false)
        {
            return false;
        }

        entry.equipped = true;

        return true;
    }

    /**
     * 方式 3 —— <b>第三档备选</b>（D-5 新增，最后一档）。
     *
     * <p>2026-10-19：主路径直接复用 {@link #cursorEquipFrom} 的背包内直传（它本来就是一串
     * PICKUP），只有直传用不了、而目标装备恰好在快捷栏时，才回退老的「快捷栏三段式」：</p>
     *
     * <pre>
     * ① PICKUP(装备槽)              光标 ← 当前装备（鞘翅），装备槽变空
     * ② PICKUP(36 + 缓冲快捷栏格)   光标里的鞘翅 ↔ 缓冲格里的目标装备
     * ③ PICKUP(装备槽)              目标装备 → 装备槽，光标变空
     * </pre>
     *
     * <p><b>安全阀</b>（任何一条不满足就一个点击都不发）：光标必须为空；目标装备必须在背包里；
     * 装备槽必须非空。任何一步之后都读光标核对，绝不让物品停在光标上。</p>
     *
     * @return 本地预测是否已经变成「目标穿在身上且光标为空」
     */
    public static boolean pickupSwap(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        Entry entry = slot == null ? null : ENTRIES.get(slot);

        if (entry == null || entry.owner.equals(owner) == false
                || player == null || gameMode == null || canClick(player) == false)
        {
            return false;
        }

        AbstractContainerMenu menu = player.containerMenu;

        if (menu == null || menu.getCarried().isEmpty() == false)
        {
            return false;
        }

        ItemStack chest = player.getItemBySlot(slot);

        if (chest.isEmpty())
        {
            return false;
        }

        int source = findInventorySlotFor(player, slot, entry.target);

        if (source < 0)
        {
            return false;
        }

        entry.bufferHotbar = source;

        // ---- 主路径：背包内直传（三段 PICKUP，但不经过快捷栏）----
        if (cursorEquipFrom(player, gameMode, entry, source))
        {
            entry.equipped = true;

            return true;
        }

        // ---- 回退：老的「快捷栏三段式」（目标在快捷栏、且主背包没有空格时才会走到）----
        source = findInventorySlotFor(player, slot, entry.target);

        if (source < 0 || source > 8)
        {
            return false;
        }

        int hotbarMenuSlot = inventoryMenuSlotOf(source);

        if (hotbarMenuSlot < 0)
        {
            return false;
        }

        if (pickup(gameMode, player, entry.menuSlot, owner) == false
                || pickup(gameMode, player, hotbarMenuSlot, owner) == false
                || pickup(gameMode, player, entry.menuSlot, owner) == false)
        {
            normalizeCursor(gameMode, player, entry.menuSlot, owner);

            return false;
        }

        if (menu.getCarried().isEmpty() == false)
        {
            // 只可能是「当前装备」或「目标装备」两者之一，装备槽一定收得下
            normalizeCursor(gameMode, player, entry.menuSlot, owner);

            return false;
        }

        entry.equipped = player.getItemBySlot(slot).is(entry.target);

        return entry.equipped;
    }

    /**
     * 一次 SWAP 点击（成功发出返回 true；抛异常返回 false，并只记一条 once 日志）。
     *
     * <p><b>D-5 包层仪表</b>：点击前打印 {@code containerId} / {@code stateId} / 光标，
     * 点击后 300ms 内的服务端容器包由 {@link #onServerContentPacket} / {@link #onServerSlotPacket}
     * 逐条打成 {@code [包]} 日志（标签与本次点击的功能一致）。仪表只写日志，不影响任何判定。</p>
     */
    private static boolean click(MultiPlayerGameMode gameMode, LocalPlayer player, int menuSlot, int button,
            String owner)
    {
        return clickType(gameMode, player, menuSlot, button, ClickType.SWAP, owner);
    }

    /** 一次 PICKUP 点击（D-5 的 PICKUP 三段式用）。 */
    private static boolean pickup(MultiPlayerGameMode gameMode, LocalPlayer player, int menuSlot, String owner)
    {
        return clickType(gameMode, player, menuSlot, 0, ClickType.PICKUP, owner);
    }

    /** 任何点击的统一出口：先打「点击前」仪表，再发，再打「已发」。 */
    private static boolean clickType(MultiPlayerGameMode gameMode, LocalPlayer player, int menuSlot, int button,
            ClickType type, String owner)
    {
        String tag = logTag(owner);

        try
        {
            AbstractContainerMenu menu = player.containerMenu;
            int stateId = menu == null ? -1 : menu.getStateId();
            int containerId = menu == null ? -1 : menu.containerId;

            armProbe(tag, player, menuSlot, containerId, stateId);

            XtweakLog.tagged(tag, "gameTime={} [包] 点击前：containerId={} stateId={} 光标={} | 目标 {} 槽 {} / 按钮 {}（{}）",
                    gameTime(player), containerId, stateId, itemId(menu == null ? null : menu.getCarried()),
                    armorName(menuSlot), menuSlot, button, type);

            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, menuSlot, button, type, player);

            XtweakLog.tagged(tag, "gameTime={} [包] 已发 ServerboundContainerClickPacket（stateId={}）"
                            + "；本地预测后 槽{}={} 光标={}",
                    gameTime(player), stateId, menuSlot, itemId(slotItem(player, menuSlot)),
                    itemId(menu == null ? null : menu.getCarried()));

            return true;
        }
        catch (RuntimeException e)
        {
            XtweakLog.once("armorSlotSwap.clickFailed", "换甲", "容器点击",
                    "容器点击抛异常（服务端可能拒绝了这次 SWAP），本次换甲放弃: {}", e.toString());

            return false;
        }
    }

    /** 光标里还有东西时，对装备槽再点一次把它放回去（D-5 PICKUP 安全阀）。 */
    private static void normalizeCursor(MultiPlayerGameMode gameMode, LocalPlayer player, int armorMenuSlot,
            String owner)
    {
        AbstractContainerMenu menu = player.containerMenu;

        if (menu == null || menu.getCarried().isEmpty())
        {
            return;
        }

        try
        {
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, armorMenuSlot, 0, ClickType.PICKUP, player);

            XtweakLog.tagged(logTag(owner), "gameTime={} [点击] PICKUP 中止，已对 {} 槽再点一次复位光标："
                            + "光标={} 胸甲槽={}", gameTime(player), armorMenuSlot,
                    itemId(menu.getCarried()), itemId(slotItem(player, armorMenuSlot)));
        }
        catch (RuntimeException e)
        {
            XtweakLog.once("armorSlotSwap.normalizeFailed", "换甲", "PICKUP 复位",
                    "PICKUP 想把光标里的东西放回装备槽时抛异常，请手动检查背包: {}", e.toString());
        }
    }

    /**
     * 把光标里的东西放回装备槽（D-5 安全阀，给「上一枪 PICKUP 中途被服务端拒了」用）。
     *
     * <p>光标里只可能是「当前装备」或「目标装备」——两者都 {@code mayPlace} 到该槽，
     * 所以原版 {@code doClick} 的 PICKUP 分支一定会接受（槽空则放下，槽非空则与光标对调）。</p>
     *
     * @return 光标现在是否已经空了
     */
    public static boolean clearCursor(LocalPlayer player, MultiPlayerGameMode gameMode, EquipmentSlot slot,
            String owner)
    {
        AbstractContainerMenu menu = player == null ? null : player.containerMenu;

        if (menu == null)
        {
            return false;
        }

        if (menu.getCarried().isEmpty())
        {
            return true;
        }

        if (gameMode == null || canClick(player) == false)
        {
            return false;
        }

        int armorMenuSlot = armorMenuSlot(slot);

        if (armorMenuSlot < 0)
        {
            return false;
        }

        normalizeCursor(gameMode, player, armorMenuSlot, owner);

        return menu.getCarried().isEmpty();
    }

    /** 功能 → 日志标签（鞘翅耐久沿用既有前缀；其它功能沿用「换甲」）。 */
    private static String logTag(String owner)
    {
        if (OWNER_ELYTRA_DURABILITY.equals(owner))
        {
            return "鞘翅耐久";
        }

        if (OWNER_ELYTRA_AUTO_SWITCH.equals(owner))
        {
            return "自动切换鞘翅";
        }

        return "换甲";
    }

    private static String armorName(int menuSlot)
    {
        return switch (menuSlot)
        {
            case InventoryMenu.ARMOR_SLOT_START -> "头盔";
            case InventoryMenu.ARMOR_SLOT_START + 1 -> "胸甲";
            case InventoryMenu.ARMOR_SLOT_START + 2 -> "护腿";
            case InventoryMenu.ARMOR_SLOT_START + 3 -> "靴子";
            default -> "背包";
        };
    }

    private static ItemStack slotItem(LocalPlayer player, int menuSlot)
    {
        AbstractContainerMenu menu = player == null ? null : player.containerMenu;

        if (menu == null || menuSlot < 0 || menuSlot >= menu.slots.size())
        {
            return ItemStack.EMPTY;
        }

        return menu.getSlot(menuSlot).getItem();
    }

    private static long gameTime(LocalPlayer player)
    {
        return player == null || player.level() == null ? 0L : player.level().getGameTime();
    }

    // ==================================================================
    // D-5：包层仪表（由 ClientPacketListenerMixin 在收包处调用）
    // ==================================================================

    /** 开一个观察窗口（每次点击前调用）。 */
    private static void armProbe(String tag, LocalPlayer player, int menuSlot, int containerId, int stateId)
    {
        probeTag = tag;
        probeMenuSlot = menuSlot;
        probeContainerId = containerId;
        probeStateId = stateId;
        probeArmedAt = System.currentTimeMillis();
        probeDeadline = probeArmedAt + PROBE_WINDOW_MS;
        probeContentCount = 0;
        probeSlotCount = 0;
        probeOtherCount = 0;
        probeLastChest = "?";
    }

    /** 窗口内收到 {@code ClientboundContainerSetContentPacket}（整份重推）。 */
    public static void onServerContentPacket(int containerId, int stateId, List<ItemStack> items)
    {
        if (probeDeadline == 0L || System.currentTimeMillis() > probeDeadline)
        {
            return;
        }

        if (containerId != probeContainerId)
        {
            return;
        }

        ++probeContentCount;

        ItemStack chest = probeMenuSlot >= 0 && probeMenuSlot < items.size()
                ? items.get(probeMenuSlot) : ItemStack.EMPTY;

        probeLastChest = itemId(chest);

        XtweakLog.tagged(probeTag, "gameTime=- [包] +{}ms 收到整份重推 ClientboundContainerSetContentPacket："
                        + "stateId={}（点击前 {}）槽{}={}",
                System.currentTimeMillis() - probeArmedAt, stateId, probeStateId, probeMenuSlot,
                probeLastChest);
    }

    /** 窗口内收到 {@code ClientboundContainerSetSlotPacket}（单槽增量）。 */
    public static void onServerSlotPacket(int containerId, int stateId, int slot, ItemStack stack)
    {
        if (probeDeadline == 0L || System.currentTimeMillis() > probeDeadline)
        {
            return;
        }

        if (containerId != probeContainerId)
        {
            return;
        }

        if (slot != probeMenuSlot)
        {
            ++probeOtherCount;

            return;
        }

        ++probeSlotCount;
        probeLastChest = itemId(stack);

        XtweakLog.tagged(probeTag, "gameTime=- [包] +{}ms 收到单槽更新 ClientboundContainerSetSlotPacket："
                        + "槽{}={} stateId={}（点击前 {}）",
                System.currentTimeMillis() - probeArmedAt, slot, probeLastChest, stateId, probeStateId);
    }

    /**
     * 结算当前观察窗口，打一行汇总。
     *
     * <p>这句话就是「哪一层拒的」的判据：整份重推 = stateId 失同步（不拒绝点击，只多推一份）；
     * 单槽更新且内容是旧东西 = 服务端 {@code doClick} 没改成；两者都没有 = 服务端静默丢弃。</p>
     */
    public static void flushClickProbe()
    {
        if (probeDeadline == 0L)
        {
            return;
        }

        XtweakLog.tagged(probeTag, "gameTime=- [包] 本枪窗口 {}ms 汇总：整份重推 {} 次 / 单槽更新（槽{}）{} 次"
                        + " / 其它槽 {} 次；最后看到的槽{}={}",
                System.currentTimeMillis() - probeArmedAt, probeContentCount, probeMenuSlot,
                probeSlotCount, probeOtherCount, probeMenuSlot, probeLastChest);

        probeDeadline = 0L;
    }

    /** 物品 id（空栈返回空气）。 */
    private static String itemId(ItemStack stack)
    {
        return stack == null || stack.isEmpty() ? "air" : stack.getItem().toString();
    }

    /** 物品 id（{@link Item#toString()} 就是注册名；2026-10-18 ③ 的日志要用它）。 */
    private static String itemId(Item item)
    {
        return item == null ? "air" : item.toString();
    }
}
