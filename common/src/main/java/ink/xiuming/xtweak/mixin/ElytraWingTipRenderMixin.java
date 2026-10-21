package ink.xiuming.xtweak.mixin;

import com.mojang.blaze3d.vertex.PoseStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ElytraWingPoints;
import net.minecraft.client.model.object.equipment.ElytraModel;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;

/**
 * 鞘翅翼尖采样（C-1）—— 注入层。逻辑、几何推导、坐标空间与相位差全部写在
 * {@link ElytraWingPoints} 的类注释里；本类<b>只做转发</b>。
 *
 * <h2>为什么是这个注入点</h2>
 *
 * <p>需求要找"能同时拿到<b>已应用实体变换的 PoseStack</b> 与
 * <b>已初始化的 ElytraModel</b>，并且只在渲染某个实体时触发"的位置。
 * 候选逐个 javap 过之后（完整原始输出见
 * {@code _dsh_trail_wingtip/REPORT.md} 阶段一第 4 条），只有
 * {@code ModelFeatureRenderer.renderModel} 三个条件全部满足：</p>
 *
 *
 * <p>反过来说，{@code EquipmentLayerRenderer.renderLayers} 那个注入点虽然本工程已经有
 * {@link ArmorSeeThroughLayerMixin} 挂在那里、看似"可以复用"，
 * 但它的 {@code model} 形参是<b>共享的单例</b>（{@code WingsLayer} 为所有玩家共用
 * 同一个 {@code elytraModel} 实例，只有成年的 / 幼年的两个），
 * 在 HEAD 上读它的 {@code leftWing.xRot} 会读到<b>上一帧</b>摆的姿势 ——
 * 而且上一帧可能是<b>另一个玩家</b>摆的。所以<b>刻意不复用</b>它，
 * 新开一个挂在 {@code ModelFeatureRenderer} 上的 mixin；
 * 与盔甲透明度为什么不会互相干扰，见 {@link ElytraWingPoints} 类注释第 9 节。</p>
 *
 * <h2>靶子身份（javap -p -c，1.21.11 官方映射 jar）</h2>
 *
 * <pre>
 * public class net.minecraft.client.renderer.feature.ModelFeatureRenderer {   // ← class，不是 interface
 *   private final com.mojang.blaze3d.vertex.PoseStack poseStack;              // ← @Shadow 目标
 *   public void render(SubmitNodeCollection, MultiBufferSource$BufferSource,
 *                      OutlineBufferSource, MultiBufferSource$BufferSource);
 *   private void renderBatch(MultiBufferSource$BufferSource, OutlineBufferSource,
 *                            Map&lt;RenderType, List&lt;ModelSubmit&lt;?&gt;&gt;&gt;, MultiBufferSource$BufferSource);
 *   private &lt;S&gt; void renderModel(ModelSubmit&lt;S&gt;, RenderType, VertexConsumer,
 *                              OutlineBufferSource, MultiBufferSource$BufferSource);
 * }
 * </pre>
 *
 * <p>{@code renderModel} 在字节码里<b>只有 1 个</b>（javap 实测，{@code private &lt;S&gt; void}），
 * 而它在 {@code renderBatch} / {@code renderTranslucents} 里各有一处调用点 ——
 * 两处调的<b>都是同一个方法</b>，所以在方法上注入<b>一次</b>就同时覆盖"不透明批次"
 * 与"半透明批次"（同一实体若两种批次都有提交，就会被采样两次，
 * 但两次算出来的是同一个点，后写的覆盖先写的，没有副作用）。
 * {@code defaultRequire: 1} 下唯一命中方法，<b>不需要 ordinal</b>。</p>
 *
 * <p>泛型 {@code &lt;S&gt;} 在字节码里被擦除，{@code ModelSubmit&lt;S&gt;} 的实际类型是
 * {@code Lnet/minecraft/client/renderer/SubmitNodeStorage$ModelSubmit;}、
 * {@code renderModel} 的返回是 {@code V}。所以 {@code method=} 里写<b>完整描述符</b>
 * （{@code renderModel(Lnet/minecraft/client/renderer/SubmitNodeStorage$ModelSubmit;...)V}），
 * 让注解处理器在编译期就能校验签名 —— 描述符写错要到启动的 APPLY 阶段才炸。</p>
 *
 * <p>{@code renderModel} 是 {@code private}：Mixin 允许注入 private 方法
 * （与 {@code @Inject} 到 {@code Minecraft.tick} 之类的公开方法没有区别，
 * 差别只在于本类不能调用它、只能注入它）。</p>
 *
 * <h2>原版顺序与本注入点的位置（javap {@code -p -c ModelFeatureRenderer} 偏移）</h2>
 *
 * <pre>
 * renderModel(...):
 *    0-18:  poseStack.pushPose(); poseStack.last().set(submit.pose());
 *     21:   Model model = submit.model();
 *     48-54: model.setupAnim(submit.state());      ← 原版在这里摆姿势
 *     57-77: model.renderToBuffer(poseStack, ...); ← 这里才真正画
 * </pre>
 *
 * <p>本 mixin 注入 <b>HEAD（偏移 0 之前）</b>：那时 {@code submit.pose()} 已经
 * 是"这一帧提交进来的模型矩阵"，只是 {@code setupAnim} 还没跑。
 * 于是 handler 里自己先调一次 {@code ElytraModel.setupAnim(state)}，
 * 把两个翅膀摆到本帧该有的姿态，再做 {@code translateAndRotate} ——
 * 用的是<b>本帧</b>的 {@code elytraRotX/Y/Z}，不是上一帧残留值。</p>
 *
 * <h2>为什么 handler 里要传 {@code SubmitNodeStorage.ModelSubmit}</h2>
 *
 * <p>本类需要的是 {@code submit} 的 <b>三个分量</b>：{@code pose()}
 * （→ 相机相对的模型矩阵）、{@code model()}（→ 精确的 {@code ElytraModel} 实例）、
 * {@code state()}（→ 精确的 {@code AvatarRenderState}，含实体 id）。
 * {@code java.lang.Record} 的三个访问器都是 {@code public}，直接调即可，
 * 不需要任何 {@code @Shadow} 方法。</p>
 *
 * <p>{@code PoseStack} 那个 {@code @Shadow} 字段本类<b>并不读取</b>
 * （姿势从 {@code submit.pose()} 取，语义更精确 —— 它就是提交那一刻的快照，
 * 而字段里该是"渲染到当前为止"的可变状态）。
 * 之所以还是声明它：它是 {@code renderModel} 里"当前姿势"的唯一权威来源，
 * 留一条 {@code @Shadow} 便于将来核对 / 排错时不必再改一处注入。
 * {@code @Shadow} 只是"声明 + 放宽可见性"，不产生任何注入点，也不影响等价性。</p>
 *
 * <h2>硬约束遵守情况</h2>
 *
 * <ul>
 *   <li>本文件只有一个 {@code @Mixin} 类，没有任何普通类 / 接口 / 匿名类 / 局部类
 *       被塞进 {@code mixin} 包；运行期状态与几何都在
 *       {@code feature/ElytraWingPoints.java}。</li>
 *   <li>目标是 {@code class}（javap 第一行 {@code public class ModelFeatureRenderer}），
 *       mixin 写成 {@code abstract class}。</li>
 *   
 *   <li>没有用任何 MixinExtras 注解（common 子模块没有 MixinExtras）。</li>
 * </ul>
 */
