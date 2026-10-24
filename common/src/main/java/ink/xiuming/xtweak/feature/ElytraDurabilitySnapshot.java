package ink.xiuming.xtweak.feature;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

/**
 * <b>鞘翅无限耐久 —— 胸甲槽「快照」</b>（纯数据 + 身份判定，<b>没有状态机</b>）。
 *
 * <h2>1. 它记的是什么</h2>
 *
 * <p>用户口径：把胸甲槽里的「非鞘翅」（<b>哪怕是空</b>）换成鞘翅时，要记下原来那件东西的
 * <b>身份</b>——物品 id、自定义名称、附魔、盔甲纹饰；<b>唯独不记耐久度</b>。
 * 落地时按这份快照把盔甲换回胸甲槽。</p>
 *
 * <ul>
 *   <li>{@link #begin(ItemStack, int)} 记录「胸甲槽原本的内容」+「鞘翅被换到了哪一格」；</li>
 *   <li>原本是空槽时 {@code stack()} 是 {@link ItemStack#EMPTY}，但 {@code parkedSlot} 照样记
 *       ——「空」本身也是一种需要还原的状态（落地要把鞘翅脱回那一格）；</li>
 *   <li>{@link #clear()} 落地还原成功后调用；{@link #reset()} 换世界时调用（等价于 clear，
 *       名字不同只为让调用点自解释）。</li>
 * </ul>
 *
 * <h2>2. 为什么不记耐久（这是「换不回去」的老病根）</h2>
 *
 * <p>旧实现拿 {@code isSameItemSameComponents} 去背包里找快照物品，于是：</p>
 *
 * <pre>
 * 起飞前：胸甲（满耐久 240/240，DAMAGE 组件=0）
 * 飞行中：胸甲在背包里被别人 / 被合成 / 被猪灵功能动过，或者玩家自己穿了一下掉了一点耐久
 * 落地：  240 → 239，组件不再相等 ⇒「背包里找不到那件胸甲」
 *        ⇒ 只把鞘翅脱下来、胸甲悬空 ⇒ 用户实机看到的「切成胸甲就切不回去、从空中直接掉下来」
 * </pre>
 *
 * <p>所以 {@link #matches(ItemStack)} <b>只把 DAMAGE 排除</b>，其余组件（名称 / 附魔 / 纹饰 /
 * 其它一切）全部参与比较。</p>
 *
 * <h2>3. matches 的实现：比两份<b>拷贝</b>，绝不碰玩家背包</h2>
 *
 * <p>做法是把两边的 {@code DAMAGE} 组件临时归零再比 {@code isSameItemSameComponents}。
 * 但<b>不是</b>在真实物品栈上改 —— {@code ItemStack.get()} 拿到的是背包里那一份活引用，
 * 改它再还原等于在别人的数据上做「改回去」的杂技（中途抛异常 / 被打断就会把玩家的耐久写坏）。
 * 这里先 {@code copy()} 再改拷贝，原始数据<b>一个字节都不动</b>。</p>
 *
 * <p>归零同时解决了「DAMAGE 组件不存在」与「DAMAGE 组件=0」两种表示：两边都显式写 0 之后，
 * 满耐久的胸甲和另一件满耐久的同名胸甲才真的相等。</p>
 *
 * <p><b>纯客户端、无包、无副作用</b>：本类只读写自己的两个静态字段。</p>
 */
public final class ElytraDurabilitySnapshot
{
    /**
     * 快照物品（可能是 {@link ItemStack#EMPTY}，那表示「起飞前胸甲槽是空的」）。
     *
     * <p>一律存 {@code copy()}，不持有玩家背包里的活引用 —— 否则玩家把东西挪走之后
     * 这里读到的就是「挪走之后的那一格」，快照形同虚设。</p>
     */
    private static ItemStack stack = ItemStack.EMPTY;

