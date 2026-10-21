package ink.xiuming.xtweak.feature;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;

/**
 * 「掉落物形式 → 物理掉落物」三件套里的 <b>③ 提交阶段</b>：{@code submit(...)} 的实现。
 *
 * <p><b>本类是这次重做的核心。</b>用户上两轮实测都不对（先是「转得更快且方向相反」，
 * 后是「一块板子竖着飘在空中，完全没有物理效果」），根因就是<b>姿态链的顺序不对</b>：
 * 角度算得再对，只要这条链的顺序不对，画出来就一定是错的。
 * 下面把这条链的正确顺序按本工程的整理列出来，再给对应实现。</p>
 *
 * <h2>姿态链的正确顺序（本工程的结论，共 44 步里关键的 12 步）</h2>
 * <ol>
 *   <li>{@code ageInTicks < 1} 直接返回 false（新生成的第一帧交给原版）。</li>
 *   <li>{@code pose.pushPose()}，并包在 {@code try/finally} 里保证 pop。</li>
 *   <li>{@code rand.setSeed(state.seed)}（同一个种子字段）。</li>
 *   <li>{@code getModelCount(state.count)} 拿成堆个数（48/32/16/1 → 5/4/3/2/1）。</li>
 *   <li>取「这一堆是不是按 3D 方块处理」的布尔量（本类里叫 {@code isBlockLike}）。</li>
 *   <li>固定前倾 90°（{@code Axis.XP.rotation(PI / 2)}）。</li>
 *   <li><b>绕 Z 施加实体 {@code yRot}</b>。</li>
 *   <li>{@code ageInTicks != 0} 且（{@code isBlockLike} 或选项非 null）时：
 *       <ul>
 *         <li>{@code isBlockLike} → 平移 {@code (0, -0.2, -0.08)}；</li>
 *         <li>否则命中 {@code hasAdditionalOffset()} → 平移 {@code (0, 0, -0.14 - bobOffset * K)}；</li>
 *         <li>否则 → 平移 {@code (0, 0, -0.04 - bobOffset * K)}；</li>
 *         <li>取方块半高 {@code height}，{@code isBlockLike} 时先 {@code translate(0, height, 0)}；</li>
 *         <li><b>绕 Y 累积实体 {@code xRot}</b> ← 这一步是上一版<b>整条都缺</b>的关键；</li>
 *         <li>{@code isBlockLike} 时再 {@code translate(0, -height, 0)}（让旋转绕方块<b>中心</b>）。</li>
 *       </ul></li>
 *   <li>非「方块类」时整体沿 Z 平移，量是 {@code -0.09375 * (堆数 - 1) * 0.5}。</li>
 *   <li>逐个（{@code index < 堆数}）push、{@code index > 0 && isBlockLike} 时按随机量散开、
 *       调 {@code state.item.submit(...)}、pop；非「方块类」时再沿 Z 前进
 *       {@code 0.09375 * scaleZ}。</li>
 *   <li>最后 {@code pose.popPose()}，返回 true。</li>
 * </ol>
 * <p>常数表：{@code RANDOM_Y_OFFSET_SCALE = 0.05 / (2Π)}、
 * 方块平移 {@code (-0.2, -0.08)}、扁平基准 {@code -0.04}、带额外偏移 {@code -0.14}、
 * 成堆步长 {@code 0.09375} —— 全部落在本类下面的常量里。</p>
 *
 * <h2>关于「方块半高 / 散开幅度」的取值（与另一套做法的唯一实质差异，务必知情）</h2>
 * <p>那套做法是从 {@code ItemStackRenderState.firstLayer()} 取出
 * {@code LayerRenderState.transform}，再用 {@code ItemTransform.scale()} 的 x/y/z 当
 * 「方块半高」与「随机散开幅度」。这两个成员都是 <b>private</b>
 * （{@code javap -p}：{@code private LayerRenderState firstLayer();}、
 * {@code private ItemTransform transform;}），沿用就得再加
 * {@code @Invoker} / {@code @Accessor} mixin（必须写成 interface）。</p>
 * <p><b>本工程刻意不加</b>，改用原版提交阶段本来就会算的那一份
 * {@code state.item.getModelBoundingBox()}（{@code javap -c} 证据：它<b>有缓存</b> ——
 * 第一次算完存进 {@code cachedModelBoundingBox}，之后直接返回；原版
 * {@code ItemEntityRenderer.submit} 自己第一步就调它，所以本类再调一次
 * <b>不产生任何额外计算</b>）：</p>
 * <pre>
 *   height = (float) box.getYsize();
 *   f  = (float) box.getXsize();
 *   f1 = (float) box.getYsize();
 *   f2 = (float) box.getZsize();
 * </pre>
 * <p>取舍理由：{@code ink.xiuming.xtweak.mixin} 是 Mixin 的配置包，往里加<b>接口</b>
 * 会让 Mixin 把它当 mixin 处理 —— 本工程已经因 {@code IllegalClassLoadError} 实际崩过一次
 * （还因此下掉了材质包）。再加两个新注入面换来的只是「散开幅度用 scale 还是用外接盒」
 * 这种二阶差异，不划算。</p>
 * <p><b>残留差异（诚实声明）：</b>对「有厚度的扁平图标」，{@code box.getZsize()} 取的是实际
 * 外接盒，而模型缩放两者量级接近但不相等。
 * 因此<b>成堆（&gt;1 个）的扁平图标</b>沿 Z 的排布间距会略有出入，
 * <b>单个掉落物完全不受影响</b>；{@code isBlockLike == true}（方块类）分支用的是
 * {@code box.getYsize()}，与另一套做法同一个量级。此条属于未实机验证的残余项。</p>
 *
 * <h2>关于「本帧是否由物理模式接管」的登记表 {@link #PHYSICS_RENDER_STATES}</h2>
 * <p>那套做法整个实现只有这一个功能，所以它不需要区分「这一帧该不该接管」。
 * 本工程有三个模式，而<b>暂停</b>与<b>非物理模式</b>下的字段值可能来自别的路径，
 * 所以这里多一层身份登记：{@code extractPhysic} 真正写完字段之后才把这份渲染状态
 * 登记进来；{@link #submit} 只有看到登记命中才接管。</p>
 * <ul>
 *   <li>用 {@link Collections#newSetFromMap(IdentityHashMap)}（<b>身份比较</b>）而不是
 *       {@code HashSet}：{@code ItemEntityRenderState} 没有覆写
 *       {@code equals/hashCode}，但用身份集合能把意图写死，
 *       将来别人给它加 {@code equals} 也不会让这张表退化。</li>
 *   <li>容量上限 {@link #MAX_TRACKED_STATES}：渲染状态是按渲染器复用的有限对象，
 *       拿掉「异常路径下无限增长」这一个可能性。</li>
 *   <li>只在渲染线程访问（{@code extractRenderState} 与 {@code submit} 都在渲染线程），
 *       不需要并发容器。</li>
 * </ul>
 *
 * <h2>关闭开关 / 非物理模式时的等价性</h2>
 * <p>调用方 {@code DropPhysicsRenderMixin} 的第一句就是
 * {@link DropStyleManager#isPhysicsMode()}，为 false 时<b>直接 return</b>：
 * 不 push/pop 姿势栈、不读任何渲染状态字段、不 {@code setSeed}、不 cancel，
 * 也不会走到本方法。原版 {@code submit} 的字节码原样执行 ⇒ 与原版<b>逐帧一致</b>。</p>
 */
