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

/**
 * <b>高亮框的共用底座</b> —— 颜色 / 粗细 / 穿透 / 渲染面的统一入口。
 *
 * <h2>为什么要有这一层</h2>
 *
 * <p>本模组有四类世界内高亮（范围填充、容器填充、活塞破坏、睡眠怪物），
 * 外加一个调试用的「高亮测试」。它们原本各自写死了颜色常量：</p>
 *
 * <pre>
 * 范围填充   SELECTION_COLOR=0xFFFFFFFF(白)  NEAR=0xFF00E5FF(青)  FAR=0xFFFF8C00(橙)
 * 活塞破坏   选区=0xFFFFFFFF(白)            目标=0xFF00E5FF / 0xFFFF8C00
 * 容器填充   ACTIVE=0xFF00E5FF(青)          FAILED=0xFFFF8C00(橙)
 * 睡眠怪物   BOX=0xFFFF5555(红)
 * </pre>
 *
 * <p>玩家想「把框选框改成黄色、想穿透渲染看穿墙、想要不要画面」，
 * 原本得逐个功能改代码。现在统一收进配置里的「高亮方式」，
 * 三种语义（框选范围 / 正在工作 / 错误）各一组设置。</p>
 *
 * <h2>「统一开关」关闭时 = 完全保持原样</h2>
 *
 * <p>{@code XTweakConfigs.Features.HIGHLIGHT_STYLE} 关闭时，本类所有方法
 * 一律返回<b>调用方传进来的兜底值</b>（也就是各渲染器原本写死的常量），
 * 渲染路径也仍然是原版的 {@code RenderTypes.lines()}。
 * 所以这个开关是「关掉即原版」，不会因为它把任何高亮弄坏。</p>
 *
 * <h2>顶点元素由管线格式决定</h2>
 *
 * <p>写入的顶点元素（法线 / 线宽）必须与所用管线的顶点格式匹配，
 * 少一个就会在缓冲刷新时抛
 * {@code IllegalStateException: Missing elements in vertex: ...}。
 * 这里统一用 {@link #maskOf(RenderType)} 从管线问出来，要什么写什么 ——
 * 换管线、换 MaLiLib 版本都不用改这里。</p>
 */
public final class HighlightStyles
{
    private static final String LOG_TAG = "高亮方式";

    /** 掩码第 0 位：这条管线要 {@code Normal}（法线）。 */
    public static final int MASK_NORMAL = 0x1;

    /** 掩码第 1 位：这条管线要 {@code LineWidth}（线宽）。 */
    public static final int MASK_LINE_WIDTH = 0x2;

    /** 自建的「无深度」线框 RenderType（懒建）。 */
    private static RenderType penetrateLines;

    /** 自建的「无深度」填充 RenderType（懒建）。 */
    private static RenderType penetrateFaces;

    /** 自建失败只提示一次。 */
    private static boolean warned;

    private HighlightStyles()
    {
    }

    /**
     * 高亮框的三种语义。
     *
     * <p>对应关系（见 {@code PersonalConfig.HighlightStyle}）：</p>
     * <ul>
     *   <li>{@link #SELECTION} —— <b>框选范围</b>：玩家框出来的那一大块区域（白框）；</li>
     *   <li>{@link #WORKING} —— <b>正在工作</b>：当前正在处理/够得着的目标（蓝框）；</li>
     *   <li>{@link #ERROR} —— <b>错误</b>：失败 / 够不着的目标（橙框）。</li>
     * </ul>
     */
    public enum Kind
    {
        /** 框选范围（白框）。 */
        SELECTION,
        /** 正在工作（蓝框）。 */
        WORKING,
        /** 错误（橙框）。 */
        ERROR
    }

    // ------------------------------------------------------------------
    // 配置读取
    // ------------------------------------------------------------------

    /** 「统一高亮外观」总开关是否打开。 */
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

    /**
     * 取颜色：统一开关打开时用配置值，否则用调用方给的兜底值。
     *
     * @param kind     高亮语义
     * @param fallback 兜底颜色（各渲染器原本写死的常量）
     */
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

    /**
     * 取边框粗细：统一开关打开时用配置值，否则用兜底值。
     *
     * @param fallback 兜底粗细（像素）
     */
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

    /** 是否穿透渲染（忽略深度测试）。统一开关关闭时一律 false（保持原版行为）。 */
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

    /**
     * 是否渲染面（半透明填充）。
     *
     * @param fallback 兜底值（统一开关关闭时，各渲染器原本的行为）
     */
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

    // ------------------------------------------------------------------
    // 渲染管线
    // ------------------------------------------------------------------

    /**
     * 线框管线：{@code penetrate} 为真时用<b>自建的无深度管线</b>，否则用原版。
     *
     * <p><b>穿透分支也必须用原版的线着色器，否则线宽不生效</b>：原版
     * {@code RenderTypes.lines()} 的 {@code core/rendertype_lines} 着色器会按顶点里的
     * {@code LineWidth} 把线段在屏幕空间扩成四边形，所以「粗细」画得出来；
     * MaLiLib 的无深度线框管线走的是 {@code position_color_lines} 着色器，它只把
     * {@code LineWidth} 写进 {@code gl_PointSize}（对线段无效），而 GL 核心模式的
     * 线宽又恒为 1 —— 于是「一开穿透，粗细就退回 1px」。见
     * {@link #createPenetrateLinePipeline()}。</p>
     *
     * @return 永远非 null（自建失败时退回原版管线，只是没有穿透效果，粗细仍然正确）
     */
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

