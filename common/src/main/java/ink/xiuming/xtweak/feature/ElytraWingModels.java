package ink.xiuming.xtweak.feature;

import net.minecraft.client.model.geom.ModelPart;

/**
 * <b>桥接接口</b>：把 {@code ElytraModel} 的两个 <b>private</b> 翅膀部件暴露给
 * {@code feature/} 包的采样器（C-1）。
 *
 * <h2>为什么需要这一层</h2>
 *
 * <p>{@code javap -p net.minecraft.client.model.object.equipment.ElytraModel} 显示
 * {@code leftWing} / {@code rightWing} 都是 {@code private final ModelPart}，
 * <b>没有 public getter</b>；而本工程 common 子模块没有 AccessWidener，
 * 所以外面的类读不到它们（编译期实测报"private 访问控制"）。
 * 唯一可行的手段是 Mixin 的 {@code @Accessor}，而 {@code @Accessor} 必须写在
 * {@code mixin} 包下的 mixin 接口里 —— 见
 * {@link ink.xiuming.xtweak.mixin.ElytraWingTipAccessor}。</p>
 *
 * <p>那个 mixin 接口 {@code implements} 本接口，于是：
 * <b>{@code feature/} 包只依赖本接口（一个 {@code feature/} 里的普通接口），
 * 不需要 import 任何 {@code mixin} 包里的类</b>；而 {@code mixin/} 包也只多一个
 * 带 {@code @Mixin} 的接口。两边的依赖方向是
 * {@code mixin → feature}（本工程一贯的方向，其它 mixin 也是这么依赖 feature 的）。</p>
 *
 * <h2>它不产生任何注入点</h2>
 *
 * <p>本接口只是类型；真正的实现由 Mixin 在启动期织入 {@code ElytraModel} 并生成
 * {@code getLeftWing()} / {@code getRightWing()} 两个 {@code public} getter。
 * 不改目标方法体、不改目标字段，所以对原版行为零影响。</p>
 */
public interface ElytraWingModels
{
    /** 读 {@code ElytraModel.leftWing}（由 mixin 生成的 getter）。 */
    ModelPart xtweak$getLeftWing();

    /** 读 {@code ElytraModel.rightWing}（由 mixin 生成的 getter）。 */
    ModelPart xtweak$getRightWing();
}