    /** 鞘翅被换到的那一格（{@code Inventory} 下标 0~35）；-1 = 未知。 */
    private static int parkedSlot = -1;

    /** 是否有一份快照没结清。 */
    private static boolean active;

    private ElytraDurabilitySnapshot()
    {
    }

    /**
     * 记一份快照。
     *
     * @param chestBefore   换鞘翅<b>之前</b>胸甲槽里的东西（可以是 {@code EMPTY} 或 {@code null}）
     * @param inventorySlot 鞘翅此刻被放进的背包下标（0~35）；-1 = 不知道
     */
    public static void begin(ItemStack chestBefore, int inventorySlot)
    {
        // 存拷贝：见类注释第 3 节，绝不持有玩家背包里的活引用。
        stack = (chestBefore == null || chestBefore.isEmpty())
                ? ItemStack.EMPTY
                : chestBefore.copy();

        parkedSlot = (inventorySlot >= 0 && inventorySlot < 36) ? inventorySlot : -1;
        active = true;
    }

    /** 结清快照（落地还原成功后调用）。 */
    public static void clear()
    {
        stack = ItemStack.EMPTY;
        parkedSlot = -1;
        active = false;
    }

    /**
     * 换世界 / 重生：与 {@link #clear()} 同义。
     *
     * <p>分开两个名字只为让调用点自解释：「还原成功」与「这一局结束了」是两件事，
     * 但都要把上一局的身份信息丢掉 —— 否则新世界第一步会拿旧快照去换甲。</p>
     */
    public static void reset()
    {
        clear();
    }

    /** 有没有一份没结清的快照。 */
    public static boolean isActive()
    {
        return active;
    }

    /**
     * 快照物品（<b>只读</b>；快照为空槽或没有快照时返回 {@link ItemStack#EMPTY}）。
     *
     * <p>调用方<b>不许</b>改它 —— 它是本类内部持有的拷贝，改了会污染后续比较。</p>
     */
    public static ItemStack stack()
    {
        return stack;
    }

    /** 鞘翅被换到的那一格（{@code Inventory} 下标 0~35）；-1 = 未知。 */
    public static int parkedSlot()
    {
        return parkedSlot;
    }

    /**
     * 这个物品栈是不是<b>快照里那件东西</b>。
     *
     * <p>规则：物品 id + 自定义名称 + 附魔 + 盔甲纹饰 + 其余一切组件<b>全部参与</b>，
     * <b>只有 DAMAGE（耐久）被排除</b>。快照是「空槽」时，只有空栈才算匹配
     * （落地还原要找的就是「一个空格」）。</p>
     *
     * <p>{@code null} 视为不匹配（宁可判否，也不要拿 null 去当空格用）。</p>
     */
    public static boolean matches(ItemStack candidate)
    {
        if (candidate == null)
        {
            return false;
        }

        ItemStack mine = stack;

        // 「空」也是一种身份：快照为空 ⇒ 只有空格才匹配。
        if (mine.isEmpty() || candidate.isEmpty())
        {
            return mine.isEmpty() && candidate.isEmpty();
        }

        // 物品不同直接否，省掉后面的组件比较（也是快速失败）。
        if (ItemStack.isSameItem(mine, candidate) == false)
        {
            return false;
        }

        // 比拷贝：见类注释第 3 节。
        ItemStack a = mine.copy();
        ItemStack b = candidate.copy();

        try
        {
            a.set(DataComponents.DAMAGE, Integer.valueOf(0));
            b.set(DataComponents.DAMAGE, Integer.valueOf(0));

            return ItemStack.isSameItemSameComponents(a, b);
        }
        catch (Throwable ignored)
        {
            // 组件不可写（异常 / 未来的组件类型变更）时<b>宽松处理</b>：
            // 宁可把「物品 id 相同」当成同一件，也不要卡住落地还原
            //（判否的代价是玩家的胸甲悬空、鞘翅还穿在身上）。
            return true;
        }
    }
}