public final class ItemEntityPhysicsSubmitor
{
    /**
     * {@code 0.05 / (Math.PI * 2)} —— 把 {@code state.bobOffset} 换算成 Z 方向微小平移。
     */
    private static final double RANDOM_Y_OFFSET_SCALE = 0.05 / (Math.PI * 2);

    /** 方块类的 Y 平移（姿态链里 {@code isBlockLike} 分支）。 */
    private static final float BLOCK_Y_OFFSET = -0.2F;

    /** 方块类的 Z 平移（姿态链里 {@code isBlockLike} 分支）。 */
    private static final float BLOCK_Z_OFFSET = -0.08F;

    /** 普通扁平图标的 Z 平移基准（姿态链里的 fallback 分支）。 */
    private static final float FLAT_OFFSET_Z = -0.04F;

    /** 命中 {@code hasAdditionalOffset()} 的扁平图标的 Z 平移基准。 */
    private static final float FLAT_OFFSET_Z_WITH_EXTRA = -0.14F;

    /** 扁平图标成堆时沿 Z 的排布间距系数（原版那个 {@code 0.09375F}）。 */
    private static final float FLAT_STACK_STEP_Z = 0.09375F;

    /** 登记表容量上限（见类注释）。 */
    private static final int MAX_TRACKED_STATES = 4096;

