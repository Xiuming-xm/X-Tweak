package ink.xiuming.xtweak.feature.areafill;

import java.util.List;

import ink.xiuming.xtweak.feature.fix.GeometrySources;
import ink.xiuming.xtweak.feature.highlight.HighlightStyles;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 范围填充的选框/目标格高亮。
 *
 * <p>三种语义对应「高亮方式」里的三组设置：</p>
 * <ul>
 *   <li><b>框选范围</b>（白框）—— 玩家框出来的那一大块；</li>
 *   <li><b>正在工作</b>（蓝框）—— 够得着的目标格；</li>
 *   <li><b>错误</b>（橙框）—— 够不着的目标格。</li>
 * </ul>
 *
 * <p>「高亮方式」总开关关闭时，这里的常量就是最终外观（与本功能改造前完全一致）。</p>
 */
public final class AreaFillRenderer
{
    private static final int SELECTION_COLOR = 0xFFFFFFFF;
    private static final int NEAR_COLOR = 0xFF00E5FF;
    private static final int FAR_COLOR = 0xFFFF8C00;
    private static final float SELECTION_WIDTH = 2.0F;
    private static final float NEAR_WIDTH = 1.0F;
    private static final float FAR_WIDTH = 2.0F;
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

        // 蓝色 = 正在工作的格子（破坏/放置进行中），橙色 = 正在工作但够不到的那一格；
        // 不再把「全部待处理格」都画成蓝色（用户口径：那样看不出进度）。
        List<BlockPos> targets = AreaFill.currentWorkPositions();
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
                    emitBox(poseStack, collector, camera, box,
                            HighlightStyles.Kind.SELECTION, SELECTION_COLOR, SELECTION_WIDTH, false);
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
            AABB box = new AABB(pos).inflate(0.005D);

            if (camera.distanceToSqr(box.getCenter()) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE)
            {
                continue;
            }

            emitBox(poseStack, collector, camera, box,
                    reachable ? HighlightStyles.Kind.WORKING : HighlightStyles.Kind.ERROR,
                    reachable ? NEAR_COLOR : FAR_COLOR,
                    reachable ? NEAR_WIDTH : FAR_WIDTH,
                    false);
        }
    }

    /**
     * 画一个方框：边框 + （可选的）面。
     *
     * @param kind      高亮语义（决定用哪一组外观设置）
     * @param fallback  统一开关关闭时使用的兜底颜色
     * @param fallbackWidth 统一开关关闭时使用的兜底粗细
     * @param fallbackFace   统一开关关闭时是否渲染面（本功能原本不画面）
     */
    private static void emitBox(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camera,
            AABB box, HighlightStyles.Kind kind, int fallback, float fallbackWidth, boolean fallbackFace)
    {
        double x0 = box.minX - camera.x;
        double y0 = box.minY - camera.y;
        double z0 = box.minZ - camera.z;
        double x1 = box.maxX - camera.x;
        double y1 = box.maxY - camera.y;
        double z1 = box.maxZ - camera.z;

        int color = HighlightStyles.color(kind, fallback);
        float width = HighlightStyles.width(kind, fallbackWidth);
        boolean penetrate = HighlightStyles.penetrate(kind);
        boolean face = HighlightStyles.face(kind, fallbackFace);

        RenderType lineType = HighlightStyles.linesType(penetrate);
        RenderType fillType = HighlightStyles.filledBoxType(penetrate);
        int lineMask = HighlightStyles.maskOf(lineType);
        int fillMask = HighlightStyles.maskOf(fillType);

        // 登记「这条管线刚刚是本功能在用」——渲染崩溃时用它做归因
        GeometrySources.markAt("范围填充", lineType,
                box.minX + 0.5D, box.minY + 0.5D, box.minZ + 0.5D);

        if (face)
        {
            GeometrySources.markAt("范围填充", fillType,
                    box.minX + 0.5D, box.minY + 0.5D, box.minZ + 0.5D);

            collector.submitCustomGeometry(poseStack, fillType,
                    (pose, consumer) -> HighlightStyles.writeBoxFaces(consumer, pose, color, fillMask,
                            x0, y0, z0, x1, y1, z1));
        }

        collector.submitCustomGeometry(poseStack, lineType,
                (pose, consumer) -> HighlightStyles.writeBoxEdges(consumer, pose, color, width, lineMask,
                        x0, y0, z0, x1, y1, z1));
    }
}
