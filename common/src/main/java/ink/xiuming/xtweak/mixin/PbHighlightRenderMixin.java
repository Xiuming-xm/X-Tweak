package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.areafill.AreaFillRenderer;
import ink.xiuming.xtweak.feature.containerfill.ContainerFillHighlight;
import ink.xiuming.xtweak.feature.debug.BlockHighlightTestRenderer;
import ink.xiuming.xtweak.feature.piston.PbHighlightRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;

/**
 * 世界内自定义几何的<b>统一注入点</b>。
 *
 * <p>1.21.9+ 的世界几何走「提交」制：在 {@code LevelRenderer.submitEntities} 的出口，
 * 用同一个 {@link SubmitNodeCollector} 提交自定义几何，渲染段会按原版管线统一出图。
 * 本类把四个数据源挂在这同一个 {@code @At("TAIL")} 上（活塞破坏 / 范围填充 /
 * 容器填充 / 高亮测试），它们的共同点是「每帧都先看开关，关着就第一行返回」，
 * 所以即使挂满也只是一串空判断。</p>
 *
 * <p>类名里的 {@code Pb} 是历史遗留（最早只服务活塞强制破坏）；
 * 后来范围填充、容器填充都并了进来，现在它是通用高亮入口。</p>
 */
@Mixin(LevelRenderer.class)
public abstract class PbHighlightRenderMixin
{
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$pbBreakHighlight(PoseStack poseStack, LevelRenderState levelRenderState,
                                         SubmitNodeCollector collector, CallbackInfo ci)
    {
        PbHighlightRenderer.submit(poseStack, levelRenderState, collector);
    }

    /** 「范围填充」的选区框 / 目标格高亮。 */
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$areaFillHighlight(PoseStack poseStack, LevelRenderState levelRenderState,
                                          SubmitNodeCollector collector, CallbackInfo ci)
    {
        AreaFillRenderer.submit(poseStack, levelRenderState, collector);
    }

    /** 「容器填充」的粘贴中 / 失败方块高亮。 */
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$containerFillHighlight(PoseStack poseStack, LevelRenderState levelRenderState,
                                               SubmitNodeCollector collector, CallbackInfo ci)
    {
        ContainerFillHighlight.submit(poseStack, levelRenderState, collector);
    }

    /** 「高亮测试」（调试）—— 右键点过的方块。 */
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$blockHighlightTest(PoseStack poseStack, LevelRenderState levelRenderState,
                                           SubmitNodeCollector collector, CallbackInfo ci)
    {
        BlockHighlightTestRenderer.submit(poseStack, levelRenderState, collector);
    }
}
