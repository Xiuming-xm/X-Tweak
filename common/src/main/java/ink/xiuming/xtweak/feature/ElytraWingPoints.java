package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;

import org.joml.Vector3f;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.object.equipment.ElytraModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.phys.Vec3;

/**
 * <b>鞘翅翼尖采样器（C-1）</b> —— 渲染线程上把 {@code ElytraModel} 两个翅膀的
 * <b>翼尖局部坐标</b>沿模型矩阵变换成<b>世界坐标</b>，按<b>实体 id</b> 缓存"最近一次采样"，
 * 供 {@link WingTrail} 在 tick 阶段（撒粒子时）安全读取。
 *
 * <h2>1. 为什么要有这个东西</h2>
 *
 * <p>改造前 {@link WingTrail} 的两条拖尾锚点是<b>固定常量偏移</b>
 * （{@link WingTrail#LANE_SPACING} / {@link WingTrail#HEIGHT_OFFSET} /
 * {@link WingTrail#WING_VERTICAL_OFFSET}）从玩家中线算出来的 ——
 * 也就是说发射点<b>永远在"玩家位置 + 常量"</b>，与鞘翅模型此刻到底张成什么姿态无关。
 * 本类让发射点跟随<b>真实翅尖</b>：翅膀收拢 / 展开、滑翔时的
 * {@code elytraRotX/Y/Z} 全都会体现到采样结果里。</p>
 *
 * <h2>2. 本类采用的技术路线</h2>
 *
 * <p>本工程先前评估过一条「在渲染事件里反查 {@code ModelSubmit}」的路线，
 * 本轮<b>只取它的核心思路</b>，一行代码都没有沿用：</p>
 *
 * <ul>
 *   <li>核心思路是有一个 {@code 翼尖采样器}，把"翼尖的<b>局部坐标</b>"沿
 *       {@code ModelPart} 树做变换得到世界坐标
 *       （{@code computeTransformedWingTip} →
 *       {@code transformLocalPoint}：先 {@code elytraRoot.translateAndRotate(stack)}，
 *       再 {@code wingRoot.translateAndRotate(stack)}，最后把齐次坐标乘 4×4 矩阵）。</li>
 * </ul>
 *
 * <p><b>本类的写法与该路线完全不同</b>：那条路线是在 {@code WorldRenderEvents.AFTER_ENTITIES}
 * 里用 {@code SubmitNodeStorage} 反查 {@code ModelSubmit}（为此还要额外的
 * {@code ModelFeatureStorageAccessor} / {@code RecorderMixin} 两个 mixin），
 * 再自己重建一个 {@code PoseStack} 出来；本类改为在
 * {@code ModelFeatureRenderer.renderModel(...)} 的 <b>HEAD</b> 注入 ——
 * 那里原版自己就把 {@code ModelSubmit}（含 {@code pose} 与 {@code model}）
 * 和 {@code state} 交到手上，<b>不需要反查、不需要额外访问器</b>。</p>
 *
 * <h2>3. 几何：翼尖局部点是怎么定出来的（javap 证据）</h2>
 *
 * <p>{@code javap -p -c net.minecraft.client.model.object.equipment.ElytraModel}
 * 的 {@code createLayer()}：</p>
 *
 * <pre>
 * left_wing  : CubeListBuilder.texOffs(22, 0)
 *              .addBox(-10.0f, 0.0f, 0.0f, 10.0f, 20.0f, 2.0f, new CubeDeformation(1.0f))
 *              PartPose.offsetAndRotation( 5.0f, 0.0f, 0.0f,  0.2617994f, 0.0f, -0.2617994f)
 * right_wing : CubeListBuilder.texOffs(22, 0).mirror()
 *              .addBox(  0.0f, 0.0f, 0.0f, 10.0f, 20.0f, 2.0f, new CubeDeformation(1.0f))
 *              PartPose.offsetAndRotation(-5.0f, 0.0f, 0.0f,  0.2617994f, 0.0f,  0.2617994f)
 * </pre>
 *
 * <p>{@code CubeDeformation(1.0f)} 的构造器把三个 grow 分量都设成 1
 * （javap {@code CubeDeformation.(F)V} → {@code this(f, f, f)}），
 * 于是方块沿每个轴各向外长 1px：</p>
 *
 * <pre>
 * left_wing  角点范围 x ∈ [-11, -1]、y ∈ [-1, 21]、z ∈ [-1, 3]
 * right_wing 角点范围 x ∈ [  1, 11]、y ∈ [-1, 21]、z ∈ [-1, 3]
 * </pre>
 *
 * <p>取<b>外-下-后</b>那个角点（|x| 最大 = 最外侧、y 最大 = 模型空间朝脚底、
 * z 最大 = 朝身后），得到本类的两个局部常量：</p>
 *
 * <pre>
 * LEFT_WING_TIP_LOCAL  = (-11/16, 21/16, 3/16)
 * RIGHT_WING_TIP_LOCAL = ( 11/16, 21/16, 3/16)
 * </pre>
 *
 * <p>与常见的 {@code VANILLA_*_WING_TIP} <b>数值一致</b> —— 但那是<b>独立推导</b>出来的
 * （其形态是读它的常量，本类是读原版 {@code createLayer} 的 addBox 参数自己算的），
 * 两条路得到同一个点，等于互相校验。</p>
 *
 * <h2>4. 为什么要 {@code setupAnim} 之后再变换（本类最关键的一步）</h2>
 *
 * <p>{@code javap -p -c net.minecraft.client.renderer.feature.ModelFeatureRenderer}
 * 的 {@code renderModel(...)} 顺序是：</p>
 *
 * <pre>
 *   21: ModelSubmit.model()      ← 取出模型
 *   48: Model.setupAnim(state)   ← 先按本帧的 render state 摆姿势
 *   57: Model.renderToBuffer(poseStack, ...)  ← 再真正画
 * </pre>
 *
 * <p>也就是说 {@code setupAnim} 是在<b>渲染期</b>才被调用的，而
 * {@code ModelFeatureRenderer.envModel} 的 HEAD <b>正好在这之前</b>。
 * 而 {@code ElytraModel.setupAnim(HumanoidRenderState)} 干的事情就是把
 * {@code state.elytraRotX/Y/Z} 与 {@code isCrouching} 写进两个
 * {@code ModelPart} 的 {@code xRot/yRot/zRot/y}（javap 实测：全是
 * {@code getfield HumanoidRenderState.elytraRot* → putfield ModelPart.*Rot}）。</p>
 *
 * <p>所以本类在 HEAD 里<b>自己先调一次 {@code setupAnim}</b>，把两个翅膀摆到本帧
 * 该有的姿态，再做 {@code translateAndRotate}。这样采样用的是<b>本帧</b>的
 * {@code elytraRot*}，不是上一帧残留的值，也不需要重现它的旋转数学。</p>
 *
 * <h2>5. 变换链：为什么只做 wing 部件的 {@code translateAndRotate}</h2>
 *
 * <p>{@code javap -p -c ModelPart} 的 {@code render(...)} 末尾会用
 * {@code children.values()} 递归渲染子部件；而 {@code ElytraModel.createLayer()}
 * 是 {@code MeshDefinition.getRoot().addOrReplaceChild("left_wing", ...)}
 * —— 两个翅膀直接挂在 <b>root</b> 上，root 自己没有 cube、也没有 PartPose。
 * 于是渲染时 root 的 {@code translateAndRotate} 是"平移 (0,0,0) + 无旋转 + 无缩放"，
 * <b>等价于恒等变换</b>，可以安全跳过（跳过它等价于对 root 也调用一次
 * 「平移 (0,0,0) + 无旋转 + 无缩放」，结果相同）。</p>
 *
 * <h2>6. 坐标空间：为什么最后要加相机位置</h2>
 *
 * <p>1.21.9+ 的 {@code PoseStack} 是<b>相机相对</b>的。
 * javap {@code -p -c EntityRenderDispatcher.submit(...)} 的调用点在
 * {@code LevelRenderer.submitEntities} 里：</p>
 *
 * <pre>
 * 86: aload 12                              // EntityRenderState
 * 88: getfield EntityRenderState.x:D
 * 91: dload 5                               // = cameraRenderState.pos.x
 * 93: dsub                                  // x - cameraX
 * ...（y / z 同样）
 * 112: EntityRenderDispatcher.submit(state, cameraState, x-camX, y-camY, z-camZ, poseStack, collector)
 * </pre>
 *
 * <p>而 {@code submit} 内部第一件事就是 {@code PoseStack.translate(dx, dy, dz)}
 * （javap 偏移 44-57）。所以模型矩阵把局部点变换出来的是
 * <b>相机相对坐标</b>，要再加回 {@code Camera.position()}（绝对世界坐标）
 * 才是 {@code Level.addParticle} 需要的世界坐标。相机位置取自
 * {@code Minecraft.getGameRenderer().getMainCamera().position()}
 * （javap：{@code public net.minecraft.world.phys.Vec3 position()},
 * {@code public net.minecraft.client.Camera getMainCamera()}）。</p>
 *
 * <h2>7. 分帧与失效（"拿不到就安静回退"）</h2>
 *
 * <ul>
 *   <li>缓存键是 <b>实体 id</b>（{@link AvatarRenderState#id}），
 *       因为 {@code wingTrailSpan = ALL} 时视野里每个玩家的两个翼尖都要被采样。</li>
 *   <li>每条样本带一个 <b>游戏刻</b> 时间戳（{@link WingTrail#currentTick()}）。
 *       读取 {@link #lookup(int)} 时只接受 <b>最近 {@value #MAX_SAMPLE_AGE_TICKS} 刻内</b>
 *       被刷新过的样本。视锥外 / 灵魂出窍（相机≠玩家，本体不再被渲染）/ 模型不可见 /
 *       实体根本没被提交 —— 这些情况下 {@code renderModel} 根本不会跑，
 *       样本停在旧值上，几次刻之后自然被这份新鲜度过期挡掉，于是
 *       {@link WingTrail} 那条路径<b>安静地走回原来的常量偏移</b>。</li>
 *   <li><b>绝不对返回值做任何假设</b>：{@link #lookup(int)} 拿不到就返回 {@code null}，
 *       空 {code double[]}、空 {@link Vec3}、抛异常这三种情况都不会出现。
 *       采样/变换全程包在 {@code try/catch (Throwable)} 里 —— 渲染期任何意外
 *       都不应该把整个客户端带崩，最坏结果也只是"这一帧没有样本"。</li>
 *   <li>清理在 {@link WingTrail#onPlayerTick} 里顺带做（那里本来就有
 *       {@code pruneState}）：每 {@value #MAX_SAMPLE_AGE_TICKS} 刻扫一遍，
 *       丢掉过期条目，保证上限 {@value #MAX_TRACKED_ENTITIES} 不会跨世界泄漏。</li>
 * </ul>
 *
 * <h2>8. 相位差（写清楚，免得被当成 bug）</h2>
 *
 * <p>{@link WingTrail#onPlayerTick} 挂在 {@code Player.tick()} 的 TAIL（每刻一次），
 * 而本类是<b>渲染线程每帧一次</b>。客户端主循环是
 * <b>先 tick（最多 10 次补齐）再渲染</b>，所以同一帧里<b>渲染在后</b>：
 * 第 N 刻的 {@code Player.tick()} 读到的是"第 N 刻之前最后一次渲染"写下的样本，
 * 大约 <b>1 帧</b>的滞后（<b>不是</b> 1 tick）。</p>
 *
 * <p><b>不需要额外插值</b>：位置本身已经在 <b>渲染状态抽取</b>阶段按 partialTick
 * 插值过了（{@code AvatarRenderer.extractRenderState} → partialTick），
 * 模型姿态也是同一帧抽取出来的（{@code HumanoidRenderState.elytraRotX = elytraAnimationState.getRotX(partialTick)}，
 * javap {@code HumanoidMobRenderer.extractHumanoidRenderState} 偏移 161-191，
 * 由 {@code AvatarRenderer.extractRenderState} 偏移 14 调用 —— 所以<b>玩家也走这条路</b>）。
 * 也就是说采样点天然落在<i>"最后渲染的那一帧"的插值位置</i>上，
 * 再叠一层 partialTick 插值只会把两个不同时刻的插值混在一起。
 * 真正的误差只有上面那 1 帧的相位差。</p>
 *
 * <h2>9. 与「盔甲透明度」会不会互相干扰</h2>
 *
 * <p>{@link ink.xiuming.xtweak.mixin.ArmorSeeThroughLayerMixin}
 * 挂在 {@code EquipmentLayerRenderer.renderLayers} 上，本类挂在
 * {@code ModelFeatureRenderer.renderModel} 上 —— <b>两个不同的类、不同的注入点</b>，
 * 唯一的交集是"都在渲染鞘翅这一帧里跑"：盔甲透明度改的是 {@code submitModel} 的
 * {@code RenderType} 与顶点色 alpha，本类只<b>读</b> {@code ModelSubmit} 的
 * {@code pose}/{@code model}/{@code state} 三个分量，<b>不写任何渲染状态</b>
 * （唯一写的是本身的缓存 Map 与 {@code ElytraModel} 的姿势字段，
 * 而后者紧接着就会被原版自己的 {@code setupAnim} 按同样参数再写一遍）。
 * 所以两者互不干扰。</p>
 */
