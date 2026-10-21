package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.Window;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * 准星像素偏移修复（<b>1.21.11 分支</b>）。
 *
 * <p><b>原版 bug</b>：{@code renderCrosshair} 里准星是 15×15 的贴图，用整数除法算左上角：</p>
 * <pre>
 * (scaledWidth - 15) / 2 , (scaledHeight - 15) / 2      // 15 是奇数 → 理想位置带 .5
 * </pre>
 * <p>而 {@code scaledWidth = ceil(framebufferWidth / guiScale)}，所以只要 scaledWidth 是偶数
 * （1920×1080@2 等最常见的情况），原版就固定偏离 0.5 像素。</p>
 *
 * <p><b>的做法</b>：{@code @Redirect} 掉准星那一次 {@code drawGuiTexture}，
 * 自建一个 float 坐标的渲染状态（还要 AccessWidener + 自定义 record + 注入接口）把位置吸到 1/4 像素网格。</p>
 *
 * <p><b>本实现的简化</b>：原版把 {@code new Matrix3x2f(pose)} 的快照存进渲染状态，顶点位置参与矩阵变换，
 * 所以不必绕过 int 坐标 —— 只要在调用前把矩阵 translate 半个像素，int 坐标同样能画到亚像素位置。
 * 于是只需要 <b>1 个 mixin、0 个 AW、0 个新类</b>，而且走的还是原版 {@code blitSprite} 路径
 * （动画贴图、NineSlice/Stretch 元数据处理都天然正确）。</p>
 *
 * <p><b>注意</b>：1.21.11 的 Mojang 映射名与用的 yarn 名不同 ——
 * {@code InGameHud→Gui}、{@code DrawContext→GuiGraphics}、{@code drawGuiTexture→blitSprite}、
 * {@code getMatrices()→pose()}、{@code Window.getScaleFactor()→getGuiScale()}、
 * {@code getFramebufferWidth()→getWidth()}。{@code ordinal = 0} 必须保留：
 * 该方法里同描述符共有 3 处调用（offset 103 准星、315/351 攻击指示器）。</p>
 */
@Mixin(Gui.class)
public abstract class CrosshairCenterMixin
{
    @Redirect(
            method = "renderCrosshair(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
                    ordinal = 0)
    )
    private void xtweak$centerCrosshair(GuiGraphics graphics, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height)
    {
        if (XTweakConfigs.Features.CENTERED_CROSSHAIR.getBooleanValue() == false)
        {
            graphics.blitSprite(pipeline, sprite, x, y, width, height);
            return;
        }

        Window window = Minecraft.getInstance().getWindow();
        int scale = Math.max(1, window.getGuiScale());

        // 用真实的帧缓冲中心，而不是 (int)(fbW/scale)/2 —— 后者在 fbW % scale != 0 时会差 0.5
        float centerX = window.getWidth() / (2.0F * scale);
        float centerY = window.getHeight() / (2.0F * scale);

        // 吸到 1/4 像素网格（472.5 这类值可以精确表达）
        float dx = Math.round((centerX - width / 2.0F) * 4.0F) / 4.0F - x;
        float dy = Math.round((centerY - height / 2.0F) * 4.0F) / 4.0F - y;

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(dx, dy);
        graphics.blitSprite(pipeline, sprite, x, y, width, height);
        pose.popMatrix();
    }
}