    /**
     * 本帧真正被物理模式写了字段的渲染状态集合（身份比较）。
     *
     * <p>只有 {@code extractPhysic} 写完后登记的、且这一帧还在表里的状态才会被
     * {@link #submit} 接管；否则一律让原版去画。</p>
     */
    private static final Set<ItemEntityRenderState> PHYSICS_RENDER_STATES =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private ItemEntityPhysicsSubmitor()
    {
    }

    /**
     * 由 {@code DropPhysicsStateMixin#extractPhysic} 在写完四个字段之后调用，
     * 把这份渲染状态登记为「本帧由物理模式负责」。
     *
     * @param state 刚写完字段的渲染状态
     */
    public static void markPhysicsApplied(ItemEntityRenderState state)
    {
        if (state == null)
        {
            return;
        }

        if (PHYSICS_RENDER_STATES.size() >= MAX_TRACKED_STATES
                && PHYSICS_RENDER_STATES.contains(state) == false)
        {
            // 渲染状态是按渲染器复用的有限对象，正常永远到不了这里；
            // 真到了也宁可退回原版渲染，也不要让这张表无限长。
            PHYSICS_RENDER_STATES.clear();
        }

        PHYSICS_RENDER_STATES.add(state);
    }

    /**
     * 按姿态链顺序提交这一堆掉落物。
     *
     * <p>本工程把一个纯客户端场景的条件收敛掉了：另一套写法会额外判
     * {@code mc.options != null} 来为「无 GUI」场景兜底；本工程是纯客户端且一定有
     * {@code Minecraft.getInstance()}，所以条件只留 {@code state.ageInTicks != 0}，行为等价。</p>
     *
     * @param state     本帧的渲染状态（提取阶段已经写好四个搬运字段并登记过）
     * @param pose      提交阶段的姿势栈
     * @param collector 提交节点收集器
     * @param camera    相机渲染状态（收下未用，只为与调用点签名一致）
     * @param rand      用的是 {@code ItemEntityRenderer} 的 {@code RandomSource} 字段
     *                  （本工程由 {@code DropPhysicsRenderMixin} 的 {@code @Shadow} 提供）
     * @return {@code true} 表示本类已经完整画完这一堆掉落物，调用方应当
     *         {@code super.submit(...)} + {@code ci.cancel()}；
     *         {@code false} 表示<b>什么都不做</b>，原版方法原样跑完
     */
    public static boolean submit(ItemEntityRenderState state, PoseStack pose,
            SubmitNodeCollector collector, CameraRenderState camera, RandomSource rand)
    {
        // (a) 新生成 / 刚出现的掉落物第一帧不接管，交给原版，避免开局一瞬间的姿态跳变
        if (state.ageInTicks < 1.0F)
        {
            return false;
        }

        if ((state instanceof ItemEntityPhysicsRenderState) == false)
        {
            return false;
        }

        if (PHYSICS_RENDER_STATES.contains(state) == false)
        {
            // 本帧这份渲染状态没有被物理模式写过（例如暂停中、或还原生路径）：
            // 绝不拿可能过期的字段去渲染，直接让原版画
            return false;
        }

        ItemEntityPhysicsRenderState ext = (ItemEntityPhysicsRenderState) (Object) state;

        pose.pushPose();

        try
        {
            // 与原版同一个种子字段，保证随机散开结果一致
            rand.setSeed(state.seed);

            int modelCount = DropStyleManager.getModelCount(state.count);

            // 这一堆掉落物是按「3D 方块」处理，还是按「扁平图标」处理
            boolean isBlockLike = ext.isBlock();

            // 「方块半高 / 散开幅度」用原版自己就会算、而且带缓存的
            // 外接盒尺寸代替（理由与残留差异见类注释）。
            AABB box = state.item.getModelBoundingBox();
            float boxSizeX = (float) box.getXsize();
            float boxSizeY = (float) box.getYsize();
            float boxSizeZ = (float) box.getZsize();

            // 固定前倾 90°：把 GUI 姿态的模型「立起来」，走弧度入口。
            pose.mulPose(Axis.XP.rotation((float) Math.PI / 2));

            // 实体 yRot → 绕 Z（水平朝向）
            pose.mulPose(Axis.ZP.rotation(ext.getYRot()));

            if (state.ageInTicks != 0.0F)
            {
                // 三种 Z 微调：方块类 / 命中额外偏移的扁平图标 / 普通扁平图标
                if (isBlockLike)
                {
                    pose.translate(0.0F, BLOCK_Y_OFFSET, BLOCK_Z_OFFSET);
                }
                else if (ext.hasAdditionalOffset())
                {
                    pose.translate(0.0F, 0.0F, FLAT_OFFSET_Z_WITH_EXTRA - state.bobOffset * RANDOM_Y_OFFSET_SCALE);
                }
                else
                {
                    pose.translate(0.0F, 0.0F, FLAT_OFFSET_Z - state.bobOffset * RANDOM_Y_OFFSET_SCALE);
                }

                // 抬起「半高」，让下面的旋转绕方块中心而不是底面
                if (isBlockLike)
                {
                    pose.translate(0.0F, boxSizeY, 0.0F);
                }

                // ★ 累积翻滚角 → 绕 Y（这条姿态链的关键一步）
                pose.mulPose(Axis.YP.rotation(ext.getXRot()));

                if (isBlockLike)
                {
                    pose.translate(0.0F, -boxSizeY, 0.0F);
                }
            }

            // 扁平图标成堆时先整体沿 Z 排开（X / Y 方向不平移）
            if (isBlockLike == false)
            {
                float stackOffsetX = 0.0F;
                float stackOffsetY = 0.0F;
                float stackOffsetZ = -FLAT_STACK_STEP_Z * (modelCount - 1) * 0.5F;
                pose.translate(stackOffsetX, stackOffsetY, stackOffsetZ);
            }

            // 物品模型自身的缩放，用来决定随机散开的幅度
            float scaleX = boxSizeX;
            float scaleY = boxSizeY;
            float scaleZ = boxSizeZ;

            for (int index = 0; index < modelCount; ++index)
            {
                pose.pushPose();

                try
                {
                    if (index > 0 && isBlockLike)
                    {
                        float offsetX = (rand.nextFloat() * 2.0F - 1.0F) * scaleX;
                        float offsetY = (rand.nextFloat() * 2.0F - 1.0F) * scaleY;
                        float offsetZ = (rand.nextFloat() * 2.0F - 1.0F) * scaleZ;
                        pose.translate(offsetX, offsetY, offsetZ);
                    }

                    // 直接调 ItemStackRenderState.submit(pose, collector, light, overlay, outline)
                    state.item.submit(pose, collector, state.lightCoords,
                            OverlayTexture.NO_OVERLAY, state.outlineColor);
                }
                finally
                {
                    pose.popPose();
                }

                // 扁平图标每画完一个就沿 Z 前进一格；X / Y 方向不动
                if (isBlockLike == false)
                {
                    pose.translate(0.0F, 0.0F, FLAT_STACK_STEP_Z * scaleZ);
                }
            }
        }
        finally
        {
            pose.popPose();
        }

        return true;
    }
}