    /**
     * 造一条「原版 {@link RenderPipelines#LINES} 的着色器 / 顶点格式 + 不测深度」的线框管线。
     *
     * <p><b>为什么必须重建、不能沿用现成管线</b>：{@link RenderPipeline} 和
     * {@link RenderType} 都是不可变的，深度测试写在管线里，没法给一条管线打补丁。
     * 所以照着原版 LINES 管线把着色器、顶点格式、uniform 描述抄一份，只把
     * {@code DepthTestFunction} 换成 {@link DepthTestFunction#NO_DEPTH_TEST}。</p>
     *
     * <p>顶点格式仍是 {@code POSITION_COLOR_NORMAL_LINE_WIDTH}，因此
     * {@link #maskOf(RenderType)} 会照旧要求写 Normal 与 LineWidth ——
     * 穿透分支的「粗细」就是靠这个和原版着色器一起生效的。</p>
     *
     * @return 失败时返回 {@code null}（调用方退回原版 {@code lines()}）
     */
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

    /**
     * 填充管线（半透明面）：{@code penetrate} 为真时用 MaLiLib 的无深度管线，否则用原版。
     */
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

    /**
     * 把一条现成的 {@link RenderPipeline} 包成 {@link RenderType}。
     *
     * <p>失败时返回 {@code null}，调用方退回原版管线（只是没有穿透效果），不影响游戏。</p>
     */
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

    // ------------------------------------------------------------------
    // 顶点元素
    // ------------------------------------------------------------------

    /**
     * 问出这条管线要哪些顶点元素（法线 / 线宽）。
     *
     * <p>必须按管线问，不能按「是否穿透」推 —— 那正是 2026-10-21 高亮测试崩溃的根因：
     * 手写布尔量与 {@code withNormals} 形参语义相反，导致关闭穿透时只写了颜色，
     * 却塞进 {@code POSITION_COLOR_NORMAL_LINE_WIDTH} 的管线里，缺 Normal 与 LineWidth。</p>
     */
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

    /**
     * 写一个顶点：颜色必写；法线与线宽按管线要求写。
     *
     * <p>少了任何一个「管线要求但没写」的元素，缓冲刷新时就会抛
     * {@code IllegalStateException: Missing elements in vertex: ...}。</p>
     */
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

    /**
     * 写一个长方体的 12 条棱。
     *
     * <p>法线 = 边方向（与原版 {@code ShapeRenderer} 的写法一致：着色器用它把线段扩成四边形）。</p>
     */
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

    /**
     * 写单位立方体的 12 条棱（相机相对坐标；偏移量单独传）。
     */
    public static void writeUnitCubeEdges(VertexConsumer consumer, PoseStack.Pose pose, int color,
            float lineWidth, int mask, double ox, double oy, double oz)
    {
        writeBoxEdges(consumer, pose, color, lineWidth, mask,
                ox, oy, oz, ox + 1.0D, oy + 1.0D, oz + 1.0D);
    }

    /**
     * 写单位立方体的 6 个面（相机相对坐标；偏移量单独传）。
     *
     * <p>面的法线按朝向给出（管线要求法线时才会写）。</p>
     */
    public static void writeUnitCubeFaces(VertexConsumer consumer, PoseStack.Pose pose, int color,
            int mask, double ox, double oy, double oz)
    {
        writeBoxFaces(consumer, pose, color, mask, ox, oy, oz, ox + 1.0D, oy + 1.0D, oz + 1.0D);
    }

    /**
     * 写长方体的 6 个面（相机相对坐标）。
     *
     * <p>面的法线按朝向给出（管线要求法线时才会写）。</p>
     */
    public static void writeBoxFaces(VertexConsumer consumer, PoseStack.Pose pose, int color,
            int mask, double x0, double y0, double z0, double x1, double y1, double z1)
    {
        float ax0 = (float) x0, ay0 = (float) y0, az0 = (float) z0;
        float ax1 = (float) x1, ay1 = (float) y1, az1 = (float) z1;

        // 下 / 上
        quad(consumer, pose, color, mask, 0.0F, -1.0F, 0.0F,
                ax0, ay0, az0, ax1, ay0, az0, ax1, ay0, az1, ax0, ay0, az1);
        quad(consumer, pose, color, mask, 0.0F, 1.0F, 0.0F,
                ax0, ay1, az0, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0);
        // 北 / 南
        quad(consumer, pose, color, mask, 0.0F, 0.0F, -1.0F,
                ax0, ay0, az0, ax0, ay1, az0, ax1, ay1, az0, ax1, ay0, az0);
        quad(consumer, pose, color, mask, 0.0F, 0.0F, 1.0F,
                ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, ax0, ay1, az1);
        // 西 / 东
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
