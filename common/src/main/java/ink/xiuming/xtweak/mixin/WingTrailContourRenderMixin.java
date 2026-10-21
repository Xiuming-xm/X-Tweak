package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.WingTrailContour;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;

/**
 * CONTOUR（三角带网格）风格的<b>渲染提交注入点</b>。
 *
 * <h2>为什么挂在 {@code LevelRenderer.submitEntities} 的 TAIL</h2>
 *
 * <p>与 {@link SleepThreatBoxMixin} 完全同款：1.21.9 起世界几何走「提交」制，
 * 想在实体附近自绘的唯一受支持通道是
 * {@code SubmitNodeCollector.submitCustomGeometry(poseStack, renderType, (pose, consumer) -> ...)}。
 * 所以在 {@code submitEntities} 出口把 {@link WingTrailContour#render} 提交进
 * 同一个 collector，渲染段由原版 {@code CustomFeatureRenderer} 统一出图。</p>
 *
 * <p><b>靶子确认（javap -p -c，1.21.11 官方映射）</b>：
 * {@code LevelRenderer.submitEntities(PoseStack, LevelRenderState, SubmitNodeCollector)}
 * 是私有方法、全类只出现 1 次定义，{@code defaultRequire: 1} 下唯一命中，
 * 不需要 {@code ordinal} / {@code target} —— 与 SleepMonster 那条注入相同。</p>
 *
 * <p><b>与粒子逻辑侧的关系</b>：本注入只负责「渲染时把快照画出来」；
 * 快照的写入在 {@code WingTrail.spawnSegment}（{@code Player#tick()} TAIL 那条
 * 既有注入点里），两个注入点职责互不重叠。CONTOUR 风格关闭时
 * {@link WingTrailContour#render} 内部第一行（快照表为空）直接返回，
 * 本注入零开销。</p>
 */
@Mixin(LevelRenderer.class)
public abstract class WingTrailContourRenderMixin
{
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$wingTrailContour(PoseStack poseStack, LevelRenderState levelRenderState,
                                           SubmitNodeCollector collector, CallbackInfo ci)
    {
        WingTrailContour.render(poseStack, levelRenderState, collector);
    }
}