public final class ElytraWingPoints
{
    /**
     * 翼尖在 {@code ElytraModel.leftWing} 部件内的局部坐标
     * （单位：格，模型像素 / 16）。
     *
     * <p>推导见类注释第 3 节：{@code left_wing} 的 {@code addBox(-10, 0, 0, 10, 20, 2)}
     * 加 {@code CubeDeformation(1)} 之后的<b>外-下-后</b>角点 = {@code (-11, 21, 3)} px。</p>
     */
    private static final Vec3 LEFT_WING_TIP_LOCAL = new Vec3(-11.0 / 16.0, 21.0 / 16.0, 3.0 / 16.0);

    /**
     * 翼尖在 {@code ElytraModel.rightWing} 部件内的局部坐标。
     *
     * <p>与左边关于 {@code x} 严格对称：{@code right_wing} 的
     * {@code addBox(0, 0, 0, 10, 20, 2)} 加 {@code CubeDeformation(1)} →
     * {@code (11, 21, 3)} px。</p>
     */
    private static final Vec3 RIGHT_WING_TIP_LOCAL = new Vec3(11.0 / 16.0, 21.0 / 16.0, 3.0 / 16.0);

    /** 样本存活多少<b>游戏刻</b>之后就认为失效（读取时拒收，顺带被清理掉）。 */
    private static final long MAX_SAMPLE_AGE_TICKS = 4L;

