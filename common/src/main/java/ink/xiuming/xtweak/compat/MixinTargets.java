package ink.xiuming.xtweak.compat;

/**
 * <b>Mixin 靶点常量表</b>（多版本移植的基础设施，阶段 1）。
 *
 * <h2>为什么把靶点集中到一处</h2>
 *
 * <p>现在 140+ 个 mixin 把「类名 / 方法名 / 描述符」直接写在注解里。移植到 26.x 时，
 * 需要按版本改这些东西；散在 140 个文件里就只能挨个搜、挨个改、并且很容易漏。
 * 集中成常量表之后：</p>
 *
 * <ul>
 *   <li>每个靶点<b>只在一处定义</b>，改名/换描述符只动这里；</li>
 *   <li>配合 Stonecutter 的 {@code //? if} 条件编译，可以为不同版本准备不同的常量值；</li>
 *   <li>启动/构建时可以做"靶点清单 vs 产物 mixin"的交叉核对（阶段 2）。</li>
 * </ul>
 *
 * <h2>命名约定（重要）</h2>
 *
 * <p>值一律写 <b>intermediary 名</b>（{@code method_xxxx} / {@code class_xxxx}），
 * 并在用它的 mixin 上写 {@code remap = false}。这是本工程踩过多轮坑之后的口径：</p>
 *
 * <ul>
 *   <li>官方名 + 描述符的写法会被注解处理器规范化成 {@code name:desc}，
 *       而 Loom 的重映射不保证覆盖它 ⇒ 运行时匹配不上、且 {@code require = 0} 时静默失效；</li>
 *   <li>intermediary 名 + {@code remap = false} 则是"所见即所得"，
 *       产物里就是这几个字符，运行时一定匹配。</li>
 * </ul>
 *
 * <p>本类目前只收<b>已迁移</b>的靶点（试点：长矛交互修复）。其余 mixin 会在后续批次
 * 逐块迁入 —— 迁移本身不改变任何行为，产物里的注解字符串也不变。</p>
 */
public final class MixinTargets
{
    private MixinTargets()
    {
    }

    // ── 修复类：长矛交互修复（MC-304551）──────────────────────────────

    /** {@code LocalPlayer.raycastHitResult(float, Entity)}：客户端准星拾取。 */
    public static final String SPEAR_PICK_METHOD = "method_76762";

    /** {@code LocalPlayer.pick(Entity, double, double, float)}：不含 AttackRange 的普通拾取。 */
    public static final String SPEAR_NORMAL_PICK = "method_76763";

    // ── 通用：实体相关 ────────────────────────────────────────────────

    /** {@code Entity.getDimensions(Pose)}。 */
    public static final String ENTITY_GET_DIMENSIONS = "method_18377";

    /** {@code Entity.getEyeHeight(Pose)}。 */
    public static final String ENTITY_GET_EYE_HEIGHT = "method_18378";
}