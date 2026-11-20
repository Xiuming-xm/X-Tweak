package ink.xiuming.xtweak.feature.highlight;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import fi.dy.masa.malilib.render.MaLiLibPipelines;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.mixin.RenderTypeInvoker;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

public final class HighlightStyles
{
    private static final String LOG_TAG = "高亮方式";

    public static final int MASK_NORMAL = 0x1;

    public static final int MASK_LINE_WIDTH = 0x2;

    private static RenderType penetrateLines;

    private static RenderType penetrateFaces;

    private static boolean warned;

    private HighlightStyles()
    {
    }

    public enum Kind
    {
        SELECTION,
        WORKING,
        ERROR
    }


    public static boolean isUnified()
    {
        try
        {
            return XTweakConfigs.Features.HIGHLIGHT_STYLE.getBooleanValue();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return false;
        }
    }

    public static int color(Kind kind, int fallback)
    {
        if (isUnified() == false)
        {
            return fallback;
        }

        try
        {
            return switch (kind)
            {
                case SELECTION -> PersonalConfig.HighlightStyle.SELECTION_COLOR.getIntegerValue();
                case WORKING -> PersonalConfig.HighlightStyle.WORKING_COLOR.getIntegerValue();
                case ERROR -> PersonalConfig.HighlightStyle.ERROR_COLOR.getIntegerValue();
            };
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return fallback;
        }
    }

    public static float width(Kind kind, float fallback)
    {
        if (isUnified() == false)
        {
            return fallback;
        }

        try
        {
            double value = switch (kind)
            {
                case SELECTION -> PersonalConfig.HighlightStyle.SELECTION_WIDTH.getDoubleValue();
                case WORKING -> PersonalConfig.HighlightStyle.WORKING_WIDTH.getDoubleValue();
                case ERROR -> PersonalConfig.HighlightStyle.ERROR_WIDTH.getDoubleValue();
            };

            return (float) Math.max(0.1D, Math.min(20.0D, value));
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return fallback;
        }
    }

    public static boolean penetrate(Kind kind)
    {
        if (isUnified() == false)
        {
            return false;
        }

        try
        {
            return switch (kind)
            {
                case SELECTION -> PersonalConfig.HighlightStyle.SELECTION_PENETRATE.getBooleanValue();
                case WORKING -> PersonalConfig.HighlightStyle.WORKING_PENETRATE.getBooleanValue();
                case ERROR -> PersonalConfig.HighlightStyle.ERROR_PENETRATE.getBooleanValue();
            };
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return false;
        }
    }

    public static boolean face(Kind kind, boolean fallback)
    {
        if (isUnified() == false)
        {
            return fallback;
        }

        try
        {
            return switch (kind)
            {
                case SELECTION -> PersonalConfig.HighlightStyle.SELECTION_FACE.getBooleanValue();
                case WORKING -> PersonalConfig.HighlightStyle.WORKING_FACE.getBooleanValue();
                case ERROR -> PersonalConfig.HighlightStyle.ERROR_FACE.getBooleanValue();
            };
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return fallback;
        }
    }


    public static RenderType linesType(boolean penetrate)
    {
        if (penetrate == false)
        {
            return RenderTypes.lines();
        }

        if (penetrateLines == null)
        {
            penetrateLines = createRenderType("xtweak_highlight_lines_no_depth",
                    createPenetrateLinePipeline());
        }

        return penetrateLines == null ? RenderTypes.lines() : penetrateLines;
    }

