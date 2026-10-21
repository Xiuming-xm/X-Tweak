package ink.xiuming.xtweak.feature;

import net.minecraft.world.entity.item.ItemEntity;

/**
 * 「掉落物形式 → 物理掉落物」三件套里的 <b>鸭子接口</b> ——
 * 把物理量从 mixin 挂到 {@code ItemEntityRenderState} 上供提交阶段读取。
 *
 * <pre>
 * public interface ItemEntityPhysicsRenderState {
 *     public boolean isBlock();
 *     public float getXRot();
 *     public float getYRot();
 *     public boolean hasAdditionalOffset();
 *     public void extractPhysic(ItemEntity item);
 * }
 * </pre>
 *
 * <h2>为什么必须放在 {@code feature/} 而不是 {@code mixin/}</h2>
 * <p>{@code ink.xiuming.xtweak.mixin} 包是 Mixin 的<b>配置包</b>
 * （{@code xtweak-common.mixins.json} 的 {@code "package"}），Mixin 会把该包下每一个
 * 被 <b>Mixin 自己加载</b>的类都当成 mixin 处理。本接口是<b>普通接口</b>（没有 {@code @Mixin}），
 * 一旦被放进那个包并被 mixin 配置/类加载路径碰到，就是
 * {@code IllegalClassLoadError} → 资源重组失败 → <b>启动崩溃</b>
 * （本工程今天已经因此实际崩过一次，还因此下掉了材质包）。
 * 放 {@code feature/} 包则完全在 Mixin 的管辖范围之外，安全。</p>
 *
 * <h2>四个值的含义（单位与原版基准）</h2>
 *
 * <p>渲染状态上还有一个 {@code skipRendering} 字段，
 * 但它在本工程里<b>从未被读取</b>（只保留一个同名字段用于结构完整；
 * 本工程不把它接进 {@code submit} 的早退条件）。<b>不提供接口方法、不参与任何控制流</b>。</p>
 *
 * <p><b>接口方法数刻意保持 5 个</b>：{@link #hasAdditionalOffset()} 之外，
 * 提交阶段还需要物品的包围盒（x/y/z 三个分量），
 * 本工程<b>没有</b>为它增加接口方法 —— 改用原版提交阶段本来就会算、而且带缓存的
 * {@code state.item.getModelBoundingBox()}，理由与残留差异见
 * {@link ItemEntityPhysicsSubmitor} 的类注释。</p>
 */
public interface ItemEntityPhysicsRenderState
{
    /** @return 这一堆掉落物是否按「3D 方块」处理 */
    boolean isBlock();

    /** @return 实体 {@code xRot} 的搬运值（度）—— 提交阶段施加在 {@code Axis.YP} 上 */
    float getXRot();

    /** @return 实体 {@code yRot} 的搬运值（度）—— 提交阶段施加在 {@code Axis.ZP} 上 */
    float getYRot();

    /** @return 所在方块（或脚下方块）是否属于「需要额外抬升」白名单 */
    boolean hasAdditionalOffset();

    /**
     * 提取阶段：算 {@code isBlock} → 推进实体 {@code xRot} → 算 {@code additionalOffset}
     * → <b>把 {@code entity.getXRot() / getYRot() 搬进渲染状态</b>。
     *
     * <p>最后那一步（{@code rotX = entity.getXRot(); rotY = entity.getYRot();}）
     * 是整个三件套的枢纽：{@code entity.xRot} 在 1.21.9+ 确实不参与渲染，
     * 但它仍然被当作<b>累加器</b>使用 —— 必须靠这一步搬进渲染状态，
     * 提交阶段的 {@code submit} 才有东西可施加。上一版自研方案漏掉的正是这一步。</p>
     *
     * <p>实现方（{@code DropPhysicsStateMixin}）在写完四个字段之后
     * 还会调 {@code ItemEntityPhysicsSubmitor.markPhysicsApplied(this)} 做本帧登记 ——
     * 提交阶段只有登记命中才会接管渲染。那是本工程为了
     * 「暂停 / 非物理模式下不拿过期字段渲染」而加的一层。</p>
     *
     * @param item 当前正在提取渲染状态的掉落物实体（{@code extractRenderState} 的第一个参数）
     */
    void extractPhysic(ItemEntity item);

    /**
     * 把四个搬运字段清零。
     *
     * <p>这是本工程的一层卫生措施：
     * {@code ItemEntityRenderState} 是按渲染器复用的对象，同一份状态会轮流承载不同的掉落物。
     * 在 {@code extractRenderState} 的 HEAD 清零，可以保证
     * 「TAIL 那条写入路径万一没走到」时，提交阶段看到的是原版姿态（全 0），
     * 而不是<b>上一个实体</b>残留的角度。</p>
     *
     * <p>调用方（{@code DropPhysicsRotationMixin}）只在物理模式下调用它；
     * 非物理模式<b>连清零都不做</b>，以保证关闭开关时与原版逐字节等价。</p>
     */
    void resetPhysic();
}
