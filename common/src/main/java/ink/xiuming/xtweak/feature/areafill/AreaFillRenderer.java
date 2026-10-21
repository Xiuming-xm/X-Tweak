package ink.xiuming.xtweak.feature.areafill;

import java.util.List;

import ink.xiuming.xtweak.feature.fix.GeometrySources;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 范围填充的选框/目标格高亮。 */
public final class AreaFillRenderer
{
    private static final int SELECTION_COLOR = 0xFFFFFFFF;
    private static final int NEAR_COLOR = 0xFF00E5FF;
    private static final int FAR_COLOR = 0xFFFF8C00;
    private static final int MAX_TARGET_BOXES = 256;
    private static final double MAX_RENDER_DISTANCE = 64.0D;

    private AreaFillRenderer()
    {
    }

    public static void submit(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector collector)
    {
        if (poseStack == null || levelRenderState == null || collector == null
                || AreaFill.isHighlightEnabled() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        Vec3 camera = levelRenderState.cameraRenderState == null
                ? null : levelRenderState.cameraRenderState.pos;

        if (player == null || camera == null)
        {
            return;
        }

        List<BlockPos> targets = AreaFill.renderTargets(player, MAX_TARGET_BOXES);
        boolean hasSelection = AreaFill.hasSelection();

        if (hasSelection)
        {
            BlockPos min = AreaFill.selectionMin();
            BlockPos max = AreaFill.selectionMax();

            if (min != null && max != null)
            {
                AABB box = new AABB(min.getX(), min.getY(), min.getZ(),
                        max.getX() + 1.0D, max.getY() + 1.0D, max.getZ() + 1.0D).inflate(0.01D);

                if (camera.distanceToSqr(box.getCenter()) <= MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE)
                {
                    emitBox(poseStack, collector, camera, box, SELECTION_COLOR, 2.0F);
                }
            }
        }

        for (BlockPos pos : targets)
        {
            if (pos == null)
            {
                continue;
            }

            boolean reachable = player.isWithinBlockInteractionRange(pos, 1.0D);
            int color = reachable ? NEAR_COLOR : FAR_COLOR;
            AABB box = new AABB(pos).inflate(0.005D);

            if (camera.distanceToSqr(box.getCenter()) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE)
            {
                continue;
            }

            emitBox(poseStack, collector, camera, box, color, reachable ? 1.0F : 2.0F);
        }
    }

    private static void emitBox(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camera,
            AABB box, int color, float lineWidth)
    {
        double x0 = box.minX - camera.x;
        double y0 = box.minY - camera.y;
        double z0 = box.minZ - camera.z;
        double x1 = box.maxX - camera.x;
        double y1 = box.maxY - camera.y;
        double z1 = box.maxZ - camera.z;

        // 登记「这条管线刚刚是本功能在用」——渲染崩溃时用它做归因
        GeometrySources.markAt("范围填充", RenderTypes.lines(),
                box.minX + 0.5D, box.minY + 0.5D, box.minZ + 0.5D);

        collector.submitCustomGeometry(poseStack, RenderTypes.lines(),
                (pose, consumer) -> writeEdges(consumer, pose, color, lineWidth, x0, y0, z0, x1, y1, z1));
    }

    private static void writeEdges(VertexConsumer consumer, PoseStack.Pose pose, int color,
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

    private static void edge(VertexConsumer consumer, PoseStack.Pose pose, int color, float lineWidth,
            float x0, float y0, float z0, float x1, float y1, float z1)
    {
        consumer.addVertex(pose, x0, y0, z0).setColor(color).setNormal(0.0F, 1.0F, 0.0F).setLineWidth(lineWidth);
        consumer.addVertex(pose, x1, y1, z1).setColor(color).setNormal(0.0F, 1.0F, 0.0F).setLineWidth(lineWidth);
    }
}