    private static RenderPipeline createPenetrateLinePipeline()
    {
        try
        {
            RenderPipeline base = RenderPipelines.LINES;
            RenderPipeline.Builder builder = RenderPipeline.builder()
                    .withLocation("xtweak:pipeline/highlight_lines_no_depth")
                    .withVertexShader(base.getVertexShader())
                    .withFragmentShader(base.getFragmentShader())
                    .withVertexFormat(base.getVertexFormat(), base.getVertexFormatMode())
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withCull(false)
                    .withDepthWrite(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST);

            for (String sampler : base.getSamplers())
            {
                builder.withSampler(sampler);
            }

            for (RenderPipeline.UniformDescription uniform : base.getUniforms())
            {
                if (uniform.textureFormat() == null)
                {
                    builder.withUniform(uniform.name(), uniform.type());
                }
                else
                {
                    builder.withUniform(uniform.name(), uniform.type(), uniform.textureFormat());
                }
            }

            return builder.build();
        }
        catch (Throwable throwable)
        {
            if (warned == false)
            {
                warned = true;
                XtweakLog.warn(LOG_TAG, "创建线框管线",
                        "无法创建无深度的线框管线，「穿透渲染」本次退回原版 lines()（粗细仍生效、但不穿墙）：{}",
                        throwable.toString());
            }

            return null;
        }
    }

    public static RenderType filledBoxType(boolean penetrate)
    {
        if (penetrate == false)
        {
            return RenderTypes.debugFilledBox();
        }

        if (penetrateFaces == null)
        {
            penetrateFaces = createRenderType("xtweak_highlight_faces_no_depth",
                    MaLiLibPipelines.POSITION_COLOR_TRANSLUCENT_NO_DEPTH_NO_CULL);
        }

        return penetrateFaces == null ? RenderTypes.debugFilledBox() : penetrateFaces;
    }

    private static RenderType createRenderType(String name, RenderPipeline pipeline)
    {
        if (pipeline == null)
        {
            return null;
        }

        try
        {
            return RenderTypeInvoker.xtweak$create(name,
                    RenderSetup.builder(pipeline).createRenderSetup());
        }
        catch (Throwable throwable)
        {
            if (warned == false)
            {
                warned = true;
                XtweakLog.warn(LOG_TAG, "创建渲染类型",
                        "无法创建无深度的 RenderType，「穿透渲染」本次不生效（不影响游戏）：{}",
                        throwable.toString());
            }

            return null;
        }
    }


    public static int maskOf(RenderType type)
    {
        if (type == null)
        {
            return 0;
        }

        VertexFormat format;

        try
        {
            format = type.format();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return 0;
        }

        if (format == null)
        {
            return 0;
        }

        int mask = 0;

        if (format.contains(VertexFormatElement.NORMAL))
        {
            mask |= MASK_NORMAL;
        }

        if (format.contains(VertexFormatElement.LINE_WIDTH))
        {
            mask |= MASK_LINE_WIDTH;
        }

        return mask;
    }

    public static void vertex(VertexConsumer consumer, PoseStack.Pose pose, int color, int mask,
            float lineWidth, float nx, float ny, float nz, float x, float y, float z)
    {
        VertexConsumer vertex = consumer.addVertex(pose, x, y, z).setColor(color);

        if ((mask & MASK_NORMAL) != 0)
        {
            vertex = vertex.setNormal(pose, nx, ny, nz);
        }

        if ((mask & MASK_LINE_WIDTH) != 0)
        {
            vertex = vertex.setLineWidth(lineWidth);
        }
    }

    public static void writeBoxEdges(VertexConsumer consumer, PoseStack.Pose pose, int color,
            float lineWidth, int mask, double x0, double y0, double z0, double x1, double y1, double z1)
    {
        float ax0 = (float) x0, ay0 = (float) y0, az0 = (float) z0;
        float ax1 = (float) x1, ay1 = (float) y1, az1 = (float) z1;

        edge(consumer, pose, color, lineWidth, mask, ax0, ay0, az0, ax1, ay0, az0);
        edge(consumer, pose, color, lineWidth, mask, ax1, ay0, az0, ax1, ay0, az1);
        edge(consumer, pose, color, lineWidth, mask, ax1, ay0, az1, ax0, ay0, az1);
        edge(consumer, pose, color, lineWidth, mask, ax0, ay0, az1, ax0, ay0, az0);

        edge(consumer, pose, color, lineWidth, mask, ax0, ay1, az0, ax1, ay1, az0);
        edge(consumer, pose, color, lineWidth, mask, ax1, ay1, az0, ax1, ay1, az1);
        edge(consumer, pose, color, lineWidth, mask, ax1, ay1, az1, ax0, ay1, az1);
        edge(consumer, pose, color, lineWidth, mask, ax0, ay1, az1, ax0, ay1, az0);

        edge(consumer, pose, color, lineWidth, mask, ax0, ay0, az0, ax0, ay1, az0);
        edge(consumer, pose, color, lineWidth, mask, ax1, ay0, az0, ax1, ay1, az0);
        edge(consumer, pose, color, lineWidth, mask, ax1, ay0, az1, ax1, ay1, az1);
        edge(consumer, pose, color, lineWidth, mask, ax0, ay0, az1, ax0, ay1, az1);
    }

