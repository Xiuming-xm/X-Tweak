package ink.xiuming.xtweak.feature.piston;

import ink.xiuming.xtweak.feature.fix.GeometrySources;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 「活塞强制破坏」正在处理的方块的世界内高亮。
 *
 * <h2>渲染底座为什么选这一套</h2>
 *
 * <p>1.21.9+ 的世界几何走「提交」制：{@code LevelRenderer.submitEntities} 的出口拿到
 * {@link SubmitNodeCollector}，再用 {@code collector.submitCustomGeometry(poseStack, renderType, ...)}
 * 提交自定义几何。本类沿用 {@code SleepMonsterHighlight#submitBoxes} 完全相同的通道：
 * 半透明填充用 {@link RenderTypes#debugFilledBox()}、描边用 {@link RenderTypes#lines()}，
 * 顶点写法也照抄原版的 {@code addVertex(pose, x, y, z) → setColor(argb)}
 * （线框额外 {@code setNormal} / {@code setLineWidth}）。不新注册 pipeline，不引入任何依赖。</p>
 *
 * <h2>颜色语义</h2>
 *
 * <p>正常 = <b>青色</b>（醒目但不刺眼，表示「就在手边、正在处理」）；
 * 玩家已经够不着目标 = <b>橙色</b>（提醒需要靠近，否则状态机会跳过这一格）。
 * 判据与服务端交互距离同源：{@link LocalPlayer#isWithinBlockInteractionRange(BlockPos, double)}，
 * 因此「变橙」不是另造的距离阈值，而是玩家真的点不到它了。</p>
 *
 * <h2>性能</h2>
 *
 * <p>无活跃会话 / 关闭高亮 / 玩家为空时第一行就返回，不分配任何对象、不遍历集合；
 * 有会话时才做一次极小的状态读取，并且超过 {@value #MAX_RENDER_DISTANCE} 格直接剔除。</p>
 */
public final class PbHighlightRenderer
{
    /** 正常（手够得着）的青色。 */
    private static final int TARGET_NEAR_COLOR = 0xFF00E5FF;

    /** 够不着（需要靠近）的橙色。 */
    private static final int TARGET_FAR_COLOR = 0xFFFF8C00;

    /** 可选结构方块：活塞 / 拉杆用更暗、更细的框，避免和目标抢视觉。 */
    private static final int PISTON_STRUCTURE_COLOR = 0x8022D3EE;
    private static final int LEVER_STRUCTURE_COLOR = 0x80FFD54F;

    private static final float TARGET_LINE_WIDTH = 2.0F;
    private static final float STRUCTURE_LINE_WIDTH = 1.0F;

    /** 超过这个距离不画：批量跑大选区时避免把远处一堆目标都提交进渲染队列。 */
    private static final double MAX_RENDER_DISTANCE = 64.0D;

    /** 呼吸脉冲周期（毫秒）；幅度只影响填充 alpha，线框保持足够亮。 */
    private static final double BREATH_PERIOD_MS = 900.0D;

    private PbHighlightRenderer()
    {
    }

    /** 由 {@code LevelRenderer.submitEntities} 的 TAIL 调用（每次世界渲染一次）。 */
    public static void submit(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector collector)
    {
        if (levelRenderState == null)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        Vec3 cameraPos = levelRenderState.cameraRenderState == null ? null : levelRenderState.cameraRenderState.pos;

        if (player == null || cameraPos == null)
        {
            return;
        }

        // 角点模式：白色选框（不填充，避免遮视线）。
        if (PistonForceBreak.currentMode() == PbMode.CORNER)
        {
            BlockPos cornerMin = PistonForceBreak.cornerMin();
            BlockPos cornerMax = PistonForceBreak.cornerMax();

            if (cornerMin != null && cornerMax != null)
            {
                emitSelectionOutline(poseStack, collector, cameraPos, cornerMin, cornerMax);
            }
        }

        if (PbSharedConfig.HIGHLIGHT.getBooleanValue() == false || PbBreaker.hasActiveSessions() == false)
        {
            return;
        }

        BlockPos targetPos = PbBreaker.activeHighlightTarget();

        if (targetPos == null)
        {
            return;
        }

        float breath = breath();
        boolean reachable = player.isWithinBlockInteractionRange(targetPos, 1.0D);
        int targetLineColor = reachable ? TARGET_NEAR_COLOR : TARGET_FAR_COLOR;
        int targetFillColor = withPulseAlpha(targetLineColor, 0x22, 0x18, breath);

        emitBox(poseStack, collector, cameraPos, targetPos, targetLineColor, targetFillColor,
                TARGET_LINE_WIDTH);
    }

    private static void emitSelectionOutline(PoseStack poseStack, SubmitNodeCollector collector, Vec3 cameraPos,
            BlockPos min, BlockPos max)
    {
        AABB box = new AABB(min.getX(), min.getY(), min.getZ(),
                max.getX() + 1.0D, max.getY() + 1.0D, max.getZ() + 1.0D).inflate(0.01D);

        if (cameraPos.distanceToSqr(box.getCenter()) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE)
        {
            return;
        }

        double x0 = box.minX - cameraPos.x;
        double y0 = box.minY - cameraPos.y;
        double z0 = box.minZ - cameraPos.z;
        double x1 = box.maxX - cameraPos.x;
        double y1 = box.maxY - cameraPos.y;
        double z1 = box.maxZ - cameraPos.z;

        // 登记「这条管线刚刚是本功能在用」——渲染崩溃时用它做归因
        GeometrySources.markAt("活塞破坏（选区）", RenderTypes.lines(),
                min.getX() + 0.5D, min.getY() + 0.5D, min.getZ() + 0.5D);

        collector.submitCustomGeometry(poseStack, RenderTypes.lines(),
                (pose, consumer) -> writeSelectionEdges(consumer, pose, 0xFFFFFFFF, 2.0F, x0, y0, z0, x1, y1, z1));
    }

    private static void writeSelectionEdges(VertexConsumer consumer, PoseStack.Pose pose, int color,
            float lineWidth, double x0, double y0, double z0, double x1, double y1, double z1)
    {
        float ax0 = (float) x0, ay0 = (float) y0, az0 = (float) z0;
        float ax1 = (float) x1, ay1 = (float) y1, az1 = (float) z1;

        edge(consumer, pose, color, lineWidth, ax0, ay0, az0, ax1, ay0, az0);
        edge(consumer, pose, color, lineWidth, ax1, ay0, az0, ax1, ay0, az1);
        edge(consumer, pose, color, lineWidth, ax1, ay0, az1, ax0, ay0, az1);
        edge(consumer, pose, color, lineWidth, ax0, ay0, az1, ax0, ay0, az0);
        edge(consumer, pose, color, lineWidth, ax0, ay1, az0, ax1, ay1, az0);
        edge(consumer, pose, color, lineWidth, ax1, ay1, az0, ax1, ay1, az1);
        edge(consumer, pose, color, lineWidth, ax1, ay1, az1, ax0, ay1, az1);
        edge(consumer, pose, color, lineWidth, ax0, ay1, az1, ax0, ay1, az0);
        edge(consumer, pose, color, lineWidth, ax0, ay0, az0, ax0, ay1, az0);
        edge(consumer, pose, color, lineWidth, ax1, ay0, az0, ax1, ay1, az0);
        edge(consumer, pose, color, lineWidth, ax1, ay0, az1, ax1, ay1, az1);
        edge(consumer, pose, color, lineWidth, ax0, ay0, az1, ax0, ay1, az1);
    }
    private static float breath()
    {
        return (float) (0.5D + 0.5D * Math.sin(Util.getMillis() / BREATH_PERIOD_MS * Math.PI * 2.0D));
    }

    /** 在给定颜色上叠加呼吸的低 alpha（只用于填充，线框保持清晰）。 */
    private static int withPulseAlpha(int color, int minAlpha, int amplitude, float breath)
    {
        int alpha = Math.min(0xFF, minAlpha + (int) (amplitude * breath));

        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private static void emitBox(PoseStack poseStack, SubmitNodeCollector collector, Vec3 cameraPos,
            BlockPos pos, int lineColor, int fillColor, float lineWidth)
    {
        Vec3 center = Vec3.atCenterOf(pos);

        if (cameraPos.distanceToSqr(center) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE)
        {
            return;
        }

        AABB box = new AABB(pos).inflate(0.005D);
        double ox = box.minX - cameraPos.x;
        double oy = box.minY - cameraPos.y;
        double oz = box.minZ - cameraPos.z;

        // 登记「这条管线刚刚是本功能在用」——渲染崩溃时用它做归因
        GeometrySources.markAt("活塞破坏", RenderTypes.lines(),
                pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

        collector.submitCustomGeometry(poseStack, RenderTypes.debugFilledBox(),
                (pose, consumer) -> writeFaces(consumer, pose, fillColor, ox, oy, oz));

        collector.submitCustomGeometry(poseStack, RenderTypes.lines(),
                (pose, consumer) -> writeEdges(consumer, pose, lineColor, lineWidth, ox, oy, oz));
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

    /** 描边：单位立方体的 12 条边，法线用边方向（与工程既有线框写法一致）。 */
    private static void writeEdges(VertexConsumer consumer, PoseStack.Pose pose, int color,
            float lineWidth, double ox, double oy, double oz)
    {
        float x0 = (float) ox;
        float y0 = (float) oy;
        float z0 = (float) oz;
        float x1 = x0 + 1.0F;
        float y1 = y0 + 1.0F;
        float z1 = z0 + 1.0F;

        edge(consumer, pose, color, lineWidth, x0, y0, z0, x1, y0, z0);
        edge(consumer, pose, color, lineWidth, x1, y0, z0, x1, y0, z1);
        edge(consumer, pose, color, lineWidth, x1, y0, z1, x0, y0, z1);
        edge(consumer, pose, color, lineWidth, x0, y0, z1, x0, y0, z0);

        edge(consumer, pose, color, lineWidth, x0, y1, z0, x1, y1, z0);
        edge(consumer, pose, color, lineWidth, x1, y1, z0, x1, y1, z1);
        edge(consumer, pose, color, lineWidth, x1, y1, z1, x0, y1, z1);
        edge(consumer, pose, color, lineWidth, x0, y1, z1, x0, y1, z0);

        edge(consumer, pose, color, lineWidth, x0, y0, z0, x0, y1, z0);
        edge(consumer, pose, color, lineWidth, x1, y0, z0, x1, y1, z0);
        edge(consumer, pose, color, lineWidth, x1, y0, z1, x1, y1, z1);
        edge(consumer, pose, color, lineWidth, x0, y0, z1, x0, y1, z1);
    }

    private static void edge(VertexConsumer consumer, PoseStack.Pose pose, int color, float lineWidth,
            float ax, float ay, float az, float bx, float by, float bz)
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

        consumer.addVertex(pose, ax, ay, az).setColor(color).setNormal(pose, nx, ny, nz).setLineWidth(lineWidth);
        consumer.addVertex(pose, bx, by, bz).setColor(color).setNormal(pose, nx, ny, nz).setLineWidth(lineWidth);
    }
}