@Mixin(ModelFeatureRenderer.class)
public abstract class ElytraWingTipRenderMixin
{
    /**
     * {@code ModelFeatureRenderer} 内部该"当前正在画"的 {@code PoseStack}。
     *
     * <p>javap：{@code private final com.mojang.blaze3d.vertex.PoseStack poseStack;}
     * —— 非 static 的 private final 字段，可以用 {@code @Shadow} 声明（只读）。
     * 本类当前只用它做"注入点确实落在正确位置"的对照，不参与几何计算
     * （姿势取 {@code submit.pose()}，见类注释）。</p>
     */
    @Shadow
    private PoseStack poseStack;

    /**
     * 在一个模型被真正画出来之前，把它交给翼尖采样器。
     *
     * <p>形参按<b>擦除后的描述符</b>写：{@code ModelSubmit} 带原始类型
     * （不加 {@code <S>}）、{@code state} 用 {@code Object} —— 采样器内部
     * {@code instanceof AvatarRenderState} 判定，非玩家直接忽略。</p>
     *
     * <p>不是 {@code ElytraModel} 的提交<b>在 mixin 里就被挡掉</b>，
     * 连静态方法调用都不发生；采样器内部还有第二重 {@code instanceof}
     * （防将来有人直接调它），两层都在。</p>
     */
    @Inject(
            method = "renderModel(Lnet/minecraft/client/renderer/SubmitNodeStorage$ModelSubmit;"
                    + "Lnet/minecraft/client/renderer/rendertype/RenderType;"
                    + "Lcom/mojang/blaze3d/vertex/VertexConsumer;"
                    + "Lnet/minecraft/client/renderer/OutlineBufferSource;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;)V",
            at = @At("HEAD"))
    @SuppressWarnings("rawtypes")
    private void xtweak$sampleElytraWingTip(SubmitNodeStorage.ModelSubmit submit,
            net.minecraft.client.renderer.rendertype.RenderType renderType,
            com.mojang.blaze3d.vertex.VertexConsumer buffer,
            net.minecraft.client.renderer.OutlineBufferSource outlineBufferSource,
            net.minecraft.client.renderer.MultiBufferSource.BufferSource bufferSource,
            CallbackInfo ci)
    {
        Object model = submit.model();

        if (model instanceof ElytraModel)
        {
            ElytraWingPoints.sample(model, submit.state(), submit.pose());
        }
    }
}