    private static void edge(VertexConsumer consumer, PoseStack.Pose pose, int color, float lineWidth,
            int mask, float ax, float ay, float az, float bx, float by, float bz)
    {
        float nx = bx - ax;
        float ny = by - ay;
        float nz = bz - az;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

        if (length > 1.0E-5F)
        {
            nx /= length;
            ny /= length;
            nz /= length;
        }

        vertex(consumer, pose, color, mask, lineWidth, nx, ny, nz, ax, ay, az);
        vertex(consumer, pose, color, mask, lineWidth, nx, ny, nz, bx, by, bz);
    }

    public static void writeUnitCubeEdges(VertexConsumer consumer, PoseStack.Pose pose, int color,
            float lineWidth, int mask, double ox, double oy, double oz)
    {
        writeBoxEdges(consumer, pose, color, lineWidth, mask,
                ox, oy, oz, ox + 1.0D, oy + 1.0D, oz + 1.0D);
    }

    public static void writeUnitCubeFaces(VertexConsumer consumer, PoseStack.Pose pose, int color,
            int mask, double ox, double oy, double oz)
    {
        writeBoxFaces(consumer, pose, color, mask, ox, oy, oz, ox + 1.0D, oy + 1.0D, oz + 1.0D);
    }

    public static void writeBoxFaces(VertexConsumer consumer, PoseStack.Pose pose, int color,
            int mask, double x0, double y0, double z0, double x1, double y1, double z1)
    {
        float ax0 = (float) x0, ay0 = (float) y0, az0 = (float) z0;
        float ax1 = (float) x1, ay1 = (float) y1, az1 = (float) z1;

        quad(consumer, pose, color, mask, 0.0F, -1.0F, 0.0F,
                ax0, ay0, az0, ax1, ay0, az0, ax1, ay0, az1, ax0, ay0, az1);
        quad(consumer, pose, color, mask, 0.0F, 1.0F, 0.0F,
                ax0, ay1, az0, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0);
        quad(consumer, pose, color, mask, 0.0F, 0.0F, -1.0F,
                ax0, ay0, az0, ax0, ay1, az0, ax1, ay1, az0, ax1, ay0, az0);
        quad(consumer, pose, color, mask, 0.0F, 0.0F, 1.0F,
                ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, ax0, ay1, az1);
        quad(consumer, pose, color, mask, -1.0F, 0.0F, 0.0F,
                ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, ax0, ay1, az0);
        quad(consumer, pose, color, mask, 1.0F, 0.0F, 0.0F,
                ax1, ay0, az0, ax1, ay1, az0, ax1, ay1, az1, ax1, ay0, az1);
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, int color, int mask,
            float nx, float ny, float nz,
            float ax, float ay, float az, float bx, float by, float bz,
            float cx, float cy, float cz, float dx, float dy, float dz)
    {
        vertex(consumer, pose, color, mask, 1.0F, nx, ny, nz, ax, ay, az);
        vertex(consumer, pose, color, mask, 1.0F, nx, ny, nz, bx, by, bz);
        vertex(consumer, pose, color, mask, 1.0F, nx, ny, nz, cx, cy, cz);
        vertex(consumer, pose, color, mask, 1.0F, nx, ny, nz, dx, dy, dz);
    }
}
