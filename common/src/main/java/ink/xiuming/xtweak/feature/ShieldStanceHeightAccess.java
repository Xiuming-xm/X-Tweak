package ink.xiuming.xtweak.feature;

import net.minecraft.world.item.ItemStack;

/**
 * {@link ShieldStance.HeightAccess} 的<b>具名实现</b> —— 「把主手举起高度钉在 1.0」那条路径上，
 * mixin 与纯逻辑类之间的数据桥。
 *
 * <h2>为什么必须是一个具名类，而不是匿名内部类</h2>
 *
 * <p>它原先写成 {@code ShieldStanceItemInHandMixin} 里的
 * {@code new ShieldStance.HeightAccess() { ... }}。匿名内部类会被 javac 编译成一个<b>独立的</b>
 * class 文件 {@code ink/xiuming/xtweak/mixin/ShieldStanceItemInHandMixin$1.class}，
 * 而 {@code xtweak-common.mixins.json} 把 {@code ink.xiuming.xtweak.mixin.*} 整个声明成了
 * mixin 包 —— 于是那个 {@code $1} 就成了「落在 mixin 包里的非 mixin 类」。</p>
 *
 * <p>Mixin 对这类类会抛
 * {@code IllegalClassLoadError: ... is in a defined mixin package ink.xiuming.xtweak.mixin.*
 * owned by xtweak-common.mixins.json and cannot be referenced directly}
 * → 类加载失败 → {@code BootstrapMethodError} → <b>资源重载失败</b>
 * （{@code Caught error loading resourcepacks, removing all selected resourcepacks}）→
 * 粒子 / 材质包全废、客户端崩。本工程 2026-10-16 已经因为
 * {@code ItemEntityPhysicsRenderState} 这同一个问题实际崩过一次，所以这里必须把实现类
 * 放到<b>非 mixin 包</b>（{@code ink.xiuming.xtweak.feature}）下。</p>
 *
 * <h2>为什么不直接拿 {@code ItemInHandRenderer} 来读写</h2>
 *
 * <p>{@code mainHandHeight} / {@code oMainHandHeight} / {@code mainHandItem} 都是目标类的
 * <b>私有</b>字段，只有 {@code @Mixin(ItemInHandRenderer.class)} 通过 {@code @Shadow}
 * 才看得见。所以本类不直接碰渲染器，而是<b>当一块暂存板</b>：</p>
 *
 * <ol>
 *   <li>mixin 用三个 {@code @Shadow} 字段的当前值构造本类（快照）；</li>
 *   
 *   <li>mixin 把暂存板上<b>真的被写过</b>的字段再拷回三个 {@code @Shadow} 字段
 *       （{@link #isHeightWritten()} / {@link #height()} /
 *       {@link #isVisibleItemWritten()} / {@link #newVisibleItem()}）。</li>
 * </ol>
 *
 * <p>这样 mixin 里既没有匿名内部类、也没有 {@code invokedynamic}（lambda / 方法引用），
 * 只剩「{@code new} 一个具名类 + 普通虚方法调用 + 直接读写自己 {@code @Shadow} 字段」，
 * 不依赖 Mixin 的任何额外重映射行为。</p>
 *
 * <p><b>语义与原来的匿名类逐条等价：</b>{@code set} 同时代表
 * {@code mainHandHeight} 与 {@code oMainHandHeight} 两个字段（原匿名类就是这么写的），
 * 「有没有被写过」用 {@link #isHeightWritten()} / {@link #isVisibleItemWritten()} 表达，
 * 所以 {@code pinMainHandHeight} 提前 return 时一个字段都不会被改动。</p>
 *
 * <p><b>纯表现</b>：这三个字段只被 {@code ItemInHandRenderer.tick()} 与
 * {@code itemUsed()} 读写，不参与伤害 / 命中 / 网络同步。</p>
 */
public final class ShieldStanceHeightAccess implements ShieldStance.HeightAccess
{
    /** {@link ShieldStance.HeightAccess#set(float)} 最近一次写入的值（同时代表两个高度字段）。 */
    private float height;

    /** {@link ShieldStance.HeightAccess#visibleItem()} 当前看到的那一件。 */
    private ItemStack visibleItem;

    /** {@link #set(float)} 是否被调用过。 */
    private boolean heightWritten;

    /** {@link #setVisibleItem(ItemStack)} 是否被调用过。 */
    private boolean visibleItemWritten;

    /**
     * @param height      目标类 {@code mainHandHeight} 的当前值（快照，见类注释）
     * @param visibleItem 目标类 {@code mainHandItem} 的当前值（快照，见类注释）
     */
    public ShieldStanceHeightAccess(float height, ItemStack visibleItem)
    {
        this.height = height;
        this.visibleItem = visibleItem;
    }

    /** 记录新的高度值；原匿名类在这里同时写 {@code mainHandHeight} 与 {@code oMainHandHeight}。 */
    @Override
    public void set(float value)
    {
        this.height = value;
        this.heightWritten = true;
    }

    @Override
    public ItemStack visibleItem()
    {
        return this.visibleItem;
    }

    @Override
    public void setVisibleItem(ItemStack stack)
    {
        this.visibleItem = stack;
        this.visibleItemWritten = true;
    }

    /** mixin 用它决定要不要把 {@link #height()} 拷回两个 {@code @Shadow} 字段。 */
    public boolean isHeightWritten()
    {
        return this.heightWritten;
    }

    /** 要拷回 {@code mainHandHeight} 与 {@code oMainHandHeight} 的值。 */
    public float height()
    {
        return this.height;
    }

    /** mixin 用它决定要不要把 {@link #newVisibleItem()} 拷回 {@code mainHandItem}。 */
    public boolean isVisibleItemWritten()
    {
        return this.visibleItemWritten;
    }

    /** 要拷回 {@code mainHandItem} 的那一件。 */
    public ItemStack newVisibleItem()
    {
        return this.visibleItem;
    }
}
