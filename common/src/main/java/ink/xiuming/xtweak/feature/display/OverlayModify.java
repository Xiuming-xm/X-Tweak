package ink.xiuming.xtweak.feature.display;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import org.joml.Matrix4f;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;

/** 覆盖层修改：火焰高度/透明度、南瓜遮罩透明度。 */
public final class OverlayModify
{
    private OverlayModify()
    {
    }

    public static boolean masterEnabled()
    {
        return XTweakConfigs.Features.OVERLAY_MODIFY.getBooleanValue();
    }

    public static boolean fireEnabled()
    {
        return masterEnabled() && XTweakConfigs.Features.FIRE_OVERLAY.getBooleanValue();
    }

    public static float fireHeight()
    {
        return (float) PersonalConfig.OverlayModify.FIRE_HEIGHT.getDoubleValue();
    }

    public static float fireOpacity()
    {
        return Mth.clamp((float) PersonalConfig.OverlayModify.FIRE_OPACITY.getDoubleValue(), 0.0F, 1.0F);
    }

    public static boolean pumpkinEnabled()
    {
        return masterEnabled() && XTweakConfigs.Features.PUMPKIN_OVERLAY.getBooleanValue();
    }

    public static boolean isPumpkinOverlay(net.minecraft.resources.Identifier texture)
    {
        return texture != null && texture.getPath().endsWith("textures/misc/pumpkinblur.png");
    }

    public static float pumpkinOpacity(float original)
    {
        if (pumpkinEnabled() == false)
        {
            return original;
        }

        return Mth.clamp((float) PersonalConfig.OverlayModify.PUMPKIN_OPACITY.getDoubleValue(), 0.0F, 1.0F);
    }

    /**
     * 原版 renderFire 的自定义版本：用同一个 fireScreenEffect 渲染类型，
     * 通过 PoseStack 的 Y 缩放调整高度，顶点颜色调整透明度。
     */
    public static void renderFire(PoseStack poseStack, MultiBufferSource bufferSource, TextureAtlasSprite sprite)
    {
        VertexConsumer buffer = bufferSource.getBuffer(RenderTypes.fireScreenEffect(sprite.atlasLocation()));
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        float alpha = fireOpacity();
        float height = fireHeight();

        for (int i = 0; i < 2; i++)
        {
            poseStack.pushPose();
            poseStack.translate((float) (-(i * 2 - 1)) * 0.24F, -0.3F, 0.0F);
            // “高度”做整体平移，不做 Y 轴压缩/拉伸，避免火焰被拉扁。
            poseStack.translate(0.0F, (height - 1.0F) * 0.5F, 0.0F);
            poseStack.mulPose(Axis.YP.rotationDegrees((float) (i * 2 - 1) * 10.0F));

            Matrix4f matrix = poseStack.last().pose();
            buffer.addVertex(matrix, -0.5F, -0.5F, -0.5F).setUv(u1, v1).setColor(1.0F, 1.0F, 1.0F, alpha);
            buffer.addVertex(matrix, 0.5F, -0.5F, -0.5F).setUv(u0, v1).setColor(1.0F, 1.0F, 1.0F, alpha);
            buffer.addVertex(matrix, 0.5F, 0.5F, -0.5F).setUv(u0, v0).setColor(1.0F, 1.0F, 1.0F, alpha);
            buffer.addVertex(matrix, -0.5F, 0.5F, -0.5F).setUv(u1, v0).setColor(1.0F, 1.0F, 1.0F, alpha);
            poseStack.popPose();
        }
    }
}
