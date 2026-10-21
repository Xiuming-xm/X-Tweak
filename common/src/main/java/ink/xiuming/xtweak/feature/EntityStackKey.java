package ink.xiuming.xtweak.feature;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 堆叠实体渲染的<b>判定键</b> —— 「什么样的两个实体才算同一堆」这条规则<b>只</b>写在这里。
 *
 * <h2>1. 规则（用户可见的说明同步写在语言文件里）</h2>
 * <ul>
 *   <li><b>掉落物</b>：按「<b>同一种物品 + 完全相同的全部数据组件</b>」判同类
 *       （{@code ItemStack.isSameItemSameComponents}）。
 *       例：两块石头算同类；石头与石头（带不同附魔）不算；石头与圆石不算；
 *       数量不同（3 个石头 vs 1 个石头）<b>仍然算同类</b> —— 数量不是组件，
 *       标签里会把总数量加出来（{@code "Stone * 4"}）。</li>
 *   
 *   <li><b>掉落物与生物永不互相堆叠</b>：这一条由 {@link Kind} 结构性保证 ——
 *       键的第一位就是 {@code ITEM} / {@code MOB}，两个不同枚举常量永远不 equals，
 *       所以哪怕将来有人把下面的 payload 写成能互相比较的形式，也不可能跨类合并。</li>
 *   <li>被排除的实体（{@code null} = 永不参与堆叠）：玩家自己、盔甲架、
 *       {@code Display} 实体、末影龙、凋灵、有自定义名牌的生物、
 *       以及「不是掉落物也不是生物」的一切（船、矿车、画……）。</li>
 * </ul>
 *
 * <h2>2. 为什么要把键单独拎成一个类</h2>
 * <p>原先这段逻辑写在 {@code EntityStackManager.keyFor} 里，用 {@code Object} 当键，
 * 并且有一条「{@code stackDifferentEntityTypes} 打开时返回字符串 {@code "all"} /
 * {@code SizeOnlyKey}」的分支 —— 键的类型一多，「不同类型会不会意外相等」就得靠读代码确认，
 * 而且 {@code "all"} 这种裸 {@code String} 一旦与别的 {@code String} 撞上就是静默的错误合并。
 * 现在：</p>
 * <ol>
 *   
 *   <li>{@code Kind} 为 {@code MOB} 的 payload 只可能是生物侧的几种，
 *       {@code Kind} 为 {@code ITEM} 的 payload 只可能是 {@link ItemPayload}；</li>
 *   <li>「不同类型也能堆」那条分支退化成 {@code Payload.AnyMob} / {@code Payload.AnySize}，
 *       依旧是 {@code MOB} 类，<b>不会</b>与掉落物或 {@code String} 混到一起。</li>
 * </ol>
 *
 * <h2>3. 引用与等价关系</h2>
 * <p>本类不改任何实体状态、不发包、不做剔除 —— 纯粹是「算键」。
 * 真正的剔除（{@code shouldRender} 返回 false）与标签仍然在
 * {@link EntityStackManager} 里。</p>
 */
public record EntityStackKey(Kind kind, Object payload)
{
    /**
     * 键的「大类」—— 放在第一位，保证掉落物与生物<b>结构性</b>不可比。
     */
    public enum Kind
    {
        /** 掉落物（{@link ItemEntity}）。payload 恒为 {@link ItemPayload}。 */
        ITEM,
        /** 生物（{@link LivingEntity}）。payload 为 {@link EntityType} / {@link MobPayload} / {@link AnyPayload}。 */
        MOB
    }

    /**
     * 掉落物的 payload：物品 + 全部数据组件。
     *
     * <p>{@link #equals(Object)} 用原版的 {@code ItemStack.isSameItemSameComponents}
     * （物品 + {@code DataComponentMap} 的等价比较，<b>不含数量</b>）；
     * {@link #hashCode()} <b>只</b>用物品的哈希 —— 这不是偷懒，而是为了守住
     * {@code equals/hashCode} 契约：{@code equals} 故意忽略数量，哈希就必须也忽略；
     * 而组件集合本身（{@code DataComponentMap} 的实现）并没有可供依赖的
     * 值语义 {@code hashCode}，拿它算哈希会让「相等的两个键得到不同哈希」，
 * 反而把本该合并的一堆拆散。物品哈希足以分散。</p>
     */
    public static final class ItemPayload
    {
        private final ItemStack stack;

