package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import ink.xiuming.xtweak.feature.ItemEntityPhysicsRenderState;
import ink.xiuming.xtweak.feature.ItemEntityPhysicsSubmitor;
import ink.xiuming.xtweak.feature.DropStyleManager;

import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * 「掉落物形式 → 物理掉落物」三件套里的
 * <b>① 渲染状态</b>：把物理量挂到 {@code ItemEntityRenderState} 上，
 * 接口是 {@code ItemEntityPhysicsRenderState} 那五个渲染状态字段。
 *
 * <h2>本 mixin 要填的字段与填充逻辑</h2>
 * <pre>
 * &#64;Mixin(ItemEntityRenderState.class)
 * public class ItemEntityRenderStateMixin implements ItemEntityPhysicsRenderState {
 *     &#64;Unique public float rotX;
 *     &#64;Unique public float rotY;
 *     &#64;Unique public boolean skipRendering;
 *     &#64;Unique public boolean additionalOffset;
 *     &#64;Unique public boolean isBlock;
 *
 *     &#64;Override public float getXRot() { return rotX; }
 *     &#64;Override public float getYRot() { return rotY; }
 *     &#64;Override public boolean hasAdditionalOffset() { return additionalOffset; }
 *     &#64;Override public boolean isBlock() { return isBlock; }
 *
 *     &#64;Override
 *     public void extractPhysic(ItemEntity entity) {
 *         ItemEntityRenderState state = (ItemEntityRenderState) (Object) this;
 *         isBlock = state.item.usesBlockLight()
 *                   &amp;&amp; (renderType == null || renderType 的名字是 item_entity_translucent_cull);
 *         DropStyleManager.calculateRotation(entity, state);
 *         additionalOffset = 所在方块（或脚下）命中「需要额外抬升」名单;
 *         rotX = entity.getXRot();          // ★ 实体角度 → 渲染状态
 *         rotY = entity.getYRot();          // ★ 这一步是上一版漏掉的
 *     }
 * }
 * </pre>
 *
 * <h2>与另一种取法的唯一实质差异：{@code renderType} 怎么读</h2>
 * <p>读 {@code ItemStackRenderState.firstLayer()}（private）与
 * {@code LayerRenderState.renderType}（private）需要额外写几个 accessor mixin。
 * 本工程<b>不为这两处新增注入面</b>，理由有二：</p>
 * <ol>
 *   <li>{@code ink.xiuming.xtweak.mixin} 是 Mixin 的配置包，往里加<b>接口</b>会让 Mixin
 *       把它当 mixin 处理；本工程已经因 {@code IllegalClassLoadError} 实际崩过一次
 *       （还因此下掉了材质包）。{@code @Accessor}/{@code @Invoker} 混入<b>必须</b>写成
 *       interface，正好踩在这条已知雷区上。</li>
 * </ol>
 * <p><b>残留差异（诚实声明）：</b>理论上存在「{@code usesBlockLight() == true}
 * 但建模阶段用了一个自定义的、名字不是 {@code item_entity_translucent_cull} 的
 * RenderType」的资源包/模组组合，那种组合下本工程会判成「方块」而不是「扁平图标」。
 * 原版数据与常规资源包不会触发这个分支；本工程对它的取舍是「宁可跟 {@code usesBlockLight()}」
 * （那才是原版 GUI 3D 的权威标志）。这条属于未实机验证的残余项。</p>
 *
 * <h2>关闭开关 / 非物理模式时：不写任何字段</h2>
 * <p>{@code extractRenderState} 的 TAIL 注入（见 {@code DropPhysicsRotationMixin}）
 * 在调用本方法前就先判 {@link DropStyleManager#isPhysicsMode()} 与暂停状态，
 * 非物理模式<b>整段跳过</b>：{@code isBlock / rotX / rotY / additionalOffset}
 * 一个字节都不写，也不碰实体 {@code xRot}。此时提交阶段的
 * {@code ItemEntityRenderer} 同样直接放行原版，
 * 所以关闭时与原版<b>逐帧一致</b>。</p>
 */
@Mixin(ItemEntityRenderState.class)
public abstract class DropPhysicsStateMixin implements ItemEntityPhysicsRenderState
{
    /** 实体 {@code xRot} 的搬运值（度）—— 提交阶段施加在 {@code Axis.YP} 上。 */
    @Unique
    private float xtweak$rotX;

    /** 实体 {@code yRot} 的搬运值（度）—— 提交阶段施加在 {@code Axis.ZP} 上。 */
    @Unique
    private float xtweak$rotY;

    /**
     * 本工程里存在但从未被读取的字段。
     *
     * <p>保留它是为了让渲染状态字段集合完整；它<b>不参与任何控制流</b>，
     * 也不会被本工程任何代码读写。</p>
     */
    @Unique
    private boolean xtweak$skipRendering;

    /** 所在方块（或脚下方块）是否属于「需要额外抬升」的白名单。 */
    @Unique
    private boolean xtweak$additionalOffset;

    /** 这一堆掉落物是否按「3D 方块」处理。 */
    @Unique
    private boolean xtweak$isBlock;

    @Override
    public boolean isBlock()
    {
        return this.xtweak$isBlock;
    }

    @Override
    public float getXRot()
    {
        return this.xtweak$rotX;
    }

    @Override
    public float getYRot()
    {
        return this.xtweak$rotY;
    }

    @Override
    public boolean hasAdditionalOffset()
    {
        return this.xtweak$additionalOffset;
    }

    @Override
    public void extractPhysic(ItemEntity entity)
    {
        if (entity == null)
        {
            return;
        }

        ItemEntityRenderState state = (ItemEntityRenderState) (Object) this;

        this.xtweak$isBlock = isBlockLike(state);

        // ★ 推进的是实体自己的 xRot
        DropStyleManager.calculateRotation(entity, state);

        this.xtweak$additionalOffset = DropStyleManager.requiresAdditionalOffset(
                entity.level(), entity.blockPosition());

        // ★★ 枢纽：把实体角度搬进渲染状态。1.21.9+ 的 entity.xRot 不参与渲染，
        //     但提交阶段（拿不到实体）必须有东西可施加 —— 全靠这两行。
        this.xtweak$rotX = entity.getXRot();
        this.xtweak$rotY = entity.getYRot();

        // 四个字段都写完了，登记「本帧这份渲染状态由物理模式负责」。
        // 提交阶段只有登记命中才会接管（暂停 / 非物理模式下这里根本不会被调用）。
        ItemEntityPhysicsSubmitor.markPhysicsApplied(state);
    }

    @Override
    public void resetPhysic()
    {
        this.xtweak$rotX = 0.0F;
        this.xtweak$rotY = 0.0F;
        this.xtweak$isBlock = false;
        this.xtweak$additionalOffset = false;
    }

    /**
     * {@code isBlock} 判定。
     *
     * <p>完整判据是：</p>
     * <pre>
     * isBlock = state.item.usesBlockLight()
     *           &amp;&amp; (renderType == null || renderType 的名字是 item_entity_translucent_cull);
     * </pre>
     * <p>本工程保留 {@code usesBlockLight()} 这一半（它才是原版 GUI 3D 的权威标志），
     * 略去 {@code renderType} 那一半，理由与残留差异见类注释。</p>
     *
     * @param state 本帧的渲染状态（{@code item} 已经在 {@code extractRenderState} 里填好）
     * @return 是否按 3D 方块处理
     */
    private static boolean isBlockLike(ItemEntityRenderState state)
    {
        if (state == null || state.item == null || state.item.isEmpty())
        {
            return false;
        }

        return state.item.usesBlockLight();
    }
}
