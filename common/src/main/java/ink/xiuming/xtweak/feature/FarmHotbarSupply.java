package ink.xiuming.xtweak.feature;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 常见的<b>「把要用的东西拿到主手」记账</b> —— 与
 * {@link HarvestAutoSeed} 完全同一套思路（需求 #16 硬性要求：所有动作可中断、可复原）。
 *
 * <h2>两种动作，两种代价</h2>
 *
 * <ol>
 *   <li><b>快捷栏切换</b>（{@code Inventory.setSelectedSlot(int)}）：只改客户端一个 int 字段。
 *       真正的「告诉服务端」发生在下一次 {@code MultiPlayerGameMode.ensureHasSentCarriedItem()}，
 *       它是 {@code startDestroyBlock} / {@code useItemOn} 的<b>第一步</b>（javap 实测
 *       {@code startDestroyBlock} 偏移 0-19 先调 {@code blockActionRestricted}，
 *       {@code useItemOn} 入口第一步就是 {@code ensureHasSentCarriedItem}），
 *       所以「先换槽、当刻就动作」在协议上是有序的。切换后<b>当刻</b>就能在
 *       {@code finally} 里换回来，不留下任何跨 tick 状态。</li>
 *   <li><b>背包换出</b>（{@code ClickType.SWAP} 容器点击）：发的是
 *       {@code ServerboundContainerClickPacket}（1.21.x 起带 {@code HashedStack} 校验），
 *       <b>服务端有权拒绝并回滚</b>，客户端单方面保证不了。所以这一路必须
 *       「这一刻只换、下一刻才动手」，并在下一刻无论如何都收尾。</li>
 * </ol>
 *
 * <h2>记账的四条不变量（照 {@link HarvestAutoSeed} 的修复经验）</h2>
 *
 * <ol>
 *   <li><b>收尾一定执行</b>：动作包在 {@code try/finally} 里，失败 / 抛异常都收尾。</li>
 *   <li><b>记账只在真正收尾时清除</b>：绝不「因为新的一轮开始了」就重置，
 *       否则「上次没换回来」这件事会被永久丢失（{@code HarvestAutoSeed} 踩过的坑）。</li>
 *   <li><b>每 tick 补偿校验</b>：{@link #endTick} 在 tick 末尾检查
 *       「有未收尾的记账，但这一刻没人认领」⇒ 立刻补做换回。</li>
 *   
 * </ol>
 *
 * <h2>纯客户端</h2>
 *
 * <p>只调 {@code Inventory.setSelectedSlot} 与 {@code MultiPlayerGameMode.handleInventoryMouseClick}，
 * 两者都是原版自己的客户端 API（后者就是原版背包界面点击走的那条路），
 * <b>不发任何自定义包</b>。背包换出<b>只有一个总开关</b>（「通用」分类的
 * {@code searchBackpack}，默认开，见 {@code XTweakConfigs.Features.SEARCH_BACKPACK}），
 * 因为容器点击是唯一会真正改动背包内容、且可能被服务端拒绝的一路动作。</p>
 */
public final class FarmHotbarSupply
{
    /** 目标物品已经在主手（或主手本来就是空的、目标是空气）。 */
    public static final int RESULT_HELD = 0;
    /** 刚刚把选中槽切到了快捷栏里的目标物品；收尾时要切回去。 */
    public static final int RESULT_SWITCHED = 1;
    /**
     * 「换出还在路上，这一刻先别动手」。
     *
     * <h2>2026-10-19 起不再产生（{@link #acquire} 只在本地校验通过后才返回）</h2>
     *
     * <p>旧设计把「发了 SWAP 点击」和「可以用」拆成两刻：换出当刻只发点击、返回本值，
     * 调用方看到它就把整刻余下的动作全部取消（{@code abortRestOfTick}），下一刻重新
     * {@code acquire} 才真正使用。当时担心的是「点击刚发出、本地预测还没落地」。</p>
     *
     * <p>但这个担心并不成立，而代价很大：一个 tick 里农夫要按顺序跑
     * <b>收割 → 补种 → 催熟</b> 三条流程，它们共用一个「换出账本」，而账本同一时刻只能
     * 记一件事。于是三条流程会互相 {@code settle}：补种换出种子（返回本值）⇒ 取消本刻；
     * 下一刻催熟换出一组骨粉时又要先把种子账本收掉，于是种子又被换回背包 —— 两条流程
     * 每刻都在「换出 → 被对方收掉」之间来回，谁也没机会真正使用手上的物品。
     * 玩家看到的就是「换出来用一小会儿就停」「一整组用完后切下一组就不动了」。</p>
     *
     * <p>现在 {@code acquire} 发完点击会<b>立刻校验本地预测</b>（目标格 / 副手是不是真的
     * 出现了目标物品），校验通过才返回 {@link #RESULT_SWITCHED}，调用方当刻就能用。
     * 保留下本值只是给未来的「异步换出」通道留一个语义位；当前没有任何代码返回它。</p>
     */
    public static final int RESULT_PENDING_SWAP = 2;
    /** 主手、快捷栏、背包里都没有。 */
    public static final int RESULT_MISSING = -1;

    /**
     * 解析「允许换出的快捷栏槽位」配置串（用户口径：{@code 6,7,8,9} 这种写法）。
     *
     * <p>支持的形式（大小写 / 空格都不敏感）：</p>
     * <ul>
     *   <li>逗号分隔：{@code "6,7,8,9"}</li>
     *   <li>区间：{@code "6-9"}（含两端）</li>
     *   <li>混写：{@code "5,7-9"}</li>
     *   <li>也接受 0 基写法 {@code "0-8"}（0 当第 1 格处理，与 1~9 等价）</li>
     * </ul>
     *
     * <p>解析结果是 0 基的快捷栏索引集合（0~8）。<b>空串或全非法时回退为空集合</b>，
     * 调用方据此退回「只用当前选中格」的旧行为。</p>
     *
     * @param text 配置串，可为 {@code null}
     * @return 允许占用的快捷栏索引（0~8）；空集合 = 没配置/配置无效
     */
    public static java.util.Set<Integer> parseHotbarSlots(String text)
    {
        java.util.Set<Integer> out = new java.util.TreeSet<>();

        if (text == null || text.isBlank())
        {
            return out;
        }

        for (String raw : text.split("[,，;；\\s]+"))
        {
            String token = raw.trim();

            if (token.isEmpty())
            {
                continue;
            }

            // 区间：a-b
            int dash = token.indexOf('-');

            if (dash > 0 && dash < token.length() - 1)
            {
                Integer from = parseSlotNumber(token.substring(0, dash));
                Integer to = parseSlotNumber(token.substring(dash + 1));

                if (from != null && to != null)
                {
                    int lo = Math.min(from, to);
                    int hi = Math.max(from, to);

                    for (int i = lo; i <= hi; ++i)
                    {
                        out.add(i);
                    }
                }

                continue;
            }

            Integer single = parseSlotNumber(token);

            if (single != null)
            {
                out.add(single);
            }
        }

        return out;
    }

    /**
     * 把「用户写的槽位号」转成 0 基索引。
     *
     * <p>用户看到的是 1~9（快捷栏第几格），内部是 0~8。同时容忍 0 基输入：
     * 写 {@code 0} 当「第 1 格」理解（与 1 同义），这样两种习惯都不会踩空。</p>
     *
     * @return 0~8；非法或越界返回 {@code null}
     */
    private static Integer parseSlotNumber(String token)
    {
        try
        {
            int value = Integer.parseInt(token.trim());

            // 1~9 → 0~8
            if (value >= 1 && value <= 9)
            {
                return value - 1;
            }

            // 0 也按第 1 格收（0 基习惯）
            if (value == 0)
            {
                return 0;
            }

            return null;
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    /** 当前这一刻允许占用哪些快捷栏格（0~8）。空集合 = 调用方自己决定。 */
    private static java.util.Set<Integer> allowedHotbarSlots = java.util.Set.of();

    /**
     * 由 {@code FarmAutomationController.beginMode} 每刻设置：当前功能自己的「允许换出的槽位」。
     *
     * <p>传空集合表示「没配置」⇒ {@link #acquire} 退回旧行为（用当前选中格）。</p>
     */
    public static void setAllowedHotbarSlots(java.util.Set<Integer> slots)
    {
        allowedHotbarSlots = slots == null ? java.util.Set.of() : slots;
    }

    /** 读当前「允许换出的快捷栏槽位」（借用者临时清空 / 还原时要用）。 */
    public static java.util.Set<Integer> allowedHotbarSlots()
    {
        return allowedHotbarSlots;
    }

    /**
     * 主手从背包换出时，挑一个「可以牺牲」的快捷栏格。
     *
     * <h2>只挑空的格子，绝不顶掉玩家手上的东西（2026-10-19 用户实机回归修正）</h2>
     *
     * <p>旧实现会退回「当前选中格」—— 那往往正是玩家拿着工具的那一格，
     * 一换就从背包里把工具顶进背包，用户看到的是「主手模式在乱动我的快捷栏」，严重时像「不会从背包取物」。
     * 现在的三种情况：</p>
     *
     * <ul>
     *   <li><b>没配白名单</b>（喂食 / 剪毛 / 钓鱼等）：任意<b>空</b>快捷栏格都行；</li>
     *   <li><b>配了白名单</b>（只有农夫有）：只在这些格子里找<b>空</b>的；</li>
     *   <li><b>找不到空格</b>：返回 -1 ⇒ 调用方<b>不执行</b>这次换出（宁可这一刻不做，
     *       也不要顶掉玩家的东西）。</li>
     * </ul>
     *
     * <p>为什么「配了白名单但都占着」不退回当前选中格：白名单的本意是「允许被占用的格子」，
     * 但用户实测反馈「工具被顶掉」的根源正是这里 —— 白名单格已满时再退回选中格，
     * 等于绕过了白名单。所以现在统一成「没有空格就不换」。</p>
     *
     * @param avoidSlot 当前账本正在用的那一格（{@code swapButton}，没有账本时是 -1）。
     *                  新换出绝不能塞进它 —— 否则那笔还没收尾的账就再也对不上自己那一格了。
     * @return 可用的快捷栏格（0~8）；没有空格返回 -1
     */
    private static int chooseSacrificeSlot(Inventory inventory, int avoidSlot)
    {
        if (allowedHotbarSlots.isEmpty())
        {
            for (int slot = 0; slot < 9; ++slot)
            {
                if (slot != avoidSlot && inventory.getItem(slot).isEmpty())
                {
                    return slot;
                }
            }

            return -1;
        }

        for (int slot : allowedHotbarSlots)
        {
            if (slot < 0 || slot > 8 || slot == avoidSlot)
            {
                continue;
            }

            if (inventory.getItem(slot).isEmpty())
            {
                return slot;
            }
        }

        return -1;
    }

    private static final int INVENTORY_MENU_ID = 0;

    /**
     * 副手换装的 SWAP button（原版 F 键「与副手交换」就是 button 40）。
     *
     * <p>2026-10-19：用户要求农夫 / 喂食 / 剪毛也能像「客户端收割」那样把物品换到副手。
     * 副手换装的好处是<b>主手全程不动</b>，永远不会顶掉正在拿的工具。</p>
     */
    private static final int OFFHAND_SWAP_BUTTON = 40;

    /** 是否优先把物品换到副手（由 {@code FarmAutomationController} 每刻设置）。 */
    private static boolean preferOffhand;

    /** 这一次记账用的是不是副手。 */
    private static boolean swapOffhand;

    /** 副手模式下那次 SWAP 的菜单槽位（-1 = 没这笔账）。 */
    private static int offhandSwapMenuSlot = -1;

    /**
     * <b>开这笔账时</b>的「用完还原副手」配置快照。
     *
     * <p>为什么不能等到收尾时再读全局值：五个模式在<b>同一个 tick</b>里依次跑
     * （钓鱼 → 喂食 → 剪毛 → 除草 → 农夫），{@code beginMode} 每进入一个模式就把
     * {@link #setRestoreOffhand} 重写一次。于是「喂食开还原、剪毛关还原」时，
     * 喂食留下的那笔账会被剪毛那一段的配置收掉 —— 剩下半组食物到底回不回背包，
     * 取决于后面哪个模式先碰到它。收尾必须按「开账时」的意愿来，
     * 而不是按「收账那一刻恰好是谁在跑」。</p>
     */
    private static boolean swapRestoreOffhand = true;

    /**
     * 副手换装用的是不是「快捷键风格」（原版 F 键包）而不是容器点击。
     *
     * <p>两种风格的反向操作<b>不一样</b>：容器点击再点一次同样的 SWAP 就换回；
     * F 键风格则要再发一次 SWAP_ITEM_WITH_OFFHAND 包。收尾时必须区分。</p>
     */
    private static boolean swapOffhandHotkeyStyle;

    /** 由 {@code FarmAutomationController} 每刻设置：是否优先走副手。 */
    public static void setPreferOffhand(boolean value)
    {
        preferOffhand = value;
    }

    /**
     * 读当前「是否优先走副手」。
     *
     * <p>给借用这条通道的功能做「临时强制主手 → 用完还原」用：像活塞强制破坏这类
     * 「换出来的材料必须立刻在主手放下」的功能，被农商的副手偏好带到副手就会直接放不出去。</p>
     */
    public static boolean preferOffhand()
    {
        return preferOffhand;
    }

    /**
     * 副手用完要不要把副手恢复成使用前的样子（由控制器每刻按配置下发）。
     *
     * <p>副手换出是「背包那一格 ↔ 副手」互换：目标物品进副手，<b>副手原来的东西
     * 被暂时放进背包那一格</b>（空手时就是空气）。用完对同一格再做一次同样的点击，
     * 两件事会一起倒回去 —— 剩下的物品回背包、原本在副手的东西回副手。
     * 关掉这一项就<b>不做那次反向点击</b>：剩下的物品留在副手，
     * 原本在副手的东西也不会被换回去。</p>
     */
    private static boolean restoreOffhand = true;

    /** 由 {@code FarmAutomationController} 每刻设置：副手用完是否还原。 */
    public static void setRestoreOffhand(boolean value)
    {
        restoreOffhand = value;
    }

    /** 当前这一刻是否走副手（调用方据此决定用哪只手交互）。 */
    public static boolean useOffhandMode()
    {
        return preferOffhand;
    }

    /**
     * <b>这一刻</b>农商有没有真的动过手 / 槽位（即有没有调用过 {@link #acquire}）。
     *
     * <p>给「装备类换甲」当让行判据用。它们原本判的是 {@link #hasOpenLedger()}，
     * 但账本按设计会<b>跨 tick 长期持有</b>（切到种子 / 骨粉后一直留在手上连续用），
     * 于是「这一刻别跟我抢」被实现成了「我开着这段时间你都别动」——
     * 实际表现是「开了自动农商，猪灵金甲 / 自动换鞘翅 / 无限鞘翅耐久全部哑掉」。</p>
     *
     * <p>用「本刻是否认领」当判据，语义正好是那句注释原本想表达的：只让开真正在动手的那一刻。</p>
     */
    public static boolean claimedThisTick()
    {
        return claimedThisTick;
    }

    /**
     * 背包换出失败后的冷却（ tick）。
     *
     * <h2>2026-10-19：从 200 刻（10 秒）缩到 20 刻（1 秒）</h2>
     *
     * <p>冷却的唯一目的是「别每 tick 都往连接里塞一个必然被拒的容器点击」，
     * 一秒一次完全够用。而 10 秒的代价是：只要换出失败<b>一次</b>，
     * 整个「从背包换出」通道就静默 10 秒 —— 玩家看到的现象正是
     * 「换出来用了一会儿突然就不动了，过一会儿又自己好了」。
     * 失败本身往往是一次 transient 的 stateId 不同步，下一刻重试就好了，
     * 用 10 秒去惩罚它是拿错了药。</p>
     */
    private static final int BACKPACK_FAILURE_COOLDOWN_TICKS = 20;

    /** 未收尾的记账：SWAP 点击的菜单槽位（-1 = 没有记账）。 */
    private static int swapMenuSlot = -1;
    private static int swapButton = -1;

    /** 开这一次记账时的选中槽，收尾时还原。 */
    private static int restoreSelected = -1;

    /**
     * 这一刻为了「用一下快捷栏里的某件东西」而<b>临时</b>切过的选中格（-1 = 没有待还原的临时切换）。
     *
     * <p>它和 {@link #restoreSelected} 是两件事：后者属于一笔<b>换物账本</b>
     * （背包换出 / F 键换副手），要等账本收尾时一起还原；而这里只是「切到快捷栏那一格用一下」，
     * 没有账本可记 —— 如果硬塞进账本，就会把别人正在持有的那笔账（比如副手里的骨粉）顶掉。</p>
     *
     * <p>为什么需要它：五个模式在同一个 tick 里依次跑，各自要的物品不同。
     * 只要某件东西就在快捷栏里，切过去用一下、tick 末尾切回来即可，
     * 完全不需要为它把上一笔账 settle 掉（那会造成每刻「换回来 → 再换出去」的来回倒腾）。</p>
     */
    private static int transientSelected = -1;

    /** 这一次记账是为了拿什么物品（诊断用）。 */
    private static Item wantedItem;

    /**
     * 当前账本属于哪个功能 / 子流程（0 = 不区分）。
     *
     * <p>用途：某一刻「确认没有目标」时，模式要立刻把自己的账本收掉，但不能误收同一刻里
     * 别的模式留下的账本。只按「物品」判断不够 —— 例如小麦种子既是农夫要种的种子、
     * 也是鸡的饲料，光看物品会把农夫的种子账本当成喂食的账给收掉。所以开账时把
     * 调用方（{@link #setAcquireOwner} 设置的编号）抄进账本，收账时按它精确匹配。</p>
     */
    private static int ledgerOwner;

    /** 下一次「开账」属于哪个功能 / 子流程；由 Controller 在取物前设置、取物后清零。 */
    private static int pendingLedgerOwner;

    /** 这一 tick 是否有人调用过 {@link #acquire}（认领标记）。 */
    private static boolean claimedThisTick;

    /** 是否在这一次会话里已经提示过「背包换出被服务端拒绝」。 */
    private static boolean warnedRejected;

    /**
     * 本类自己的 tick 计数 —— 在 {@link #beginTick()} 里自增。
     *
     * <p>对外只读暴露（{@link #ticks()}），因为常见的钓鱼重抛间隔、喂食冷却
     * 都挂在同一个时钟上：多开一个计数器就会出现「这一刻到底算第几刻」两套答案。</p>
     */
    private static long tickCounter;

    /**
     * 背包换出失败后的冷却截止 tick。
     *
     * <p>没有它就会出现「服务端一直拒绝 SWAP ⇒ 客户端每 tick 重新试一次」的死循环：
     * 每次都会发一个 {@code ServerboundContainerClickPacket}，把连接刷满。冷却期内直接
     * 返回 {@link #RESULT_MISSING}（= 这一轮当作背包里没有），失败过一次就安静
     * {@value #BACKPACK_FAILURE_COOLDOWN_TICKS} 刻再重试。</p>
     */
    private static long backpackBlockedUntil;

    /**
     * 上一次 {@link #acquire} 空手而归的<b>原因短句</b>（诊断用）。
     *
     * <p>「没拿到东西」有七八条不同的出口（没开换出 / 冷却中 / 背包里没有 /
     * 当前界面不让点 / 菜单里找不到那一格 / 点了但没生效 / 抛异常）。只回一个
     * {@link #RESULT_MISSING} 时，日志里只能看到「没拿到」，定位不了是哪一条。
     * 把出口原因记下来，再由调用方按需打进日志，排查成本从「猜」降到「读一行」。</p>
     */
    private static String lastMissingReason = "尚未尝试";

    /** {@link #lastMissingReason} 的读取口。 */
    public static String lastMissingReason()
    {
        return lastMissingReason;
    }

    /** 记下失败原因并返回 {@link #RESULT_MISSING} —— 让「为什么没拿到」只有一处出口。 */
    private static int missing(String reason)
    {
        lastMissingReason = reason;

        return RESULT_MISSING;
    }

    /**
     * 当前这一刻允不允许走「从背包换出物品」那条路。
     *
     * <p><b>2026-10-24 收敛</b>：以前农夫 / 喂食 / 剪毛 / 钓鱼<b>各有一份</b>
     * {@code SEARCH_BACKPACK} 子设置，{@code FarmAutomationController.beginMode(int)}
     * 在每一刻开始前把「当前功能那一份」设进来。现在只剩「通用」分类里的一个
     * 总开关 {@code XTweakConfigs.Features.SEARCH_BACKPACK}，所有调用方都把它的值写进本字段：
     * 农商在 {@code beginMode} 每刻下发，活塞 / 范围填充 / 精确台阶在借用前临时写、
     * 用完还原。本类仍然只读这个字段 —— 这样这一层不用知道「现在是哪个功能」。</p>
     */
    private static boolean allowBackpack;

    private FarmHotbarSupply()
    {
    }

    /** 由调用方在取物前设置：当前吃「从背包中取出物品」总开关的哪个值。 */
    public static void setAllowBackpack(boolean value)
    {
        allowBackpack = value;
    }

    /**
     * 读「从背包换出物品」当前开关（诊断 / 借用方保存现场用）。
     *
     * <p>给<b>非农商</b>的功能借用这条通道用（活塞强制破坏要直接从主背包取材料、
     * 范围填充 / 精确台阶破坏要取建造材料）：它们的取物时刻不在
     * {@code FarmAutomationController.beginMode} 的下发序列里，所以借用前必须
     * 显式把 <b>总开关</b> {@code XTweakConfigs.Features.SEARCH_BACKPACK} 的当前值写进来
     * （需要的话临时改写 → 用完还原），不能让本字段停在上一刻别的功能留下的值。</p>
     */
    public static boolean allowBackpack()
    {
        return allowBackpack;
    }

    // ==================================================================
    // tick 生命周期
    // ==================================================================

    /** 当前 tick 序号（同一 tick 内多次读取结果相同）。 */
    public static long ticks()
    {
        return tickCounter;
    }

    /** 每 tick 开头调用：清掉「认领」标记，并推进本类自己的 tick 计数。 */
    public static void beginTick()
    {
        claimedThisTick = false;
 tickCounter++;

        // 账本刚建立时（或从未建立过）把「最后使用刻」对齐到当前，
        // 避免 lastUsedTick 停在 0 导致「tickCounter - 0 > 阈值」的误判归还。
        if (hasOpenLedger() == false)
        {
            lastUsedTick = tickCounter;
        }
    }

    /**
     * 每 tick 末尾调用（在 {@code finally} 里）：<b>补偿校验</b>。
     *
     * <h2>2026-10-19 重要修正：不再「没人认领就立刻收账」</h2>
     *
     * <p>旧逻辑是：这一刻没有任何模式调用 {@link #acquire}，就把账本收掉（换回物品）。
     * 它导致两个用户实测症状：</p>
     * <ul>
     *   <li><b>「用一会儿就莫名停止」</b>：背包换出是「这一刻换、下一刻用」，
     *       而下一刻如果因为速度闸门 / 预算用完 / 目标暂时没有，就没有调用 acquire ⇒
     *       它立刻把东西换回去；再下一刻又重新换出来 —— 物品在两处反复横跳，
     *       实际能连续使用的次数被大量抵消。</li>
     *   <li><b>「打开背包就自动回物品栏」</b>：开背包那一下 {@code canRun} 判 false
     *       （界面打开），外面走 {@code resetRuntimeState()} 分支，
     *       本刻确实没有 acquire ⇒ 补偿收尾把东西换回来。</li>
     * </ul>
     *
     * <p><b>现在的规则</b>：账本<b>跨 tick保持</b>，只在下面三种「真正该结束」时归还：</p>
     * <ol>
     *   <li>调用方明确 {@link #release}（各轮次动作结束）；</li>
     *   <li>目标物品变了（{@link #acquire} 里处理）；</li>
     *   <li><b>长时间没人用</b>（超过 {@value #IDLE_RELEASE_TICKS} 刻）—— 兜底防漏，
     *       避免「功能关了但东西还卡在快捷栏」。</li>
     * </ol>
     *
     * <p>这样换出来的物品会稳定留在手上连续使用，只有真正闲置才归还。</p>
     */
    public static void endTick(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        try
        {
            if (hasOpenLedger() == false)
            {
                lastUsedTick = tickCounter;

                return;
            }

            if (claimedThisTick)
            {
                lastUsedTick = tickCounter;

                return;
            }

            // 闲置超过阈值才归还（兜底，不是每刻都收）。
            if (tickCounter - lastUsedTick < IDLE_RELEASE_TICKS)
            {
                return;
            }

            XtweakLog.debug("自动农商", "补偿收尾",
                    "换出的 {} 已闲置 {} 刻没人使用，本 tick 补做换回",
                    wantedItem == null ? "?" : wantedItem.toString(), IDLE_RELEASE_TICKS);

            settle(player, gameMode);
        }
        finally
        {
            // 无论上面哪条分支退出，本刻的「临时切换选中格」都要还原 ——
            // 它没有账本可记，不还原就会把玩家的选中格永久带偏。
            restoreTransientSelection(player);
        }
    }

    /**
     * 账本「闲置多少刻」才自动归还（兜底防漏）。
     *
     * <p>取 100 刻（5 秒）：比任何一次正常的「换出 → 使用」间隔都长得多，
     * 所以不会干扰正常工作；而玩家关掉功能后最多 5 秒物品就回到原位。</p>
     */
    private static final int IDLE_RELEASE_TICKS = 100;

    /** 上一次「账本被认领（有人在用）」的 tick。 */
    private static long lastUsedTick;

    /** 是否还有一笔没换回来的记账。 */
    public static boolean hasOpenLedger()
    {
        return swapMenuSlot >= 0 || restoreSelected >= 0 || offhandSwapMenuSlot >= 0;
    }

    // ==================================================================
    // 取用 / 收尾
    // ==================================================================

    /**
     * 把 {@code item} 拿到手上（主手当前选中格，或副手）。
     *
     * <p><b>只要返回 {@link #RESULT_HELD} 或 {@link #RESULT_SWITCHED}，调用方当刻就能用。</b>
     * 走背包 / 副手换出那条路时，发完点击会立刻校验本地预测，校验通过才算成功 ——
     * 所以不存在「返回了成功、其实手上没有」的情况。</p>
     *
     * @return {@link #RESULT_HELD} / {@link #RESULT_SWITCHED} / {@link #RESULT_MISSING}
     *         （{@link #RESULT_PENDING_SWAP} 当前不再产生，见该常量的说明）
     */
    public static int acquire(LocalPlayer player, MultiPlayerGameMode gameMode, Item item)
    {
        if (player == null || gameMode == null || item == null)
        {
            return RESULT_MISSING;
        }

        claimedThisTick = true;

        Inventory inventory = player.getInventory();

        // 不变量 4：已经拿在手上就什么都不动
        if (inventory.getSelectedItem().is(item))
        {
            return RESULT_HELD;
        }

        // ---- 2026-10-19 新增：副手已经有目标物品也算「拿在手上」----
        //
        // 【为什么必须判】副手是全工程唯一「可以和主手同时持有两样东西」的格子。
        // 少了这一条会留下一个<b>死胡同</b>：账本因为某次 settle 被清掉、
        // 但物品由于那一次反向交换没成功（服务端拒绝 / 抛异常）仍留在副手 ——
        // 此时 {@link #findHotbarSlot} 和 {@link #findMainInventorySlot} 都找不到它
        // （前者只看 0~8，后者只看 9~35），于是 acquire 永远返回 MISSING，
        // 整条流程就此停住，直到玩家手动把副手清空。
        // 玩家看到的就是「用着用着就不动了」。
        // 另外，玩家自己按 F 键把骨粉换到副手时也走这一条，直接可用，不需要我们再动手。
        //
        // 「空手」这个目标要排除掉：{@code ItemStack.EMPTY.is(Items.AIR)} 恒为 true，
        // 不排除就会把「副手是空的」误判成「副手已经拿到了空手」。
        if (item != Items.AIR && player.getOffhandItem().is(item))
        {
            return RESULT_HELD;
        }

        // ---- 2026-10-19 修复「换出来用一会儿就莫名停止 / 打开背包就回背包」----
        //
        // 【旧逻辑】这里无条件 settle()：只要账本还开着就先把东西换回去，再重新换出来。
        //
        // 【为什么是错的】背包换出那条路本来就是「这一刻只换、下一刻才动作」。
        // 于是每两刻就发生一次「换回 → 换出」：
        //   · 换回那一下把物品放回主背包，主手/副手瞬间空了；
        //   · 下一次 acquire 又重新换出来，再消耗一刻。
        // 结果是物品在两处反复横跳，玩家看到的就是「用一小会儿就停」，
        // 而「打开背包就自动回物品栏」正是那次 settle() 的直接后果。
        //
        // 【正确做法】<b>目标没变就别动账本</b>：
        //   · 账本还在、且记的就是同一个物品 ⇒ 说明东西已经换出来了，直接继续用
        //     （返回 RESULT_HELD，让调用方本刻就干活）；
        //   · 目标变了（例如种子→骨粉）⇒ 才需要先收尾再重新换。
        if (hasOpenLedger() && wantedItem == item && holdsItem(player, item))
        {
            // 东西已经在手上，账本无需变动：这一刻直接可用。
            return RESULT_HELD;
        }

        // ---- 2026-10-19 审计修正：目标物品就在快捷栏里 ⇒ 直接切过去用，<b>不动账本</b> ----
        //
        // 【问题】五个模式在同一个 tick 里依次跑（钓鱼 → 喂食 → 剪毛 → 除草 → 农夫），
        // 各自要的物品不同。旧代码只要「目标物品变了」就先 settle 上一笔账 ——
        // 于是「喂食要 A、剪毛要 B、农夫要 C」时，每一段都会把上一段刚换出来的东西
        // 换回去、再把自己要的东西换出来，玩家看到副手 / 快捷栏每刻都在来回闪。
        //
        // 【修法】快捷栏里的东西只需要切一下选中格，完全不该动别人正在持有的账本：
        // 账本继续留着它那件物品（比如副手里的骨粉），这里只临时切主手，
        // 由 {@link #endTick} 在 tick 末尾还原。只有「快捷栏里也没有、必须从背包换」时，
        // 才需要 settle 掉旧账（因为同一时刻只记得住一笔换物账）。
        //
        // 【副手模式为什么还要多一个 hasOpenLedger 条件】副手模式的意义是「把东西换进副手、
        // 主手不动」。如果没账本（副手空着）时也走这条捷径，副手就永远拿不到东西了；
        // 所以只有「副手 / 背包已经被另一笔账占着」时才让这一件走主手，避免把账本顶掉。
        if (item != Items.AIR)
        {
            int hotbarSlot = findHotbarSlot(inventory, item);

            if (hotbarSlot >= 0 && (preferOffhand == false || hasOpenLedger()))
            {
                selectSlotForAction(player, hotbarSlot);

                return RESULT_SWITCHED;
            }
        }

        if (hasOpenLedger())
        {
            settle(player, gameMode);

            // settle 可能因为「当前界面不能发容器点击」而<b>故意不清账</b>（见 settle 的说明）。
            // 这时绝不能继续往下开新账：swapMenuSlot / restoreSelected 会被覆盖，旧账永久丢失。
            if (hasOpenLedger())
            {
                return missing("上一笔记账还没收尾（当前界面不能发容器点击）");
            }
        }

        // ---- 副手模式：**先走副手**，否则等于没开（2026-10-19 用户反馈后重排）----
        //
        // 【用户反馈】「我开了和没开副手交互好像效果是一样的」。
        //
        // 【为什么】旧代码把「快捷栏」判断放在副手之前：只要目标物品在快捷栏里，
        // 就在主手切过去用掉了 —— 副手那条路<b>根本没机会执行</b>。
        // 而种子 / 骨粉通常恰恰就放在快捷栏里，于是副手模式与主手模式表现完全一致。
        //
        // 【现在的规则】副手模式下<b>先问副手</b>：{@link #acquireOffhand} 会把物品
        // <b>从主背包直接送进副手</b>，快捷栏一格都不动、主手也全程不动。
        // 只有副手这条路确实走不通（没开背包换出、界面不让点、背包里没有）时，
        // 才回落到下面的快捷栏 / 主手背包路 —— 回落的唯一目的是别让动作彻底做不了。
        if (preferOffhand)
        {
            int offhandResult = acquireOffhand(player, gameMode, item);

            if (offhandResult != RESULT_MISSING)
            {
                return offhandResult;
            }
        }

        // 「空手」这个目标不能走背包路：SWAP 一个空槽位会把当前手上的东西真的挪进背包。
        // 副手模式下「空手」= 副手是空的（{@link #acquireOffhand} 已经判过）；
        // 走到这里说明副手上有东西，这一刻做不了空手交互。
        if (item == Items.AIR)
        {
            if (preferOffhand)
            {
                return missing("副手上有东西，做不了空手交互");
            }

            int empty = findHotbarSlot(inventory, Items.AIR);

            if (empty < 0)
            {
                return missing("快捷栏里没有空槽位");
            }

            restoreSelected = originalSelected(player);
            selectSlotNow(player, empty);

            return RESULT_SWITCHED;
        }

        // ---- 路 1：快捷栏（当刻可用、当刻可还原）----
        //
        // 主手模式下上面那条捷径已经覆盖了「快捷栏里有」的情况；
        // 这里只剩「副手模式下副手路没走通、但快捷栏里其实有」的兜底（例如副手换装的点击被拒）。
        int hotbar = findHotbarSlot(inventory, item);

        if (hotbar >= 0)
        {
            selectSlotForAction(player, hotbar);

            return RESULT_SWITCHED;
        }

        // ---- 路 2：背包换出（受「通用」分类的总开关控制，默认开）----
        if (allowBackpack == false)
        {
            return missing("没开「从背包中取出物品」总开关");
        }

        if (tickCounter < backpackBlockedUntil)
        {
            return missing("换出失败冷却中（还剩 " + (backpackBlockedUntil - tickCounter) + " 刻）");
        }

        int bag = findMainInventorySlot(inventory, item);

        // 主背包里没有 ⇒ 后面的容器点击一定找不到槽位，早点把原因说清楚，
        // 免得日志里只看到「当前界面不允许发容器点击」这种误导性结论。
        if (bag < 0)
        {
            return missing("主背包里没有该物品");
        }

        // ---- 2026-10-19 修复「以为拿出来了、其实没拿出」----
        // ---- 2026-10-19 第二次修正：撤销上一轮「必须开着背包界面」的错误限制 ----
        //
        // 【上一轮的误判】上一轮我在这里加了「没开背包界面就放弃」，理由是
        // 「服务端只在打开背包界面时才接受容器点击」。<b>那个判断是错的。</b>
        //
        // 【服务端真实判定】javap 实测 handleContainerClick 只有三道门：
        //   ① 包里的 containerId == player.containerMenu.containerId（不等则静默 return）；
        //   ② !isSpectator()；
        //   ③ containerMenu.stillValid(player)。
        // <b>没有任何一条检查「客户端是否开着界面」。</b>
        //
        // 而没开界面时客户端 player.containerMenu 本来就是 inventoryMenu（containerId = 0），
        // 服务端那边同样如此 —— 两边天然一致。
        //
        // 【反证】同工程的「无限鞘翅耐久」换甲走的是<b>同一个</b> handleInventoryMouseClick，
        // 它在空中滑翔（显然没开任何界面）时换甲完全正常（日志里大量
        // 「已发 ServerboundContainerClickPacket」）。既然那条路可行，
        // 「必须开界面」这个前提就不成立。
        //
        // 【真正的约束只剩两条】，都保留在下面的逻辑里：
        //   · 容器 id 必须是背包（开着箱子 / 工作台时不能点）—— 见 canSwapNow；
        //   · 服务端 stateId 不同步时点击会被整份重推覆盖 ⇒ 用本地校验兜住。
        if (canSwapNow(player) == false)
        {
            return missing(player.containerMenu != null
                    && player.containerMenu.containerId != INVENTORY_MENU_ID
                    ? "当前开着的不是背包界面（箱子 / 工作台），不能对着背包点"
                    : "鼠标光标上正拿着东西，先让开这一刻");
        }


        // 换物账本的其余步骤（选牺牲格 / 记账 / 发点击 / 本地校验 / 失败收尾）统一收口到
        // acquireMainHandFromBag：快捷栏谓词版（acquireHotbar）的背包通道也复用它。
        return acquireMainHandFromBag(player, gameMode, bag, item, stack -> stack.is(item));
    }

    /**
     * <b>主手模式的「背包换出」通道</b>：把主背包第 {@code bagSlot} 格的物品 SWAP 到某个
     * 「可以牺牲」的快捷栏格，并立刻把选中格切过去。
     *
     * <p>调用方已经判过 {@code allowBackpack}、失败冷却与「主背包里确实有这一格」；
     * 这里只负责「能不能发点击 → 记账 → 发点击 → 本地校验 → 失败收尾」。</p>
     *
     * <h2>为什么 SWAP 之后要本地校验</h2>
     *
     * <p>服务端可能因为 stateId 不同步拒掉这次点击，而客户端 {@code handleInventoryMouseClick}
     * 会先做本地预测 —— 我们无法同步确认服务端结果，但<b>能确认本地这一刻</b>：
     * 换完后牺牲格仍不是目标物品，就说明点击没生效 ⇒ 立刻收尾、返回 MISSING，
     * 绝不返回成功骗调用方（否则调用方会拿着错误的东西原地空挥）。</p>
     *
     * @param bagSlot 主背包 Inventory 索引（9~35）
     * @param wanted  换出来的物品（写进账本，收尾时按它验身份）
     * @param matcher 点击后对「牺牲格」的校验谓词：按物品身份取物就是 {@code stack.is(wanted)}，
     *                按条件挑物品（例如「耐久 &gt; 1 的鱼竿」）则传对应的谓词
     */
    private static int acquireMainHandFromBag(LocalPlayer player, MultiPlayerGameMode gameMode,
            int bagSlot, Item wanted, java.util.function.Predicate<ItemStack> matcher)
    {
        Inventory inventory = player.getInventory();

        if (canSwapNow(player) == false)
        {
            return missing(player.containerMenu != null
                    && player.containerMenu.containerId != INVENTORY_MENU_ID
                    ? "当前开着的不是背包界面（箱子 / 工作台），不能对着背包点"
                    : "鼠标光标上正拿着东西，先让开这一刻");
        }

        // ---- 选一个「可以牺牲」的快捷栏格（用户配置：6,7,8,9 这种格式）----
        //
        // 只挑空格，绝不顶掉玩家手上的东西；找不到空格就<b>不执行</b>这次换出。
        // 另外要避开「当前账本正在用的那一格」：即使那笔账因为界面原因暂时收不了尾，
        // 也不能把新物品塞进它正在用的格子。
        int sacrifice = chooseSacrificeSlot(inventory, swapButton);

        if (sacrifice < 0)
        {
            // 「白名单为空 ⇒ 任意空格」/「白名单非空 ⇒ 只在这些格子里找空格」都找不到空格。
            // 旧实现会退回当前选中格（把玩家手上的工具顶进背包）—— 用户实测的回归就是它，
            // 所以这里宁可这一刻不换，也不动玩家的快捷栏。
            return missing(allowedHotbarSlots.isEmpty()
                    ? "快捷栏没有空格，不能从背包换出物品（腾出一格即可）"
                    : "「允许换出的槽位」都被占着，不能从背包换出物品（腾出一格或调整白名单）");
        }

        // toMenuSlot 找不到会返回 -1（容器不暴露玩家背包槽时），绝不能拿 -1 去发点击。
        int targetMenu = toMenuSlot(player, bagSlot);

        if (targetMenu < 0)
        {
            return missing("背包第 " + bagSlot + " 格在当前界面里找不到对应槽位");
        }

        // ⚠ 这里必须真的把槽位写进账本：下面的点击用 swapMenuSlot，settle() 也靠它做反向 SWAP。
        // 少这一行 = 点击目标为 -1 → 必然失败，表现为「开了从背包换出也永远不取」。
        restoreSelected = originalSelected(player);
        swapMenuSlot = targetMenu;
        swapButton = sacrifice;
        wantedItem = wanted;
        swapRestoreOffhand = restoreOffhand;
        markLedgerOwner();

        try
        {
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, swapMenuSlot, swapButton,
                    ClickType.SWAP, player);

            // SWAP 之后必须把选中槽切到「目标物品真正落到的那个格」—— 也就是牺牲格
            // {@code swapButton}，因为 SWAP 的语义就是「菜单里的那一格 ↔ 快捷栏第 button 格」。
            selectSlotNow(player, swapButton);

            if (matcher.test(inventory.getItem(swapButton)) == false)
            {
                XtweakLog.once("farmHotbar.swapNotApplied", "自动农商", "从背包换出物品",
                        "换槽点击发出后目标格仍是 {}（期望 {}）—— 服务端可能拒绝了这次 SWAP，"
                                + "这一轮放弃从背包换出，避免「以为换出来了、其实没换」",
                        inventory.getItem(swapButton).getItem(), wanted);

                settle(player, gameMode);
                backpackBlockedUntil = tickCounter + BACKPACK_FAILURE_COOLDOWN_TICKS;

                return missing("换槽点击发出后目标格仍是 "
                        + inventory.getItem(swapButton < 0 ? 0 : swapButton).getItem()
                        + "（服务端可能拒绝了这次 SWAP，冷却 "
                        + BACKPACK_FAILURE_COOLDOWN_TICKS + " 刻后重试）");
            }
        }
        catch (RuntimeException e)
        {
            XtweakLog.warn("自动农商", "从背包换出物品",
                    "容器点击抛异常，改为走统一收尾（不直接清账）: {}", e.toString());

            // 【2026-10-20 按经验库 sm-07 / net-02 修正】
            //
            // 旧实现这里直接 clearLedger()：账本一清、物品却可能<b>已经被服务端换走</b>
            // （异常可能抛在本地预测阶段，而包已经发出去了）⇒ 之后没有任何流程知道要换回，
            // 物品永久错位在快捷栏、玩家原先那格的工具留在背包。
            //
            // 正确做法：**统一收口到 settle()** —— 它会做反向 SWAP 尝试恢复；
            // 并且 settle 在「当前界面不能发容器点击」时会<b>故意不清账</b>，
            // 把恢复留给下一个能发点击的 tick（这就是"所有失败出口唯一恢复函数"）。
            // 选中格还原也由 settle 内部完成，这里不再重复。
            settle(player, gameMode);
            backpackBlockedUntil = tickCounter + BACKPACK_FAILURE_COOLDOWN_TICKS;

            return missing("容器点击抛异常：" + e);
        }

        lastUsedTick = tickCounter;

        // 本地校验已经确认目标格真的换成功了，当刻即可使用。
        return RESULT_SWITCHED;
    }

    /**
     * <b>副手模式的取物通道</b>：把 {@code item} 送进副手，<b>不占用快捷栏任何一格</b>。
     *
     * <h2>两条路，优先「从背包直达副手」</h2>
     *
     * <ol>
     *   <li><b>物品在主背包里</b>（首选）：对该格发
     *       {@code handleInventoryMouseClick(0, 那一格, 40, SWAP)} —— 原版背包界面里按 F 键
     *       就是这条。它交换的是「<b>背包那一格 ↔ 副手</b>」，所以物品<b>从背包直接落到副手</b>，
     *       快捷栏一格都不动。这正是用户要的效果（「我想的副手交互是不取到快捷栏的，
     *       直接从背包到副手，快捷栏没有变化」）。</li>
     *   <li><b>物品只在快捷栏里</b>：发原版 <b>F 键</b>那个包
     *       （{@code ServerboundPlayerActionPacket(SWAP_ITEM_WITH_OFFHAND)}）。
     *       它交换的是「<b>当前选中格 ↔ 副手</b>」，所以那一格会变成原来的副手物品。
     *       这种情况无法避免动快捷栏 —— 东西本来就在快捷栏里。</li>
     * </ol>
     *
     * <h2>为什么不再要求「副手必须是空的」</h2>
     *
     * <p>旧代码有一道 {@code player.getOffhandItem().isEmpty()} 的硬门槛：副手里放着盾牌 / 火把时
     * 副手这条路直接被跳过，于是又退回主手换快捷栏 —— 用户看到的「开了和没开一样」，
     * 一半原因就是这个。现在允许<b>暂时把副手原来的东西寄存到背包那一格里</b>
     * （那次 SWAP 本来就是互换），用完由 {@link #restoreOffhand} 决定要不要换回来。</p>
     *
     * @return {@link #RESULT_HELD} / {@link #RESULT_SWITCHED} / {@link #RESULT_MISSING}
     */
    private static int acquireOffhand(LocalPlayer player, MultiPlayerGameMode gameMode, Item item)
    {
        Inventory inventory = player.getInventory();

        // 「空手」= 副手是空的。副手已经有东西时没法做空手交互，直接说清楚。
        if (item == Items.AIR)
        {
            return player.getOffhandItem().isEmpty()
                    ? RESULT_HELD
                    : missing("副手上有东西，做不了空手交互");
        }

        int bag = findMainInventorySlot(inventory, item);

        // ---- 首选：背包 → 副手（快捷栏一格都不动）----
        //
        // 这一段落不进去时不要急着返回 MISSING：物品可能同时也在快捷栏里，
        // 而「F 键风格」根本不碰背包 —— 让它兜底比直接放弃有用得多。
        // 所以先把「背包这条路为什么不行」记下来，只有当快捷栏也没有时才把它当结论。
        String bagBlockedReason = null;

        if (bag < 0)
        {
            bagBlockedReason = "主背包里没有该物品";
        }
        else if (allowBackpack == false)
        {
            bagBlockedReason = "没开「从背包中取出物品」总开关 —— 副手模式需要它才能从背包取东西";
        }
        else if (tickCounter < backpackBlockedUntil)
        {
            bagBlockedReason = "换出失败冷却中（还剩 " + (backpackBlockedUntil - tickCounter) + " 刻）";
        }
        else if (canSwapNow(player) == false)
        {
            bagBlockedReason = player.containerMenu != null
                    && player.containerMenu.containerId != INVENTORY_MENU_ID
                    ? "当前开着的不是背包界面（箱子 / 工作台），不能对着背包点"
                    : "鼠标光标上正拿着东西，先让开这一刻";
        }
        else
        {
            int offhandMenu = toMenuSlot(player, bag);

            // 找不到（返回 -1）时绝不发点击：-1 会命中一个不存在的槽位。
            if (offhandMenu < 0)
            {
                bagBlockedReason = "背包第 " + bag + " 格在当前界面里找不到对应槽位";
            }
            else
            {
                return swapBagSlotToOffhand(player, gameMode, offhandMenu, item);
            }
        }

        // ---- 退而求其次：物品在快捷栏里 ⇒ 原版 F 键风格 ----
        //
        // 这条交换的是「当前选中格 ↔ 副手」，所以必须先把选中格摆到物品那一格。
        // 它与「背包换出」无关（不碰背包），因此不受 allowBackpack 限制。
        int hotbarSlot = findHotbarSlot(inventory, item);

        if (hotbarSlot < 0)
        {
            // 两条路都走不通：把背包那条的具体原因说出来（更有信息量）。
            return missing(bagBlockedReason != null ? bagBlockedReason : "快捷栏和主背包里都没有该物品");
        }

        restoreSelected = originalSelected(player);
        selectSlotNow(player, hotbarSlot);

        wantedItem = item;
        swapOffhand = true;
        swapOffhandHotkeyStyle = true;
        swapRestoreOffhand = restoreOffhand;
        markLedgerOwner();

        // 把「取物品的那一格」也记下来：F 键换副手交换的是「当前选中格 ↔ 副手」，
        // 收尾时要先把选中格精确摆回这一格，反向交换才对准目标
        // （玩家中途滚轮换过槽位也不会把别的格子的东西拖进副手）。
        swapButton = hotbarSlot;

        try
        {
            swapHandsHotkeyStyle(player);

            if (player.getOffhandItem().is(item) == false)
            {
                XtweakLog.once("farmHotbar.offhandHotkeyNotApplied", "自动农商", "换到副手",
                        "F 键风格换副手后副手仍是 {}（期望 {}）—— 这一轮放弃",
                        player.getOffhandItem().getItem(), item);

                settle(player, gameMode);

                return missing("F 键风格换副手后副手仍是 "
                        + player.getOffhandItem().getItem());
            }
        }
        catch (RuntimeException e)
        {
            // 同上（sm-07）：不直接清账，交给统一收尾尝试恢复。
            settle(player, gameMode);

            return missing("F 键换副手抛异常：" + e);
        }

        lastUsedTick = tickCounter;

        return RESULT_SWITCHED;
    }

    /**
     * <b>副手换装（容器点击风格）</b>：对「主背包那一格」发一次 {@code SWAP + button 40}，
     * 把物品直接送进副手，然后再做本地校验。
     *
     * <p>SWAP 是「背包那一格 ↔ 副手」的互换，所以副手原来的东西会寄存在那一格里；
     * 收尾时对同一格再点一次就能一起倒回去（见 settle 的副手分支）。</p>
     *
     * <p>前置条件（{@code allowBackpack} / 失败冷却 / {@code canSwapNow} / {@code toMenuSlot}）
     * 由调用方判好，这里的 {@code menuSlot} 必须是合法的菜单槽位。</p>
     *
     * @return {@link #RESULT_SWITCHED} 或 {@link #RESULT_MISSING}（失败原因已写进 lastMissingReason）
     */
    private static int swapBagSlotToOffhand(LocalPlayer player, MultiPlayerGameMode gameMode,
            int menuSlot, Item wanted)
    {
        offhandSwapMenuSlot = menuSlot;
        wantedItem = wanted;
        swapOffhand = true;
        swapOffhandHotkeyStyle = false;
        swapRestoreOffhand = restoreOffhand;
        markLedgerOwner();

        try
        {
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, offhandSwapMenuSlot,
                    OFFHAND_SWAP_BUTTON, ClickType.SWAP, player);

            if (player.getOffhandItem().is(wanted) == false)
            {
                XtweakLog.once("farmHotbar.offhandNotApplied", "自动农商", "换到副手",
                        "副手换装点击发出后副手仍是 {}（期望 {}）—— 服务端可能拒绝了这次 SWAP，"
                                + "冷却 {} 刻后重试",
                        player.getOffhandItem().getItem(), wanted,
                        BACKPACK_FAILURE_COOLDOWN_TICKS);

                settle(player, gameMode);
                backpackBlockedUntil = tickCounter + BACKPACK_FAILURE_COOLDOWN_TICKS;

                return missing("副手换装点击发出后副手仍是 "
                        + player.getOffhandItem().getItem());
            }
        }
        catch (RuntimeException e)
        {
            // 同上（sm-07）：不直接清账，交给统一收尾尝试恢复。
            settle(player, gameMode);
            backpackBlockedUntil = tickCounter + BACKPACK_FAILURE_COOLDOWN_TICKS;

            return missing("副手换装点击抛异常：" + e);
        }

        lastUsedTick = tickCounter;

        return RESULT_SWITCHED;
    }

    /**
     * <b>本刻手上拿到的目标物品有多少个</b>（2026-10-19 新增，采纳外部优秀实现的做法）。
     *
     * <h2>为什么需要它</h2>
     *
     * <p>旧实现只回「成功 / 失败 / 待办」三态，调用方<b>不知道够不够用</b>。
     * 例子：背包里只剩 1 个种子，换出来种下 1 颗就没了，但代码仍以为「有种子」，
     * 于是后续每一刻都重复「换出 → 用掉 → 换回」，既低效又容易和服务端 stateId 打架。
     * 外部那份实现（HandRestock.restock）就是返回数量的 —— 我们采纳这一点。</p>
     *
     * <p>创造模式下原版会「无限补货」，所以按 64 计（与外部实现一致）。</p>
     *
     * @param player 玩家
     * @param item   目标物品
     * @return 手上该物品的堆叠数量；手上没有返回 0
     */
    public static int heldCount(LocalPlayer player, Item item)
    {
        if (player == null || item == null)
        {
            return 0;
        }

        // ---- 2026-10-19 修正：两只手都查，不依赖 swapOffhand 标志 ----
        //
        // 【上一版的 bug】这里原本是
        //     swapOffhand ? getOffhandItem() : getMainHandItem()
        // 也就是只看「这一笔记账用的是哪只手」。但状态机是这样的：
        //   acquire() 换出（设好 swapOffhand）
        //   → 动作循环里反复 heldCount()
        //   → 而下一次 acquire() 可能先 settle() 清账，swapOffhand 归 false
        // 于是标志与「东西现在实际在哪只手上」脱节，heldCount 恒回 0，
        // 调用方（催熟循环）就以为「骨粉用完」而立刻 return ——
        // 这正是「骨粉完全不催熟」的根因。
        //
        // 改成直接查两只手：哪只手拿着目标物品就取哪只手的数量。
        // 与实际状态永远一致，也与「副手 / 主手模式」无关。
        ItemStack main = player.getMainHandItem();

        if (main.isEmpty() == false && main.is(item))
        {
            return player.isCreative() ? 64 : main.getCount();
        }

        ItemStack off = player.getOffhandItem();

        if (off.isEmpty() == false && off.is(item))
        {
            return player.isCreative() ? 64 : off.getCount();
        }

        return 0;
    }

    /** {@link #heldCount} 的布尔版：手上还有没有可用的目标物品。 */
    public static boolean stillHolding(LocalPlayer player, Item item)
    {
        return heldCount(player, item) > 0;
    }

    /**
     * 物品现在是不是在<b>任意一只手上</b>（主手或副手）。
     *
     * <p>与 {@link #heldCount} 同一套「两只手都查」的判据 —— 因为换出可能是
     * 「换到主手当前选中格」也可能是「换到副手」，而后续动作可能按
     * {@code InteractionHand} 用任一只手。</p>
     */
    private static boolean holdsItem(LocalPlayer player, Item item)
    {
        return heldCount(player, item) > 0;
    }
/**
     * 现在能不能发「换槽」容器点击。
     *
     * <p><b>判据只有两条</b>（与服务端 handleContainerClick 的校验对齐）：</p>
     * <ol>
     *   <li>玩家的 containerMenu 是背包（containerId = 0）——
     *       开着箱子 / 工作台时这一条不成立，点击会落到那个容器上，绝不能发；</li>
     *   <li>没有界面挡着同一格（否则会和玩家手动操作抢槽）。</li>
     * </ol>
     *
     * <p><b>刻意不要求「必须开着背包界面」</b>：没开界面时
     * player.containerMenu 就是 inventoryMenu，服务端同样如此，
     * 点击完全有效 —— 同工程的鞘翅换甲就是这么工作的
     * （它在滑翔中、没有任何界面，换甲照样正常）。</p>
     */
    private static boolean canSwapNow(LocalPlayer player)
    {
        if (player == null || player.containerMenu == null)
        {
            return false;
        }

        if (player.containerMenu.containerId != INVENTORY_MENU_ID)
        {
            // 开着箱子 / 工作台：点击会落到那个容器上，绝不能发。
            return false;
        }

        return isPlayerBusyWithScreen(player) == false;
    }

    /**
     * 界面开着时，这一刻要不要「让开」。
     *
     * <p><b>2026-10-24 修正：不再「任何界面 ⇒ 让开」</b>。旧实现只要
     * {@code minecraft.screen != null} 就返回 true（哪怕只是打开背包看一眼），
     * 于是「一开背包功能就停」—— 这是用户点名要修的那条。</p>
     *
     * <p>现在与 {@code ArmorSlotSwap.canClick} 同口径：</p>
     * <ul>
     *   <li>{@code screen == null} ⇒ 不忙（允许换物）；</li>
     *   <li>真正的别的容器（{@code containerMenu != inventoryMenu}，例如箱子 / 工作台 /
     *       创造物品栏）⇒ 忙 —— 点击会落到那个容器上，绝不能发；</li>
     *   <li>光标（{@code containerMenu.getCarried()}）里有物品 ⇒ 忙 —— 玩家正在拖拽，
     *       这一刻必须让开（<b>用户明确要求保持这一条</b>，不放宽）；</li>
     *   <li>其它界面（背包 / 聊天 / ESC 菜单 / 设置）不替换 {@code containerMenu}，
     *       光标又是空的 ⇒ 不忙。</li>
     * </ul>
     */
    private static boolean isPlayerBusyWithScreen(LocalPlayer player)
    {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();

        if (minecraft == null || minecraft.screen == null)
        {
            return false;
        }

        // 真正的别的容器：containerMenu 已被替换，本地点击 / 服务端都会按那个菜单解释槽位索引。
        // 用「就是不是 player.inventoryMenu」判，比 containerId == 0 更可靠 ——
        // 创造模式的 ItemPickerMenu 的 containerId 也是 0，但它不是背包菜单。
        if (player.containerMenu != player.inventoryMenu)
        {
            return true;
        }

        return player.containerMenu.getCarried().isEmpty() == false;
    }

    /**
     * 按谓词取物：<b>手上 → 快捷栏 → 主背包</b>。
     *
     * <p>给「需要挑一根还有耐久的鱼竿」这种情况用 —— {@link #acquire} 是按物品身份找的，
     * 表达不了「快捷栏里耐久 &gt; 1 的那一根」。</p>
     *
     * <h2>2026-10-19 审计修正：补上主背包通道</h2>
     *
     * <p>旧实现只找快捷栏，于是「从背包中取出物品」总开关（默认开）完全是
     * 空转配置 —— 鱼竿只在主背包时自动钓鱼会一直报「快捷栏里没有鱼竿」。
     * 这里复用 {@link #acquireMainHandFromBag}：与按物品身份取物的背包通道完全同一套
     * 记账 / 点击 / 本地校验 / 失败收尾。</p>
     *
     * <p>副手侧仍只保留「副手已经有匹配物品 ⇒ HELD」：这个入口还被「精确台阶破坏」共用，
     * 不能因为农商这边开着副手模式就把它要用的台阶挪进副手（那会破坏它「换完读主手选中格」的假设）。</p>
     *
     * @return {@link #RESULT_HELD} / {@link #RESULT_SWITCHED} / {@link #RESULT_MISSING}
     */
    public static int acquireHotbar(LocalPlayer player, MultiPlayerGameMode gameMode,
            java.util.function.Predicate<ItemStack> matcher)
    {
        if (player == null || gameMode == null || matcher == null)
        {
            return RESULT_MISSING;
        }

        claimedThisTick = true;

        Inventory inventory = player.getInventory();

        if (matcher.test(inventory.getSelectedItem()))
        {
            return RESULT_HELD;
        }

        // 副手已经有符合条件的东西也算「拿在手上」（理由同 acquire：副手是唯一
        // 能与主手同时持有两样东西的格子，漏判会留下「手上明明有、却永远说没有」的死胡同）。
        if (matcher.test(player.getOffhandItem()))
        {
            return RESULT_HELD;
        }

        // 快捷栏里就有 ⇒ 只切选中格，不动 swap 账本（与 acquire 同一条规则：
        // 同一刻里别的模式可能正持着一笔换物账，不能为了切个格把它 settle 掉）。
        int hotbar = findHotbarSlotMatching(inventory, matcher);

        if (hotbar >= 0)
        {
            selectSlotForAction(player, hotbar);

            return RESULT_SWITCHED;
        }

        if (hasOpenLedger())
        {
            settle(player, gameMode);

            if (hasOpenLedger())
            {
                return missing("上一笔记账还没收尾（当前界面不能发容器点击）");
            }
        }

        // ---- 主背包通道 ----
        if (allowBackpack == false)
        {
            return missing("没开「从背包中取出物品」总开关");
        }

        if (tickCounter < backpackBlockedUntil)
        {
            return missing("换出失败冷却中（还剩 " + (backpackBlockedUntil - tickCounter) + " 刻）");
        }

        int bag = findMainInventorySlotMatching(inventory, matcher);

        if (bag < 0)
        {
            return missing("主背包里没有符合条件的物品");
        }

        Item wanted = inventory.getItem(bag).getItem();

        return acquireMainHandFromBag(player, gameMode, bag, wanted, matcher);
    }

    /**
     * 按<b>优先级列表</b>从快捷栏里挑一格 ——  {@code 喂食模式.findBestFood} 的同款语义。
     *
     * <p>与 {@link #acquireHotbar} 的区别：候选是「一组物品」，按给定顺序挑。
     * 调用方把<b>手上已经拿着的那一个</b>放在列表最前面就等价于「不变量 4」（已经拿在手上就
     * 一个槽都不动）；手上有同一物品堆的任何一个都算命中
     * （{@link ItemStack#is(Item)} 的语义与 {@code stack.getItem() == bestFood} 一致）。</p>
     *
     * <p><b>为什么需要它</b>：喂食时会主动切到「快捷栏里任意一种该动物爱吃的食物」，
     * 而不是只认手上那一个。它挑「离当前槽位最近」的那一格，本工程改成挑<b>按调用方给的
     * 优先级最先命中的那一格</b> —— 同样「手上拿着就直接用」，但选择更可预期。</p>
     *
     * @return {@link #RESULT_HELD} / {@link #RESULT_SWITCHED} / {@link #RESULT_MISSING}
     */
    public static int acquireAnyHotbar(LocalPlayer player, MultiPlayerGameMode gameMode, java.util.List<Item> items)
    {
        if (player == null || gameMode == null || items == null || items.isEmpty())
        {
            return RESULT_MISSING;
        }

        claimedThisTick = true;

        Inventory inventory = player.getInventory();
        ItemStack selected = inventory.getSelectedItem();

        // 先把「手上已经是候选之一」这条不变量判掉（主手 → 副手，理由同 acquire）
        for (Item item : items)
        {
            if (item != null && item != Items.AIR && selected.is(item))
            {
                return RESULT_HELD;
            }
        }

        ItemStack offhand = player.getOffhandItem();

        for (Item item : items)
        {
            if (item != null && item != Items.AIR && offhand.is(item))
            {
                return RESULT_HELD;
            }
        }

        // 快捷栏里就有 ⇒ 只切选中格，不动 swap 账本（与 acquire / acquireHotbar 同一规则）。
        for (Item item : items)
        {
            if (item == null || item == Items.AIR)
            {
                continue;
            }

            int slot = findHotbarSlot(inventory, item);

            if (slot >= 0)
            {
                selectSlotForAction(player, slot);

                return RESULT_SWITCHED;
            }
        }

        if (hasOpenLedger())
        {
            settle(player, gameMode);

            if (hasOpenLedger())
            {
                return missing("上一笔记账还没收尾（当前界面不能发容器点击）");
            }
        }

        // ---- 2026-10-19 审计修正：副手 + 主背包两个通道 ----
        //
        // 旧实现只找快捷栏；「喂食」这种「候选是一组物品」的取物一旦只落在背包里就永远取不到。
        if (allowBackpack == false)
        {
            return missing("没开「从背包中取出物品」总开关");
        }

        if (tickCounter < backpackBlockedUntil)
        {
            return missing("换出失败冷却中（还剩 " + (backpackBlockedUntil - tickCounter) + " 刻）");
        }

        // 副手模式：优先「背包那一格直达副手」，快捷栏一格都不动。
        if (preferOffhand && canSwapNow(player))
        {
            for (Item item : items)
            {
                if (item == null || item == Items.AIR)
                {
                    continue;
                }

                int bag = findMainInventorySlot(inventory, item);

                if (bag < 0)
                {
                    continue;
                }

                int menu = toMenuSlot(player, bag);

                if (menu >= 0)
                {
                    return swapBagSlotToOffhand(player, gameMode, menu, item);
                }
            }
        }

        // 主手模式（或副手路走不通）：主背包 → 牺牲格 → 主手。
        for (Item item : items)
        {
            if (item == null || item == Items.AIR)
            {
                continue;
            }

            int bag = findMainInventorySlot(inventory, item);

            if (bag >= 0)
            {
                return acquireMainHandFromBag(player, gameMode, bag, item, stack -> stack.is(item));
            }
        }

        return missing("快捷栏和主背包里都没有候选物品");
    }

    /**
     * 动作做完（或决定不做）后调用：<b>视情况</b>收尾。
     *
     * <h2>2026-10-19 修正：不再无条件 settle</h2>
     *
     * <p>旧实现直接 {@code settle()}，而它在每个轮次的 {@code finally} 里被调用，
     * 于是<b>每一刻都把换出来的物品换回去</b>。背包换出那条路是「这一刻换、下一刻用」，
     * 换回后下一刻又要重新换上 —— 玩家看到的就是「用一小会儿就停」
     * 「打开背包物品自动回背包」。</p>
     *
     * <p><b>现在只在「真的不该继续持有」时归还</b>：</p>
     * <ul>
     *   <li>手上<b>已经没有</b>目标物品（用光了）⇒ 归还；</li>
     *   <li>目标物品<b>是空的</b>（{@code wantedItem == null}，从未换出过）⇒ 无需动作；</li>
     *   <li>否则<b>保持账本</b>，让物品留在手上继续用 —— 归还交给
     *       {@link #endTick} 的闲置兜底或下一次目标变更。</li>
     * </ul>
     *
     * <p>这样「换出一次 → 连续使用多刻 → 用完才归还」的语义才成立。</p>
     */
    public static void release(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (hasOpenLedger() == false)
        {
            return;
        }

        // 手上还有目标物品、并且它还在**这笔账管理的那只手 / 那一格**上 ⇒ 不归还（继续保持）。
        //
        // 2026-10-19 审计修正：旧判据只管「两只手里任意一只还拿着这件物品」，太宽 ——
        // 副手账本里的东西吃光后，如果主手恰好还拿着同一种东西（例如用主手快捷栏捷径
        // 继续用了一阵），这里会误判成「还在用」而一直不结算：副手一直空着、
        // 当初寄存到背包里的盾牌 / 工具也一直不回来，直到停止作业 100 刻。
        if (wantedItem != null && player != null && ledgerItemStillInPlace(player, wantedItem))
        {
            lastUsedTick = tickCounter;

            return;
        }

        settle(player, gameMode);
    }

    /**
     * 某一刻<b>确认没有任何目标</b>时调用：把「本功能 / 本子流程」的账本<b>立刻收掉</b>。
     *
     * <h2>为什么需要它（2026-10-19 用户实机回归）</h2>
     *
     * <p>{@link #release} 的语义是「手上还拿着就继续留着」，用来支持「换出一次 → 连续使用多刻」。
     * 但模式在<b>没有目标</b>的那些 tick里如果还每刻调用 {@code acquire}（例如周围没有羊也去拿剪刀、
     * 没有动物也去拿食物），就会变成：{@code acquire} 把物品留在手上 → {@code release} 认为
     * 「还在用」而保留账本 → 下一刻继续 {@code acquire}…… 账本永远不结算，
     * 副手就永远不还原、被寄存的盾牌 / 工具永远卡在背包里。</p>
     *
     * <p>正确做法是「没有目标时绝不取物」（各模式已改成先扫目标再取物），
     * 而本方法负责补上第二种情况：<b>目标刚才还有、这一刻没了</b> ——
     * 这时必须打破「还拿着就保留」的循环，立刻把本模式这件物品的账本结算掉。</p>
     *
     * <p><b>为什么按 owner 而不是按物品匹配</b>：不同功能会用到同一种物品
     * （小麦种子既是农夫的种子、也是鸡的饲料），只按物品判断会把别人的账本收掉、
     * 造成每刻「收掉 → 重新换出」的来回倒腾。开账时记下的 owner 能精确区分。</p>
     *
     * @param owner 由 Controller 传入的功能 / 子流程编号；只有当前账本的 owner 与它相同才结算
     */
    public static void releaseNoTarget(LocalPlayer player, MultiPlayerGameMode gameMode, int owner)
    {
        if (hasOpenLedger() == false || owner == 0 || ledgerOwner != owner)
        {
            return;
        }

        settle(player, gameMode);
    }

    /**
     * <b>立即收尾</b>：不管账本里的东西是不是还拿在手上 / 还在那一格，都<b>当 tick 换回去</b>。
     *
     * <h2>为什么需要它（2026-10-24，「离开农田 / 目标消失后不还原」）</h2>
     *
     * <p>{@link #release} 的语义是「手上还拿着就继续留着」，这是为了支持「换出一次 →
     * 连续使用多刻」。但它有代价：只要目标物品还在手上 / 副手里，账本就永远不会自己结算。
     * 玩家<b>离开农田 / 目标消失 / 关掉功能</b>之后，那些已经没用的种子 / 食物 / 剪刀 /
     * 骨粉仍然被「还拿着」判据保着，靠 {@link #endTick} 的 {@code 100} 刻闲置兜底才慢慢归还
     * （副手最明显：被寄存的盾牌 / 工具要等 5 秒才回来，期间功能看着像「卡住了」）。
     * 真正该做的是：<b>控制器一旦判定「这一刻不再干活」，就在同一 tick 把账收掉</b> ——
     * 现场还原不会比下一刻更危险，反而避免了「下一刻玩家已经走远 / 换了物品」时
     * 账本里的槽位索引对不上的问题。</p>
     *
     * <p>{@link #releaseNoTarget(LocalPlayer, MultiPlayerGameMode, int)} 只能按 owner 收
     * 「自己那一笔」；而「停止工作 / 玩家离开」时不一定知道 / 还在乎是哪个子流程开的账，
     * 所以这里不按 owner 过滤，直接复用 {@link #settle} 把当前<b>唯一</b>那笔账
     * （主手背包换出 / 副手换出 / 剪毛都记在同一份账本里）收干净。账本本身同一时刻只有一笔，
     * 不需要知道 owner。</p>
     *
     * <p>{@code settle} 自带两条保护：真正别的容器开着（点击会被服务端按别的菜单解释）、
     * 或光标里有物品（玩家在拖拽）时它<b>不会</b>清账，本方法因此可以每 tick 安全调用，
     * 条件一放开就会在那一 tick 真正收尾。</p>
     *
     * <p>调用点：{@code FarmAutomationController.onClientTick()} 里
     * {@code canRun == false} 的那条路径（功能全关 / 玩家离开 / 死亡 / 真正的容器界面）每 tick 一次。</p>
     */
    public static void releaseImmediately(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (hasOpenLedger() == false)
        {
            return;
        }

        settle(player, gameMode);
    }

    /**
     * <b>续期</b>：告诉账本「我还在用，别按闲置把我收掉」。
     *
     * <h2>为什么需要它</h2>
     *
     * <p>{@link #endTick} 有一条「闲置超过 {@value #IDLE_RELEASE_TICKS} 刻就兜底归还」的规则。
     * 农商的每次动作都在几刻内重新 {@code acquire}，所以不会触发；但**活塞强制破坏**不一样：
     * 它取一次材料（活塞 / 拉杆 / 火把 / 附着方块）后要挖 10~200 刻的活塞，
     * 期间不会再取物。于是账本会被「闲置兜底」在 MINE 中途收掉 —— 表现是材料突然回背包、
     * 选中格被切走，紧接着替换活塞就找不到了。</p>
     *
     * <p>所以借用账本的功能在会话期间（每 tick 都行，只是刷新一个 long）调一次本方法即可。
     * 它<b>不动任何物品、也不认领本刻</b>（不会让装备类功能误以为农商在动手）。
     * 只有 {@code owner} 与当前账本一致时才续期，绝不顺带延长别人的账。</p>
     */
    public static void keepAlive(int owner)
    {
        if (hasOpenLedger() && owner != 0 && ledgerOwner == owner)
        {
            lastUsedTick = tickCounter;
        }
    }

    /**
     * 账本要用的物品是不是还在<b>这笔账管理的那只手 / 那一格</b>上。
     *
     * <ul>
     *   <li>副手账本：应该在副手（副手空了 = 用完了，该结算）；</li>
     *   <li>主手背包账本：应该在牺牲格（{@link #swapButton}）或主手当前格上；</li>
     *   <li>只是临时切选中格的记账（{@code wantedItem == null}）：不适用（调用方会直接结算）。</li>
     * </ul>
     */
    private static boolean ledgerItemStillInPlace(LocalPlayer player, Item item)
    {
        if (swapOffhand)
        {
            return player.getOffhandItem().is(item);
        }

        if (swapButton >= 0 && player.getInventory().getItem(swapButton).is(item))
        {
            return true;
        }

        return player.getMainHandItem().is(item);
    }

    /**
     * 收尾：把选中槽还原、把背包换出的那一次 SWAP 反向做回去。
     *
     * <p><b>幂等且有界</b>：每种动作最多做一次，做完立刻清账；无论中间哪一步抛异常，
     * 都在 {@code finally} 里清账，绝不留下「记账还在但动作没做」而让下一 tick 重复换槽。</p>
     */
    private static void settle(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (hasOpenLedger() == false)
        {
            return;
        }

        int menuSlot = swapMenuSlot;
        int button = swapButton;
        int selected = restoreSelected;
        int offhandSlot = offhandSwapMenuSlot;
        boolean wasOffhand = swapOffhand;
        boolean wasHotkeyStyle = swapOffhandHotkeyStyle;
        Item wanted = wantedItem;

        // ---- 2026-10-19 修正：开不了枪的时候不要清账 ----
        //
        // settle 的三条收尾路径里有两条靠容器点击，而容器点击要求「当前 containerMenu 就是背包」。
        // 玩家开着箱子 / 工作台时，客户端 {@code MultiPlayerGameMode.handleInventoryMouseClick}
        // 第一步就 warn 并 return（不发包、也没有本地预测），可是旧代码在<b>这之前</b>
        // 就已经 {@link #clearLedger()} 了 —— 于是账本没了、物品却还在错位状态：
        // 换出来的东西留在手上、被顶掉的那件留在背包，之后没有任何流程知道该把它换回去。
        // 玩家看到的是「开着箱子整理一下，回来发现快捷键那格的工具跑到背包里了」。
        //
        // 「快捷键风格」不走容器，所以不受这条限制（开界面时发 F 键包也是有效的）；
        // 「纯选中槽记账」（例如空手交互只需要把选中格切到空格）也不发容器点击，
        // 同样不受限制 —— 否则玩家开着背包时连自动还原选中格都做不到。
        boolean needsContainerClick = wasOffhand ? (wasHotkeyStyle == false) : (menuSlot >= 0);

        if (needsContainerClick && canSwapNow(player) == false)
        {
            return;
        }

        // 先把账清干净：这样即使下面的调用抛异常，也不会重复执行
        clearLedger();

        try
        {
            if (player != null)
            {
                // ---- 副手换装的反向操作（2026-10-19 新增）----
                //
                // 副手模式对「物品原在的那一格」发过 SWAP + button 40，
                // 所以再做一次同样的点击就把它换回去了（SWAP 是对称的）。
                //
                // ---- 2026-10-19 修正：什么时候该反向换回 ----
                //
                // 副手那次 SWAP 是「<b>背包那一格 ↔ 副手</b>」互换，所以它同时做了两件事：
                // 目标物品进副手、<b>副手原来的东西被寄存到背包那一格</b>。
                // 于是「该不该反向换回」不能只看「副手还是不是目标物品」：
                //
                //   · 目标物品还在副手（吃了一半）⇒ 要换回，剩下的回背包；
                //   · 副手已经空了（一整组用光）⇒ <b>也要换回</b>，
                //     否则当初被寄存在背包那一格里的东西（盾牌之类）就永远回不到副手了。
                //     这一条正是用户说的「本来就是空的就切换回空手」的反面场景 ——
                //     空手套进去的，用完就该恢复空手；有东西寄存的，用完就该还回去。
                //   · 副手现在是<b>别的东西</b>（玩家手动按了 F、刚捡了物品、另一条流程动了副手）
                //     ⇒ 绝不能动。盲目反向交换会把玩家的物品拖进背包、或把背包那一格
                //     的东西吸到副手，凭空制造「东西自己乱跑」。
                //
                // 代价只是一次引用比较，换来的是绝不误伤。
                if (wasOffhand)
                {
                    boolean offhandEmpty = player.getOffhandItem().isEmpty();
                    boolean stillOurs = wanted != null
                            && (offhandEmpty || player.getOffhandItem().is(wanted));

                    // 「用完还原副手物品」关掉时不做反向点击：剩下的物品留在副手，
                    // 原本寄存在背包那一格的东西也不再换回来（用户明确要求的开关）。
                    boolean shouldRestore = swapRestoreOffhand && stillOurs;

                    if (wasHotkeyStyle)
                    {
                        // F 键风格：再发一次同样的包就换回来了（该操作是自逆的）。
                        // 但它交换的是「当前选中格 ↔ 副手」，所以必须先把选中格
                        // 精确摆回当初取物品的那一格（玩家中途滚轮换过槽也要能对上），
                        // 否则反向交换会把别的格子里的东西拖进副手。
                        if (shouldRestore && button >= 0 && button <= 8)
                        {
                            selectSlotNow(player, button);
                            swapHandsHotkeyStyle(player);
                        }
                    }
                    else if (shouldRestore && offhandSlot >= 0 && gameMode != null)
                    {
                        // 容器点击风格：对该槽位再做一次 SWAP+40 就换回来。
                        gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, offhandSlot,
                                OFFHAND_SWAP_BUTTON, ClickType.SWAP, player);
                    }

                    // 「快捷键风格」为了对准目标切过选中槽，这里要切回去；
                    // 「容器点击风格」不动选中槽，selected 通常为 -1，无副作用。
                    if (selected >= 0)
                    {
                        selectSlotNow(player, selected);
                    }

                    return;
                }

                // ---- 顺序很重要（2026-10-19 修正）----
                //
                // 必须先发反向 SWAP，再还原选中槽。理由：
                //   · SWAP 用的是「快捷栏第 swapButton 格」这个<b>固定索引</b>，
                //     与当前选中哪一格无关，所以先发 SWAP 一定是对的；
                //   · 而「还原选中槽」是把主手切回换出前那一格 —— 如果先还原、
                //     再发 SWAP，中间没有任何一步会出错，但两步之间玩家可能会看到
                //     主手内容闪一下；更重要的是旧顺序在「还原选中槽」和「SWAP」
                //     之间被异常打断时，会留下「选中槽已还原、物品却还在快捷栏」的半截状态。
                // 先 SWAP、后还原，无论哪一步抛异常，最坏都是「选中槽没还原」，
                // 物品位置本身是正确的。
                // ---- 2026-10-19 修正：同样先判身份，只换回「还是我们放进去的那堆」 ----
                //
                // 主手那次 SWAP 也是「<b>背包那一格 ↔ 快捷栏第 button 格</b>」互换，
                // 所以它同样会<b>把快捷栏那一格原来放的东西寄存到背包那一格</b>
                // （这就是「换出会把工具顶掉」的物理过程）。于是判据不能只看「牺牲格还是不是目标物品」：
                //
                //   · 牺牲格还是目标物品（吃了一半）⇒ 要换回，剩下的回背包；
                //   · 牺牲格已经空了（一整组用光）⇒ <b>也要换回</b>，
                //     否则当初被寄存到背包那一格里的东西就永久留在了主背包，
                //     违背「做完保证换回」（用户配置文案里明确承诺过）。
                //   · 牺牲格现在是别的东西（玩家手动整理过快捷栏）⇒ 绝不能动。
                ItemStack sacrificeStack = button >= 0
                        ? player.getInventory().getItem(button) : ItemStack.EMPTY;
                boolean stillOurs = wanted != null && button >= 0
                        && (sacrificeStack.isEmpty() || sacrificeStack.is(wanted));

                if (menuSlot >= 0 && gameMode != null && stillOurs)
                {
                    // SWAP 是对称的：对同一个槽位用同一个 button 再做一次就换回来了
                    gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, menuSlot, button,
                            ClickType.SWAP, player);
                }

                if (selected >= 0)
                {
                    selectSlotNow(player, selected);
                }
            }
        }
        catch (RuntimeException e)
        {
            // ---- 2026-10-19 修正：settle 失败不再触发「换出」冷却 ----
            //
            // 【用户现象】「一组用完、切下一组时就不动了」。
            //
            // 【根因】这里原本设了 {@code backpackBlockedUntil = tickCounter + 200}
            // （10 秒）。而 settle 恰好在一组用完后被调用 —— 只要那次反向 SWAP
            // 抛一次异常（服务端 stateId 不同步很常见），就会进入 10 秒冷却，
            // 期间 {@code acquire} 直接返回 MISSING，表现为「切下一组就不动」。
            //
            // 【为什么不该在这里冷却】这里的失败语义是「换回没成功」，
            // 与「能不能换出」是两件事。换回失败最多让物品多留一会儿，
            // 而 blocking 换出会让整个功能停 10 秒 —— 用错药了。
            // 换出失败有自己的冷却（在 acquire 的校验分支里），那才是对的。
            if (warnedRejected == false)
            {
                warnedRejected = true;
                XtweakLog.warn("自动农商", "换回原槽位",
                        "换回时抛异常（服务端可能拒绝了这次容器点击）；手上的物品以服务端同步为准。"
                                + "这不影响继续换出（已不再因此暂停）: {}", e.toString());
            }
        }
    }

    private static void clearLedger()
    {
        swapMenuSlot = -1;
        swapButton = -1;
        restoreSelected = -1;
        offhandSwapMenuSlot = -1;
        swapOffhand = false;
        swapOffhandHotkeyStyle = false;
        swapRestoreOffhand = true;
        wantedItem = null;
        ledgerOwner = 0;
    }

    /**
     * 由 Controller 在「本模式的取物」之前设置：这次开出来的账本属于哪个功能 / 子流程。
     *
     * <p>{@code 0} 表示不区分（默认）。Controller 取物结束后会清零，避免下一个功能的取物
     * 误继承这个编号。</p>
     */
    public static void setAcquireOwner(int owner)
    {
        pendingLedgerOwner = owner;
    }

    /** 开账时把「这次取物是谁发起的」抄进账本。 */
    private static void markLedgerOwner()
    {
        ledgerOwner = pendingLedgerOwner;
    }

    // ==================================================================
    // 查找
    // ==================================================================

    /**
     * <b>「快捷键风格」换副手</b> —— 发原版 F 键那个包，并做本地预测。
     *
     * <p>这条路径<b>不需要任何界面</b>，也不经过 {@code containerMenu}，
     * 所以不会被服务端的 stateId 校验影响。它交换的是
     * 「<b>当前选中格</b> ↔ 副手」，因此调用前必须先把选中格切到目标物品那一格。</p>
     *
     * <p>做法与一份成熟的同类实现一致：</p>
     * <pre>
     * player.connection.send(new ServerboundPlayerActionPacket(
     *         Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
     * ItemStack offHand = inventory.getItem(SLOT_OFFHAND);
     * inventory.setItem(SLOT_OFFHAND, inventory.getSelectedItem());
     * inventory.setSelectedItem(offHand);
     * </pre>
     *
     * <p>后三行是<b>本地预测</b>：原版服务器会做同样的交换并回包，这三行只是让客户端
     * 立刻看到结果，避免「包发出去了但界面还没变」的一帧延迟。</p>
     */
    private static void swapHandsHotkeyStyle(LocalPlayer player)
    {
        player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerActionPacket(
                net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                net.minecraft.core.BlockPos.ZERO,
                net.minecraft.core.Direction.DOWN));

        Inventory inventory = player.getInventory();
        ItemStack offHandStack = inventory.getItem(Inventory.SLOT_OFFHAND);

        inventory.setItem(Inventory.SLOT_OFFHAND, inventory.getSelectedItem());
        inventory.setSelectedItem(offHandStack);
    }
    /**
     * 切换快捷栏选中格，并<b>立刻</b>把这次改动同步给服务端。
     *
     * <h2>为什么不能只调 {@code Inventory.setSelectedSlot}</h2>
     *
     * <p>原版的「选中格」有两份状态：客户端 {@code Inventory.selected} 字段，
     * 和服务端那份（由 {@code ServerboundSetCarriedItemPacket} 更新）。原版是每 tick
     * 比对一次、变了才补发一个包 —— 也就是说<b>客户端改了本地的值，服务端这一刻还不知道</b>。</p>
     *
     * <p>而服务端处理 {@code ServerboundUseItemOnPacket} 时是按<b>它那边</b>的选中格取物品的
     * （{@code player.getItemInHand(MAIN_HAND)}）。所以只要「换选格」和「使用」发生在同一个
     * 客户端 tick 里，服务端就会从<b>旧的那一格</b>取物品 —— 表现就是「换是换了，
     * 但右键没有任何效果」「作物凭空弹一下」。</p>
     *
     * <p>解决方式很直接：切格后立刻补发选中格包。包的发送顺序就是服务端的处理顺序，
     * 于是「先切格、再使用」在服务端也成立。重复发同一个值服务端会直接忽略，没有副作用。</p>
     */
    public static void selectSlotNow(LocalPlayer player, int slot)
    {
        if (player == null || slot < 0 || slot > 8)
        {
            return;
        }

        Inventory inventory = player.getInventory();

        if (inventory.getSelectedSlot() != slot)
        {
            inventory.setSelectedSlot(slot);
        }

        player.connection.send(
                new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(slot));
    }

    /**
     * 这一刻「真正的原始选中格」—— 如果本刻已经做过临时切换，就用那次记下的原始值。
     *
     * <p>账本里的 {@link #restoreSelected} 要还原到「玩家自己选的那一格」，
     * 而不是「上一个模式临时切到的格」，否则多模式同开会把选中格一路带偏。</p>
     */
    private static int originalSelected(LocalPlayer player)
    {
        return transientSelected >= 0 ? transientSelected : player.getInventory().getSelectedSlot();
    }

    /**
     * 为了「用一下快捷栏里的某件东西」而临时切选中格 —— 只记第一次的原始格，tick 末尾统一还原。
     *
     * <p>不碰 swap 账本：账本可能正被另一笔换物占用（副手账本 / 背包账本），
     * 把临时切换塞进账本会把那笔账的还原目标覆盖掉，收尾时就换不回原来那一格了。</p>
     */
    private static void selectSlotForAction(LocalPlayer player, int slot)
    {
        if (transientSelected < 0)
        {
            // 已经开着换物账本时，选中格可能已被账本切走；账本的 restoreSelected 才是原始格。
            transientSelected = restoreSelected >= 0
                    ? restoreSelected
                    : player.getInventory().getSelectedSlot();
        }

        selectSlotNow(player, slot);
    }

    /** tick 末尾把临时切换的选中格还原（没有临时切换时什么都不做）。 */
    private static void restoreTransientSelection(LocalPlayer player)
    {
        if (transientSelected < 0)
        {
            return;
        }

        int slot = transientSelected;
        transientSelected = -1;

        if (player != null)
        {
            selectSlotNow(player, slot);
        }
    }

    private static int findHotbarSlot(Inventory inventory, Item item)
    {
        for (int i = 0; i < 9; ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.is(item))
            {
                return i;
            }
        }

        return -1;
    }

    private static int findMainInventorySlot(Inventory inventory, Item item)
    {
        for (int i = 9; i < 36; ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.getItem() == item)
            {
                return i;
            }
        }

        return -1;
    }

    /** 快捷栏里第一格满足谓词的槽位（-1 = 没有）。给「按条件挑物品」的取物通道用。 */
    private static int findHotbarSlotMatching(Inventory inventory, java.util.function.Predicate<ItemStack> matcher)
    {
        for (int i = 0; i < 9; ++i)
        {
            if (matcher.test(inventory.getItem(i)))
            {
                return i;
            }
        }

        return -1;
    }

    /** 主背包（9~35）里第一格满足谓词的槽位（-1 = 没有）。 */
    private static int findMainInventorySlotMatching(Inventory inventory,
            java.util.function.Predicate<ItemStack> matcher)
    {
        for (int i = 9; i < 36; ++i)
        {
            if (matcher.test(inventory.getItem(i)))
            {
                return i;
            }
        }

        return -1;
    }

    /**
     * 把「{@code Inventory} 索引」翻译成「当前 {@code containerMenu} 的槽位号」。
     *
     * <h2>2026-10-19 彻底重写：不再做索引算术，直接问 {@code Slot} 自己</h2>
     *
     * <p>之前有两个版本都错了，原因都是「在猜布局」：</p>
     * <ol>
     *   <li><b>写死 36</b>：只在 {@code InventoryMenu} 下成立；</li>
     *   <li><b>引用比较探测</b>（拿 {@code inventory.getItem(0)} 去 {@code slots} 里找
     *       {@code ==} 的那个）：<b>空栈时必然探测错</b> —— 空栈是全局单例
     *       {@code ItemStack.EMPTY}，会命中菜单里<b>第一个空槽</b>；
     *       而 {@code InventoryMenu} 的槽 0 是「合成结果」（通常空）⇒ 探到的 base 变成 0。</li>
     * </ol>
     *
     * <p><b>正确做法是不做任何算术</b>：{@code Slot} 自己就带着两个字段 ——
     * {@code slot.container}（这一格属于哪个容器）与
     * {@code slot.getContainerSlot()}（它在该容器里的索引）。
     * 于是「背包第 N 格在菜单里的位置」= 遍历菜单槽位，找
     * {@code container == player.getInventory() && getContainerSlot() == N} 的那个槽。</p>
     *
     * <p>这样做的好处：<b>零魔数、零猜测</b>，对任何容器（背包 / 箱子 / 工作台 / 熔炉 /
     * 模组自定义界面）都天然成立；也不会被空栈单例坑到。</p>
     *
     * @param player        玩家
     * @param inventorySlot {@code Inventory} 索引（0~8 快捷栏、9~35 主背包、40 副手）
     * @return 当前菜单里的槽位号；<b>找不到返回 -1</b>（调用方必须检查）
     */
    private static int toMenuSlot(LocalPlayer player, int inventorySlot)
    {
        if (player == null || player.containerMenu == null)
        {
            return -1;
        }

        Inventory inventory = player.getInventory();

        for (int i = 0; i < player.containerMenu.slots.size(); ++i)
        {
            var slot = player.containerMenu.slots.get(i);

            // 只认「属于玩家背包容器」的那些槽位；其余（合成格 / 结果格 / 装备槽 /
            // 箱子自带的格子）一律跳过。副手槽的 container 也是 inventory，
            // 而它的 getContainerSlot() 正是 40 —— 所以副手也能被这条规则正确找到。
            if (slot.container == inventory && slot.getContainerSlot() == inventorySlot)
            {
                return i;
            }
        }

        return -1;
    }
}