        private ItemPayload(ItemStack stack)
        {
            this.stack = stack;
        }

        @Override
        public boolean equals(Object object)
        {
            return object instanceof ItemPayload other
                    && ItemStack.isSameItemSameComponents(this.stack, other.stack);
        }

        @Override
        public int hashCode()
        {
            // 只算物品：与 equals 忽略数量保持一致（见类注释）
            return this.stack.getItem().hashCode();
        }
    }

    /**
     * 生物的 payload（「大小分离」打开时）：实体类型 + 是否幼年 + 站立尺寸。
     *
     * <p>记录自带的值语义 {@code equals/hashCode} 正好就是我们要的：
     * {@code EntityType} 没有覆写 {@code equals}（同一注册项的同一个实例），
     * 尺寸是 float 的原值比较 —— 同一个类型的同一种个体一定给出同一组数值。</p>
     */
    public record MobPayload(EntityType<?> type, boolean baby, float width, float height)
    {
    }

    /**
     * 生物的 payload（「大小分离」<b>关闭</b>时）：只看实体类型。
     *
     * <p>与 {@link EntityType} 本身等价，但包一层是为了让「payload 只可能是本类里的记录」
     * 这条约束成立（不依赖目标类是否覆写 {@code equals}）。</p>
     */
    public record TypePayload(EntityType<?> type)
    {
    }

    /**
     * 「不同种类的实体也堆在一起」打开时的 payload —— 它仍然是 {@code MOB}
     * 大类下的一种，所以永远不会与掉落物合并。
     *
     * @param baby 是否幼年（取决于「大小分离」；关闭时用 {@code false} 统一）
     */
    public record AnyPayload(boolean baby)
    {
    }

    /**
     * 算一个实体的堆叠键。
     *
     * @param entity        待判定的实体
     * @param player        本机玩家（永不参与堆叠）
     * @param separateSizes 「大小分离」子选项（{@code entityStackingSeparateSizes}）
     * @param itemsOnly     「仅堆叠掉落物」子选项（{@code entityStackingItemsOnly}）
     * @param ignoreType    「堆叠不同类型实体」子选项（{@code stackDifferentEntityTypes}）
     * @return 该实体的键；{@code null} 表示这个实体不参与堆叠（见类注释第 1 节的排除清单）
     */
    public static EntityStackKey forEntity(Entity entity, LocalPlayer player, boolean separateSizes,
            boolean itemsOnly, boolean ignoreType)
    {
        if (entity.isRemoved() || entity == player || entity instanceof Player
                || entity instanceof ArmorStand || entity instanceof Display
                || entity instanceof EnderDragon || entity instanceof WitherBoss)
        {
            return null;
        }

        // ---- 掉落物：物品 + 全部数据组件。这一支永远返回 Kind.ITEM ----
        if (entity instanceof ItemEntity itemEntity)
        {
            ItemStack stack = itemEntity.getItem();

            return stack.isEmpty() ? null : new EntityStackKey(Kind.ITEM, new ItemPayload(stack));
        }

        // ---- 生物：Kind.MOB ----
        if (itemsOnly || !(entity instanceof LivingEntity living))
        {
            return null;
        }

        if (entity.hasCustomName())
        {
            // 名牌是玩家给的个体标识，合并了会让人误以为名牌那个实体不见了
            return null;
        }

        if (ignoreType)
        {
            // 用户显式要求「不同类型也堆」：仍然只限于生物之间
            return new EntityStackKey(Kind.MOB, new AnyPayload(separateSizes && living.isBaby()));
        }

        EntityType<?> type = entity.getType();

        if (separateSizes)
        {
            var dimensions = living.getDimensions(Pose.STANDING);

            return new EntityStackKey(Kind.MOB,
                    new MobPayload(type, living.isBaby(), dimensions.width(), dimensions.height()));
        }

        return new EntityStackKey(Kind.MOB, new TypePayload(type));
    }
}
