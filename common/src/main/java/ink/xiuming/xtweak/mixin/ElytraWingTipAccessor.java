package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import ink.xiuming.xtweak.feature.ElytraWingModels;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.object.equipment.ElytraModel;

/**
 * {@code ElytraModel} 两个翅膀部件的 <b>访问器</b>（C-1 用）。
 *
 * <h2>为什么必须要它</h2>
 *
 * <p>{@code javap -p net.minecraft.client.model.object.equipment.ElytraModel}
 * 的原始输出：</p>
 *
 * <pre>
 * public class net.minecraft.client.model.object.equipment.ElytraModel
 *         extends net.minecraft.client.model.EntityModel&lt;net.minecraft.client.renderer.entity.state.HumanoidRenderState&gt; {
 *   public static final net.minecraft.client.model.geom.builders.MeshTransformer BABY_TRANSFORMER;
 *   private final net.minecraft.client.model.geom.ModelPart rightWing;   // ← private
 *   private final net.minecraft.client.model.geom.ModelPart leftWing;    // ← private
 *   public net.minecraft.client.model.object.equipment.ElytraModel(net.minecraft.client.model.geom.ModelPart);
 *   public static net.minecraft.client.model.geom.builders.LayerDefinition createLayer();
 *   public void setupAnim(net.minecraft.client.renderer.entity.state.HumanoidRenderState);
 *   public void setupAnim(java.lang.Object);
 *   static {};
 * }
 * </pre>
 *
 * <p>两个字段都是 {@code private}，<b>没有任何 public getter</b>。
 * 本工程 common 子模块<b>没有 AccessWidener</b>（{@code fabric/build.gradle} 里的
 * {@code accessWidenerPath} 指向 common，但 common 自己并没有放出 {@code .accesswidener}
 * 文件，也没有为 1.21.11 的官方映射准备任何 AW 条目），所以"直接读"这条路走不通 ——
 * 编译期实测报错原文：</p>
 *
 * <pre>
 * ElytraWingPoints.java:308: 错误: leftWing 在 ElytraModel 中是 private 访问控制
 *         elytra.leftWing.translateAndRotate(stack);
 * ElytraWingPoints.java:313: 错误: rightWing 在 ElytraModel 中是 private 访问控制
 *         elytra.rightWing.translateAndRotate(stack);
 * </pre>
 *
 * <p>因此改用 Mixin 官方的 <b>{@code @Accessor}</b>：它由 Mixin 在启动期（APPLY 阶段）
 * 把目标字段的访问级别放宽并生成 getter，<b>不改任何构建配置</b>、
 * 也不需要 {@code @Shadow} 那种"字段必须写在 mixin 类里"的写法
 * （{@code @Shadow} 是给 mixin 内部用的，外面的 {@code feature/} 类看不到）。
 * 本工程的 {@code DropLayerAccessor} / {@code FishingHookAccessor} /
 * {@code StackedBarsGuiAccessor} 等既有文件用的是同一套做法。</p>
 *
 * <h2>它只读，且不产生任何注入点</h2>
 *
 * <p>{@code @Accessor} 与 {@code @Invoker} 一样属于"接口型 mixin"：
 * <b>不写 {@code @Inject}/{@code @Redirect}，也不改动目标方法体</b>，
 * 只是在目标类上多出两个 {@code public} 的 getter 方法。
 * 所以它对原版行为<b>零影响</b>，对"关闭功能时逐字节等价"也没有任何影响
 * （那两个 getter 只在 {@link ink.xiuming.xtweak.feature.ElytraWingPoints}
 * 真的去采样时才会被调用）。</p>
 *
 * <h2>目标类身份（javap 实测）</h2>
 *
 * <p>第一行是 {@code public class ...}，<b>不是 interface</b>，
 * 字段类型是 {@code net.minecraft.client.model.geom.ModelPart}（{@code public final class}）。
 * 本类写成 {@code public interface} —— 这是 {@code @Accessor} 的官方形态，
 * 与"目标是 class"不冲突（{@code DropLayerAccessor} 也是这么写的）。</p>
 *
 * <h2>为什么不用 {@code @Shadow} 把它放进采样器自己的 mixin 里</h2>
 *
 * <p>那样的话 {@link ink.xiuming.xtweak.mixin.ElytraWingTipRenderMixin} 与"读翅膀字段"
 * 就会是同一个 mixin 类，职责混在一起；而采样器（{@code feature/} 包）需要拿到
 * {@code ModelPart} 才能做 {@code translateAndRotate}。拆成独立的
 * {@code @Accessor} 接口之后，{@code feature/} 包直接调
 * {@code ((ElytraWingModels) elytraModel).xtweak$getLeftWing()} 即可，
 * 通过 {@link ink.xiuming.xtweak.feature.ElytraWingModels} 这个<b>接口</b>
 * 桥接（mixin 类实现它，采样器只用接口类型），
 * {@code feature/} 包因此<b>不需要 import 任何 mixin 类</b>。</p>
 */
@Mixin(ElytraModel.class)
public interface ElytraWingTipAccessor extends ElytraWingModels
{
    /**
     * 读 {@code ElytraModel.leftWing}（javap：{@code private final ModelPart leftWing}）。
     *
     * <p>模型局部坐标系：{@code left_wing} 部件原点在
     * {@code PartPose.offsetAndRotation(5, 0, 0, 0.2617994f, 0, -0.2617994f)}，
     * 翼尖局部点 {@code (-11/16, 21/16, 3/16)}（推导见
     * {@link ink.xiuming.xtweak.feature.ElytraWingPoints} 类注释第 3 节）。</p>
     */
    @Override
    @Accessor("leftWing")
    ModelPart xtweak$getLeftWing();

    /**
     * 读 {@code ElytraModel.rightWing}（javap：{@code private final ModelPart rightWing}）。
     *
     * <p>翼尖局部点 {@code (11/16, 21/16, 3/16)}，与左边关于 {@code x} 对称。</p>
     */
    @Override
    @Accessor("rightWing")
    ModelPart xtweak$getRightWing();
}
