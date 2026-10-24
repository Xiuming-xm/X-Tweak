package ink.xiuming.xtweak.feature.debug;

import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.feature.fix.GeometrySources;
import ink.xiuming.xtweak.feature.highlight.HighlightStyles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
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
 *   <tr><td>穿透 = 关</td><td>边框</td><td>{@link net.minecraft.client.renderer.rendertype.RenderTypes#lines()}（原版，参与深度）</td>
 *       <td>POSITION_COLOR_NORMAL + 线宽</td></tr>
 *   <tr><td>穿透 = 关</td><td>面</td><td>{@code debugFilledBox()}（原版，参与深度）</td>
 *       <td>POSITION_COLOR</td></tr>
 *   <tr><td>穿透 = 开</td><td>边框</td><td>自建：原版 {@code LINES} 管线 + 关深度（着色器同 {@code lines()}）</td>
 *       <td>POSITION_COLOR_NORMAL + 线宽</td></tr>
 *   <tr><td>穿透 = 开</td><td>面</td><td>自建：MaLiLib {@code POSITION_COLOR_TRANSLUCENT_NO_DEPTH_NO_CULL}</td>
 *       <td>POSITION_COLOR</td></tr>
 * </table>
 *
 * <p><b>为什么「穿透 = 关」一定要走原版那两个常量</b>：本模组另外四类高亮
 * （范围填充、容器填充、活塞破坏、睡眠怪物）走的就是 {@code RenderTypes.lines()} /
 * {@code debugFilledBox()}。高亮测试的意义就是「把那条路摆到画面上」——
 * 如果它自己也换一条管线，就测不出「开光影后高亮不见了」这类问题了。</p>
 *
 * <p><b>穿透模式的粗细（2026-10-24 修复）</b>：穿透分支原来直接套 MaLiLib 的
 * {@code DEBUG_LINES_*} 管线，而那条管线用的着色器不读 {@code LineWidth}
 * （只写进对线段无效的 {@code gl_PointSize}，GL 核心模式线宽又恒为 1），
 * 于是「一开穿透，粗细就变回 1px」。现在 {@link HighlightStyles#linesType(boolean)}
 * 会自建一条「原版 {@code LINES} 的着色器 / 顶点格式 + 关深度」的管线，
 * 穿透模式的粗细与普通模式一致。</p>
 *
 * <h2>顶点怎么写：由管线的顶点格式决定（2026-10-21 修复）</h2>
 *
 * <p>原版 1.21.11 的实际顶点格式（javap 实测 {@code RenderPipelines} 静态块）：</p>
 * <ul>
 *   <li>{@code LINES} ← {@code LINES_SNIPPET} =
 *       {@code POSITION_COLOR_NORMAL_LINE_WIDTH}，<b>要</b> Normal 与 LineWidth；</li>
 *   <li>{@code DEBUG_FILLED_BOX} ← {@code DEBUG_FILLED_SNIPPET} =
 *       {@code POSITION_COLOR}，<b>不要</b> Normal 与 LineWidth。</li>
 * </ul>
 *
 * <p><b>这一版踩过的坑</b>：原来用一个手写布尔量 {@code flatVertices = penetrate}
 * 来决定「要不要写法线与法线」，却把它传进了名为 {@code withNormals} 的形参 ——
 * 两个名字语义正好相反。于是「关闭穿透渲染」时只写了颜色，却把顶点塞进
 * {@code RenderTypes.lines()} ⇒ 缺 Normal 与 LineWidth ⇒ 崩。</p>
 *
 * <p><b>现在的做法</b>：统一交给 {@link HighlightStyles} —— 它用
 * {@link net.minecraft.client.renderer.rendertype.RenderType#format()} 问这条管线
 * 到底要哪些元素，要什么写什么。换管线、换 MaLiLib 版本都不用改代码。</p>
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

        // 管线与顶点元素掩码统一由 HighlightStyles 提供（自建无深度管线 + 按格式写元素）
        RenderType lineType = HighlightStyles.linesType(penetrate);
        RenderType fillType = HighlightStyles.filledBoxType(penetrate);
        int lineMask = HighlightStyles.maskOf(lineType);
        int fillMask = HighlightStyles.maskOf(fillType);

        int fillColor = withFillAlpha(color);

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

            if (face)
            {
                GeometrySources.markAt("高亮测试", fillType,
                        pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

                collector.submitCustomGeometry(poseStack, fillType,
                        (pose, consumer) -> HighlightStyles.writeUnitCubeFaces(consumer, pose, fillColor,
                                fillMask, ox, oy, oz));
            }

            if (outline)
            {
                GeometrySources.markAt("高亮测试", lineType,
                        pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

                collector.submitCustomGeometry(poseStack, lineType,
                        (pose, consumer) -> HighlightStyles.writeUnitCubeEdges(consumer, pose, color, LINE_WIDTH,
                                lineMask, ox, oy, oz));
            }
        }
    }

    /** 填充色：保留配置里的 RGB，alpha 压到 {@value #FILL_ALPHA_PERCENT}%。 */
    private static int withFillAlpha(int color)
    {
        int alpha = ((color >>> 24) & 0xFF) * FILL_ALPHA_PERCENT / 100;
        alpha = Math.max(FILL_ALPHA_MIN, Math.min(0xFF, alpha));

        return (alpha << 24) | (color & 0x00FFFFFF);
    }
}
