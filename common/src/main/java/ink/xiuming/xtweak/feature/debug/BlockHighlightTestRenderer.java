package ink.xiuming.xtweak.feature.debug;

import java.util.Set;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import fi.dy.masa.malilib.render.MaLiLibPipelines;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.mixin.RenderTypeInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * <b>「高亮测试」的渲染端</b> —— 把 {@link BlockHighlightTest} 记下来的方块画成框。
 *
 * <h2>两种模式，两条管线（这是本功能的重点）</h2>
 *
 * <p>「穿透渲染」不是一个画法上的小开关，而是<b>换一条 {@code RenderPipeline}</b>：
 * 深度测试写在管线里（{@code DepthTestFunction}），{@code RenderType} 是 {@code final}
 * 且常量不可改，所以「忽略深度」必须自建一个 {@code RenderType}。</p>
 *
 * <table border="1">
 *   <caption>四种组合</caption>
 *   <tr><th>开关</th><th>几何</th><th>RenderType</th><th>顶点</th></tr>
 *   <tr><td>穿透 = 关</td><td>边框</td><td>{@link RenderTypes#lines()}（原版，参与深度）</td>
 *       <td>POSITION_COLOR_NORMAL + 线宽</td></tr>
 *   <tr><td>穿透 = 关</td><td>面</td><td>{@link RenderTypes#debugFilledBox()}（原版，参与深度）</td>
 *       <td>POSITION_COLOR</td></tr>
 *   <tr><td>穿透 = 开</td><td>边框</td><td>自建：MaLiLib {@code DEBUG_LINES_TRANSLUCENT_NO_DEPTH_NO_CULL}</td>
 *       <td>POSITION_COLOR</td></tr>
 *   <tr><td>穿透 = 开</td><td>面</td><td>自建：MaLiLib {@code POSITION_COLOR_TRANSLUCENT_NO_DEPTH_NO_CULL}</td>
 *       <td>POSITION_COLOR</td></tr>
 * </table>
 *
 * <p><b>为什么「穿透 = 关」一定要走原版那两个常量</b>：本模组另外四类高亮
 * （范围填充、容器填充、活塞破坏、睡眠怪物）走的就是 {@code RenderTypes.lines()} /
 * {@code debugFilledBox()}。高亮测试的意义就是「把那条路摆到画面上」——
 * 如果它自己也换一条管线，就测不出「开光影后高亮不见了」这类问题了。</p>
 *
 * <p><b>为什么「穿透 = 开」借 MaLiLib 的管线</b>：原版没有「无深度的线框/方框」管线
 * （只有文字有 {@code TEXT_SEE_THROUGH}），而自建管线要手写 snippet（着色器路径、
 * 顶点格式、雾/矩阵 uniform），一旦漏掉 {@code Fog} 这类 uniform，线会变成全黑。
 * MaLiLib 已经把这套东西做好并<b>公开</b>成常量（{@code MaLiLibPipelines} 是 public 类），
 * 本模组本来就依赖 MaLiLib，直接复用是零风险的选择。</p>
 *
 * <p>代价：MaLiLib 的线框管线顶点格式是 {@code POSITION_COLOR}（没有法线与线宽），
 * 所以穿透模式下线是 1px 的细线，比原版 {@code lines()} 的 2px 略细 ——
 * 这也是上表「顶点」一列分成两种写法的原因（{@link #writeEdges} 的 {@code withNormals} 参数）。</p>
 *
 * <h2>性能</h2>
 *
 * <p>开关关着 / 当前维度没有记录 / 边框与面都关掉时，第一行就返回，不分配对象、不遍历集合。
 * 真有记录时每格两次提交，并且超过 {@value #MAX_RENDER_DISTANCE} 格直接剔除。</p>
 */
public final class BlockHighlightTestRenderer
{
    private static final String LOG_TAG = "高亮测试";

    /** 超过这个距离不画：手工点的格子通常就在身边，远处的没必要提交进渲染队列。 */
    private static final double MAX_RENDER_DISTANCE = 128.0D;

    /** 原版 {@code lines()} 的线宽（与活塞高亮、范围填充保持一致）。 */
    private static final float LINE_WIDTH = 2.0F;

    /**
     * 填充色的 alpha 系数（百分比）。
     *
     * <p>配置里的颜色是给边框用的（默认不透明）。「渲染面」如果照抄这个 alpha，
     * 一开就把方块整个糊住、看不见里面是什么方块了。压到 35% 之后既看得出体积、
     * 又透得出方块本身；想要更浓就把颜色的 alpha 调高（最终仍是乘 35%）。</p>
     */
    private static final int FILL_ALPHA_PERCENT = 35;

    /** 填充色 alpha 的下限，避免玩家把 alpha 调到 0 之后「渲染面」看起来完全没反应。 */
    private static final int FILL_ALPHA_MIN = 0x10;

    /** 自建的「无深度」RenderType（懒建，见 {@link #createRenderType}）。 */
    private static RenderType penetrateLines;
    private static RenderType penetrateFaces;

    /** 自建失败只提示一次（每帧刷日志比不画更烦人）。 */
    private static boolean warned;

    private BlockHighlightTestRenderer()
    {
    }

    /** 由 {@code LevelRenderer.submitEntities} 的 TAIL 调用（每次世界渲染一次）。 */
    public static void submit(PoseStack poseStack, LevelRenderState levelRenderState,
            SubmitNodeCollector collector)
    {
        if (poseStack == null || levelRenderState == null || collector == null
                || BlockHighlightTest.isEnabled() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.level == null)
        {
            return;
        }

        Vec3 cameraPos = levelRenderState.cameraRenderState == null
                ? null : levelRenderState.cameraRenderState.pos;

        if (cameraPos == null)
        {
            return;
        }

        Set<BlockPos> targets = BlockHighlightTest.targetsOf(minecraft.level.dimension());

        if (targets.isEmpty())
        {
            return;
        }

        boolean outline = PersonalConfig.BlockHighlightTest.OUTLINE.getBooleanValue();
        boolean face = PersonalConfig.BlockHighlightTest.FACE.getBooleanValue();

        if (outline == false && face == false)
        {
            return;
        }

        boolean penetrate = PersonalConfig.BlockHighlightTest.PENETRATE.getBooleanValue();
        int color = PersonalConfig.BlockHighlightTest.COLOR.getIntegerValue();

        // 穿透模式下走 MaLiLib 的无深度管线（自建 RenderType，建不出来就不画边框/面）
        RenderType lineType = penetrate ? penetrateLines() : RenderTypes.lines();
        RenderType fillType = penetrate ? penetrateFaces() : RenderTypes.debugFilledBox();

        if (penetrate && lineType == null && fillType == null)
        {
            return;
        }

        int fillColor = withFillAlpha(color);
        // 穿透模式的管线是 POSITION_COLOR：没有法线、没有线宽，顶点写法要退化
        boolean flatVertices = penetrate;

        for (BlockPos pos : targets)
        {
            if (cameraPos.distanceToSqr(Vec3.atCenterOf(pos)) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE)
            {
                continue;
            }

            // 稍微外扩一点：正好贴面时线框会和方块表面打架（z-fighting）
            AABB box = new AABB(pos).inflate(0.002D);
            double ox = box.minX - cameraPos.x;
            double oy = box.minY - cameraPos.y;
            double oz = box.minZ - cameraPos.z;

            if (face && fillType != null)
            {
                collector.submitCustomGeometry(poseStack, fillType,
                        (pose, consumer) -> writeFaces(consumer, pose, fillColor, ox, oy, oz));
            }

            if (outline && lineType != null)
            {
                collector.submitCustomGeometry(poseStack, lineType,
                        (pose, consumer) -> writeEdges(consumer, pose, color, LINE_WIDTH, flatVertices,
                                ox, oy, oz));
            }
        }
    }

    // ==================================================================
    // 自建的「无深度」RenderType
    // ==================================================================

    private static RenderType penetrateLines()
    {
        if (penetrateLines == null)
        {
            penetrateLines = createRenderType("xtweak_block_highlight_lines_no_depth",
                    MaLiLibPipelines.DEBUG_LINES_TRANSLUCENT_NO_DEPTH_NO_CULL);
        }

        return penetrateLines;
    }

    private static RenderType penetrateFaces()
    {
        if (penetrateFaces == null)
        {
            penetrateFaces = createRenderType("xtweak_block_highlight_faces_no_depth",
                    MaLiLibPipelines.POSITION_COLOR_TRANSLUCENT_NO_DEPTH_NO_CULL);
        }

        return penetrateFaces;
    }

    /**
     * 把一条现成的 {@link RenderPipeline} 包成 {@link RenderType}。
     *
     * <p>{@code RenderSetup} 的默认值就是我们要的：不采样贴图、不读光照贴图、
     * 不叠 overlay、输出到主目标（{@code MAIN_TARGET}）、不做 layering 偏移 ——
     * 一个「纯几何、纯颜色」的框不需要那些东西。</p>
     *
     * <p>失败（管线还没被 MaLiLib 的 mixin 赋值 / 未来版本改名）时返回 {@code null}，
     * 调用方跳过绘制并只提示一次，不影响游戏。</p>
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
                        "无法创建无深度的 RenderType，本次「穿透渲染」不生效（不影响游戏）：{}",
                        throwable.toString());
            }

            return null;
        }
    }

    // ==================================================================
    // 几何
    // ==================================================================

    /** 填充色：保留配置里的 RGB，alpha 压到 {@value #FILL_ALPHA_PERCENT}%。 */
    private static int withFillAlpha(int color)
    {
        int alpha = ((color >>> 24) & 0xFF) * FILL_ALPHA_PERCENT / 100;
        alpha = Math.max(FILL_ALPHA_MIN, Math.min(0xFF, alpha));

        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    /** 半透明填充：单位立方体的 6 个面（相机相对坐标）。 */
    private static void writeFaces(VertexConsumer consumer, PoseStack.Pose pose, int color,
            double ox, double oy, double oz)
    {
        float x0 = (float) ox;
        float y0 = (float) oy;
        float z0 = (float) oz;
        float x1 = x0 + 1.0F;
        float y1 = y0 + 1.0F;
        float z1 = z0 + 1.0F;

        // 下 / 上
        quad(consumer, pose, color, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quad(consumer, pose, color, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        // 北 / 南
        quad(consumer, pose, color, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(consumer, pose, color, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        // 西 / 东
        quad(consumer, pose, color, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(consumer, pose, color, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, int color,
            float ax, float ay, float az, float bx, float by, float bz,
            float cx, float cy, float cz, float dx, float dy, float dz)
    {
        consumer.addVertex(pose, ax, ay, az).setColor(color);
        consumer.addVertex(pose, bx, by, bz).setColor(color);
        consumer.addVertex(pose, cx, cy, cz).setColor(color);
        consumer.addVertex(pose, dx, dy, dz).setColor(color);
    }

    /**
     * 描边：单位立方体的 12 条边。
     *
     * @param withNormals {@code true} = 原版 {@code lines()} 的顶点格式
     *                    （POSITION_COLOR_NORMAL，法线用边方向、带线宽）；
     *                    {@code false} = MaLiLib 无深度管线的顶点格式（POSITION_COLOR）。
     */
    private static void writeEdges(VertexConsumer consumer, PoseStack.Pose pose, int color,
            float lineWidth, boolean withNormals, double ox, double oy, double oz)
    {
        float x0 = (float) ox;
        float y0 = (float) oy;
        float z0 = (float) oz;
        float x1 = x0 + 1.0F;
        float y1 = y0 + 1.0F;
        float z1 = z0 + 1.0F;

        edge(consumer, pose, color, lineWidth, withNormals, x0, y0, z0, x1, y0, z0);
        edge(consumer, pose, color, lineWidth, withNormals, x1, y0, z0, x1, y0, z1);
        edge(consumer, pose, color, lineWidth, withNormals, x1, y0, z1, x0, y0, z1);
        edge(consumer, pose, color, lineWidth, withNormals, x0, y0, z1, x0, y0, z0);

        edge(consumer, pose, color, lineWidth, withNormals, x0, y1, z0, x1, y1, z0);
        edge(consumer, pose, color, lineWidth, withNormals, x1, y1, z0, x1, y1, z1);
        edge(consumer, pose, color, lineWidth, withNormals, x1, y1, z1, x0, y1, z1);
        edge(consumer, pose, color, lineWidth, withNormals, x0, y1, z1, x0, y1, z0);

        edge(consumer, pose, color, lineWidth, withNormals, x0, y0, z0, x0, y1, z0);
        edge(consumer, pose, color, lineWidth, withNormals, x1, y0, z0, x1, y1, z0);
        edge(consumer, pose, color, lineWidth, withNormals, x1, y0, z1, x1, y1, z1);
        edge(consumer, pose, color, lineWidth, withNormals, x0, y0, z1, x0, y1, z1);
    }

    private static void edge(VertexConsumer consumer, PoseStack.Pose pose, int color, float lineWidth,
            boolean withNormals, float ax, float ay, float az, float bx, float by, float bz)
    {
        if (withNormals == false)
        {
            consumer.addVertex(pose, ax, ay, az).setColor(color);
            consumer.addVertex(pose, bx, by, bz).setColor(color);
            return;
        }

        // 法线 = 边方向（与工程里既有的线框写法一致：原版 lines() 的着色器用它把线段扩成四边形）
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

        consumer.addVertex(pose, ax, ay, az).setColor(color).setNormal(pose, nx, ny, nz).setLineWidth(lineWidth);
        consumer.addVertex(pose, bx, by, bz).setColor(color).setNormal(pose, nx, ny, nz).setLineWidth(lineWidth);
    }
}
