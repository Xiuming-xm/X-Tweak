package ink.xiuming.xtweak.fabric.easter.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.fabric.easter.NoiseFieldOverlay;
import ink.xiuming.xtweak.feature.easter.GlitchState;

/**
 * 噪域叠加层：挂在 {@code GameRenderer.render} 的 RETURN。
 *
 * <p>这个方法内部最后一步会 flush 全部 GUI（guiRenderer.render），所以 RETURN 时主颜色缓冲里
 * 已经是"世界 + HUD + 任何打开的界面"的最终画面，噪域画上去必然盖住所有按钮。</p>
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererTailMixin
{
    @Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At("RETURN"))
    private void xtweak$noiseFieldOverlay(DeltaTracker deltaTracker, boolean renderLevelOnly, CallbackInfo ci)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null || minecraft.player == null)
        {
            GlitchState.reset();
            return;
        }

        // 每帧刷新强度/目标（原来在 HUD 回调里做；HUD 样式删掉后挪到这里）。
        GlitchState.tick(minecraft);
        NoiseFieldOverlay.renderIfActive(minecraft.getMainRenderTarget());
    }
}