    /** 缓存里最多保留多少个实体（远超正常视野人数，纯属防爆）。 */
    private static final int MAX_TRACKED_ENTITIES = 512;

    /** 清理间隔（游戏刻）。 */
    private static final long PRUNE_INTERVAL_TICKS = 200L;

    /** 按<b>实体 id</b> 缓存"最近一次采样"。 */
    private static final Map<Integer, Entry> SAMPLES = new HashMap<>();

    private static long lastPruneTick;

    private ElytraWingPoints()
    {
    }

    // ------------------------------------------------------------------
    // 渲染线程写入侧（由 mixin 调用）
    // ------------------------------------------------------------------

    /**
     * 渲染某一个实体时，采样它左右两个翼尖的世界坐标。
     *
     * <p>由 {@link ink.xiuming.xtweak.mixin.ElytraWingTipRenderMixin} 在
     * {@code ModelFeatureRenderer.renderModel} 的 HEAD 调用，
     * 传入的是原版刚刚从 {@code ModelSubmit} 里取出来的
     * {@code model} / {@code state} / {@code pose}。</p>
     *
     * <p><b>本方法不会抛异常、不会有副作用泄漏</b>：整段包在
     * {@code try/catch (Throwable)} 里，任何异常都只是"这一帧没采到样"。
     * 总开关关闭时第一行就返回，连 {@code gameRenderer} 都不会去取。</p>
     *
     * @param model 本次提交的模型（调用方保证非 null；不是 {@code ElytraModel} 时返回）
     * @param state 本次提交的 render state（不是 {@link AvatarRenderState} 时返回，
     *              因为非玩家的类人生物不需要拖尾、也没有稳定的实体 id）
     * @param pose  本次提交所捕获的模型矩阵（{@code ModelSubmit.pose()}，相机相对）
     */
    public static void sample(Object model, Object state, PoseStack.Pose pose)
    {
        try
        {
            sampleUnchecked(model, state, pose);
        }
        catch (Throwable ignored)
        {
            // 渲染期绝不把异常抛出去：最坏就是这一帧没有样本，读取侧会安静回退。
        }
    }

