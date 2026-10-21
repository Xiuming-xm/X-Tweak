package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.SleepMonsterHighlight;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;

/**
 * 「高亮影响你睡觉的怪物」<b>BOX（方框）样式</b>的注入点。
 *
 * <h2>为什么挂在 {@code LevelRenderer.submitEntities} 的 TAIL</h2>
 *
 * <p>1.21.9 起世界几何走「提交」制：抽帧阶段把 {@code EntityRenderState} 攒进
 * {@code LevelRenderState}，主渲染段再 {@code submitEntities(poseStack, levelRenderState, collector)}
 * 把每个状态交给 {@code EntityRenderDispatcher.submit(...)}，
 * 由 {@code SubmitNodeStorage} 收集、{@code FeatureRenderDispatcher} 在正确的渲染段里出图。
 * 想在实体附近自己画东西，唯一受支持的通道就是
 * {@code SubmitNodeCollector.submitCustomGeometry(poseStack, renderType, (pose, consumer) -&gt; ...)}
 * —— 大量原版渲染器（{@code LightningBoltRenderer} / {@code BeaconRenderer} / …）都这么用。</p>
 *
 * <p>所以这里在 {@code submitEntities} 出口处把线框盒子提交进同一个 collector：
 * pose 还是那个「世界原点」pose（相机的平移在 {@code CameraRenderState.pos} 里，
 * 与实体一样用相机相对坐标），渲染段由
 * {@code CustomFeatureRenderer.render} 统一
 * {@code bufferSource.getBuffer(rendertype)} 后回调我们。</p>
 *
 * <h2>靶子确认（javap -p -c，1.21.11 官方映射）</h2>
 *
 * <ul>
 *   <li>{@code net.minecraft.client.renderer.LevelRenderer} 类声明是
 *       {@code public class ... implements ResourceManagerReloadListener, AutoCloseable} —— <b>class</b>。</li>
 *   <li>{@code javap -p -c} 全文里 {@code submitEntities} 只出现 <b>1 次方法定义</b>：
 *       {@code private void submitEntities(PoseStack, LevelRenderState, SubmitNodeCollector)}
 *       （另一处出现是主渲染段里的字符串常量 {@code "submitEntities"} 与那次 {@code invokevirtual} 调用点，
 *       与 @Inject 的方法匹配无关）。因此 {@code defaultRequire: 1} 下唯一命中，<b>不需要 ordinal</b>。</li>
 *   <li>靶子方法是 {@code private} —— mixin 可以注入私有方法（本工程已有先例：
 *       {@code OutlineMergeMixin} 注入的是 {@code LevelRenderer.renderHitOutline}）。</li>
 *   <li>注入类型只写 {@code @At("TAIL")} —— <b>没有 {@code target = "Lnet/minecraft/..."}</b>。</li>
 * </ul>
 *
 * <p>线框顶点怎么写（{@code addVertex(pose, x, y, z) → setColor(int) → setNormal(pose, 法线) → setLineWidth(float)}）
 * 在 {@link SleepMonsterHighlight#submitBoxes} 里，沿用 {@code ShapeRenderer} 自己的私有边写入法。</p>
 */
@Mixin(LevelRenderer.class)
public abstract class SleepThreatBoxMixin
{
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$sleepMonsterBoxes(PoseStack poseStack, LevelRenderState levelRenderState,
                                          SubmitNodeCollector collector, CallbackInfo ci)
    {
        SleepMonsterHighlight.submitBoxes(poseStack, levelRenderState, collector);
    }
}
