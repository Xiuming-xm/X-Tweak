package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.display.DragonEggTeleportHighlight;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;

/**
 * <b>「龙蛋瞬移高亮」的渲染挂点</b>：{@code LevelRenderer#submitEntities} 的 TAIL。
 *
 * <p>与其它世界内高亮（活塞破坏 / 范围填充 / 容器填充 / 高亮测试）用同一个出口，
 * 但单独一个 mixin，避免动到那个共用入口。开关关着或没有落点时第一行就返回。</p>
 */
@Mixin(LevelRenderer.class)
public abstract class DragonEggHighlightRenderMixin
{
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$dragonEggHighlight(PoseStack poseStack, LevelRenderState levelRenderState,
                                           SubmitNodeCollector collector, CallbackInfo ci)
    {
        DragonEggTeleportHighlight.submit(poseStack, levelRenderState, collector);
    }
}