    private static void sampleUnchecked(Object model, Object state, PoseStack.Pose pose)
    {
        if (WingTrail.isEnabled() == false)
        {
            // 总开关关闭 = 这个功能等于不存在：连相机都不取。
            return;
        }

        // 两个 instanceof 都写成"正向"分支：反向判断（`x instanceof T t == false`）下
        // 模式变量不在作用域里（javac 实测报"找不到符号"），正向写没有这个问题。
        if (model instanceof ElytraModel elytra)
        {
            // 只有玩家有稳定的实体 id（AvatarRenderState.id）。
            // 骑着鞘翅的其它类人生物不需要拖尾，直接不采。
            if (state instanceof AvatarRenderState avatar)
            {
                if (pose != null && isFirstPersonSelf(avatar) == false)
                {
                    sampleModel(elytra, avatar, pose);
                }
            }
        }
    }

    /**
     * 这一次提交是不是「第一人称下的玩家自己」。
     *
     * <p><b>必须跳过它</b>（2026-10-19 用户实测：第一人称尾迹乱飘，关掉本功能的
     * 「鞘翅尾尖」就正常）。原因：</p>
     *
     * <p>第一人称时本地玩家<b>也会</b>走到 {@code ModelFeatureRenderer.renderModel}
     * 这条路径（原版要在第一人称里画自己的手臂 / 手部模型），但那条路径上的
     * {@code PoseStack} 已经被<b>手臂 / 手持物</b>的变换链改过，
     * 不再是「实体 → 身体」的模型矩阵。我们在 {@link #sampleModel} 里把
     * 「翼尖局部坐标」乘上这个矩阵，算出来的点自然就飞了 ——
     * 表现正是「尾迹在第一人称乱飘」。</p>
     *
     * <p>第一人称本来也看不见自己的鞘翅（除了那对手臂），所以直接不采样，
     * 让尾迹保持第三人称最后那一次的采样值即可。切到第三人称后立刻恢复正常采样。</p>
     */
    private static boolean isFirstPersonSelf(AvatarRenderState avatar)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.options == null)
        {
            return false;
        }

        // 不是本地玩家 ⇒ 永远是"别人"，照常采样
        if (avatar.id != minecraft.player.getId())
        {
            return false;
        }

        return minecraft.options.getCameraType().isFirstPerson();
    }

    private static void sampleModel(ElytraModel elytra, AvatarRenderState avatar, PoseStack.Pose pose)
    {
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = minecraft.gameRenderer.getMainCamera();

        if (camera.isInitialized() == false)
        {
            return;
        }

        // 把两个翅膀摆到"本帧"该有的姿态（见类注释第 4 节）：
        // 原版的 setupAnim 在 renderModel 里晚于本注入点，晚一点也会按同样参数再写一遍。
        elytra.setupAnim(avatar);

        // 两个 wing 部件是 private、没有 getter，只能经 @Accessor（see ElytraWingModels）。
        if (elytra instanceof ElytraWingModels wings)
        {
            // 成本说明（如实）：每次采样 new 两个 PoseStack（各自内部还有一个 Pose）。
            // 这是刻意选择的"不共享可变状态"：同一个 ElytraModel 实例可能在同一帧里
            // 被提交两次（不透明批次 + 附魔光效批次），共享一个临时栈要额外保证
            // 状态机正确；而每帧每实体两个小对象（几十字节）的量级
            // 与常见实现"每帧每个 emitter 新建 Trail.Point"相当，不构成新的性能风险。
            PoseStack stack = new PoseStack();
            stack.last().set(pose);
            wings.xtweak$getLeftWing().translateAndRotate(stack);
            Vec3 left = toWorld(stack, LEFT_WING_TIP_LOCAL, camera);

            stack = new PoseStack();
            stack.last().set(pose);
            wings.xtweak$getRightWing().translateAndRotate(stack);
            Vec3 right = toWorld(stack, RIGHT_WING_TIP_LOCAL, camera);

            store(avatar.id, left, right);
        }
    }

    /** 把翼尖局部点沿当前 {@code stack} 变换成世界坐标（相机相对 → 加相机位置）。 */
    private static Vec3 toWorld(PoseStack stack, Vec3 local, Camera camera)
    {
        Vector3f transformed = new Vector3f((float) local.x, (float) local.y, (float) local.z);
        stack.last().pose().transformPosition(transformed);
        Vec3 cameraPosition = camera.position();

        return new Vec3(
                transformed.x() + cameraPosition.x,
                transformed.y() + cameraPosition.y,
                transformed.z() + cameraPosition.z);
    }

    private static void store(int entityId, Vec3 left, Vec3 right)
    {
        long tick = WingTrail.currentTick();
        Entry entry = SAMPLES.get(entityId);

        if (entry == null)
        {
            if (SAMPLES.size() >= MAX_TRACKED_ENTITIES)
            {
                return;
            }

            entry = new Entry();
            SAMPLES.put(entityId, entry);
        }

        entry.tick = tick;
        entry.left = left;
        entry.right = right;
    }

    // ------------------------------------------------------------------
    // tick 线程读取侧
    // ------------------------------------------------------------------

    /**
     * 取某个实体"最近一次采样"的左右翼尖世界坐标（<b>每侧一个新数组</b>，
     * 调用方可以安全持有）。
     *
     * <p><b>安全契约</b>：拿不到、过期、任何一侧缺失 ⇒ 返回 {@code null}。
     * 绝不抛异常、绝不返回带 null 元素的数组。</p>
     *
     * <p>数组下标与 {@link WingTrail#LANE_LEFT} / {@link WingTrail#LANE_RIGHT}
     * 一致：{@code [0] = 左翼尖}、{@code [1] = 右翼尖}。
     * <b>两条必须来自同一帧</b>：只要一侧没采到就整体作废 ——
     * 混着用会出现"一条跟翼尖、另一条还是常量偏移"的错位观感。</p>
     */
    public static Vec3[] lookup(int entityId)
    {
        Entry entry = SAMPLES.get(entityId);
        long now = WingTrail.currentTick();

        if (entry == null || entry.left == null || entry.right == null)
        {
            return null;
        }

        if (now < entry.tick || now - entry.tick > MAX_SAMPLE_AGE_TICKS)
        {
            // 太旧（或倒流）：视锥外 / 灵魂出窍 / 模型不可见 / 已不再渲染。
            return null;
        }

        return new Vec3[] { entry.left, entry.right };
    }

    /**
     * 丢掉过期条目（按<b>游戏刻</b>算）。由 {@link WingTrail#onPlayerTick}
     * 每 {@value #PRUNE_INTERVAL_TICKS} 刻调用一次 —— 那里本来就有
     * {@code pruneState}，顺带扫一遍即可，不额外加注入点。
     */
    public static void prune()
    {
        long now = WingTrail.currentTick();

        if (now - lastPruneTick <= PRUNE_INTERVAL_TICKS)
        {
            return;
        }

        lastPruneTick = now;

        List<Integer> stale = new ArrayList<>();

        for (Map.Entry<Integer, Entry> item : SAMPLES.entrySet())
        {
            Entry entry = item.getValue();

            if (entry.left == null || entry.right == null || now - entry.tick > MAX_SAMPLE_AGE_TICKS)
            {
                stale.add(item.getKey());
            }
        }

        for (int id : stale)
        {
            SAMPLES.remove(id);
        }
    }

    /** 调试 / 自检用：当前缓存了多少个实体。 */
    public static int trackedCount()
    {
        return SAMPLES.size();
    }

    /** 一个实体的最近一次采样。 */
    private static final class Entry
    {
        private long tick = Long.MIN_VALUE;
        private Vec3 left;
        private Vec3 right;

        private Entry()
        {
        }
    }
}
