package ink.xiuming.xtweak.feature.containerfill;

import ink.xiuming.xtweak.feature.fix.GeometrySources;
import ink.xiuming.xtweak.feature.highlight.HighlightStyles;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 「容器填充」的世界内高亮：
 * <ul>
 *   <li><b>青色</b> —— 正在粘贴的目标方块；</li>
 *   <li><b>橙色</b> —— 上一次粘贴失败的方块，保留到玩家下一次粘贴（材料不足时也保留）。</li>
 * </ul>
 *
 * <p>只发线框（{@link RenderTypes#lines()}），不填充，避免遮挡视线；无高亮时第一行就返回。</p>
 */
public final class ContainerFillHighlight
{
    private static final int ACTIVE_COLOR = 0xFF00E5FF;
    private static final int FAILED_COLOR = 0xFFFF8C00;
    private static final float ACTIVE_WIDTH = 2.0F;
    private static final float FAILED_WIDTH = 2.0F;
    private static final double MAX_DISTANCE = 64.0D;

    private static BlockPos activePos;
    private static ResourceKey<Level> activeDim;
    private static BlockPos failedPos;
    private static ResourceKey<Level> failedDim;
    private static BlockPos secondaryFailedPos;
    private static ResourceKey<Level> secondaryFailedDim;

    private ContainerFillHighlight()
    {
    }

    public static void setActive(BlockPos pos, ResourceKey<Level> dim)
    {
        activePos = pos == null ? null : pos.immutable();
        activeDim = dim;
    }

    public static void clearActive()
    {
        activePos = null;
        activeDim = null;
    }

    public static void setFailed(BlockPos pos, ResourceKey<Level> dim)
    {
        failedPos = pos == null ? null : pos.immutable();
        failedDim = dim;
    }

    /** 额外失败方块（漏斗链路的下游容器），与主失败方块一起橙色高亮。 */
    public static void setSecondaryFailed(BlockPos pos, ResourceKey<Level> dim)
    {
        secondaryFailedPos = pos == null ? null : pos.immutable();
        secondaryFailedDim = dim;
    }

    public static void clearFailed()
    {
        failedPos = null;
        failedDim = null;
        secondaryFailedPos = null;
        secondaryFailedDim = null;
    }

    /** 由 {@code LevelRenderer.submitEntities} 的 TAIL 调用。 */
    public static void submit(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector collector)
    {
        if (levelRenderState == null || collector == null)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.level == null)
        {
            return;
        }

        Vec3 cameraPos = levelRenderState.cameraRenderState == null ? null : levelRenderState.cameraRenderState.pos;

        if (cameraPos == null)
        {
            return;
        }

        ResourceKey<Level> dimension = minecraft.level.dimension();

        if (activePos != null && dimension.equals(activeDim))
        {
            submitBox(poseStack, collector, cameraPos, activePos,
                    HighlightStyles.Kind.WORKING, ACTIVE_COLOR, ACTIVE_WIDTH);
        }

        if (failedPos != null && dimension.equals(failedDim))
        {
            submitBox(poseStack, collector, cameraPos, failedPos,
                    HighlightStyles.Kind.ERROR, FAILED_COLOR, FAILED_WIDTH);
        }

        if (secondaryFailedPos != null && dimension.equals(secondaryFailedDim))
        {
            submitBox(poseStack, collector, cameraPos, secondaryFailedPos,
                    HighlightStyles.Kind.ERROR, FAILED_COLOR, FAILED_WIDTH);
        }
    }

    private static void submitBox(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camera, BlockPos pos,
            HighlightStyles.Kind kind, int fallback, float fallbackWidth)
    {
        double cx = camera.x;
        double cy = camera.y;
        double cz = camera.z;
        double x0 = pos.getX() - cx;
        double y0 = pos.getY() - cy;
        double z0 = pos.getZ() - cz;
        double x1 = x0 + 1.0D;
        double y1 = y0 + 1.0D;
        double z1 = z0 + 1.0D;

        if (camera.distanceToSqr(Vec3.atCenterOf(pos)) > MAX_DISTANCE * MAX_DISTANCE)
        {
            return;
        }

        int color = HighlightStyles.color(kind, fallback);
        float width = HighlightStyles.width(kind, fallbackWidth);
        boolean penetrate = HighlightStyles.penetrate(kind);
        boolean face = HighlightStyles.face(kind, false);

        RenderType lineType = HighlightStyles.linesType(penetrate);
        RenderType fillType = HighlightStyles.filledBoxType(penetrate);
        int lineMask = HighlightStyles.maskOf(lineType);
        int fillMask = HighlightStyles.maskOf(fillType);

        // 登记「这条管线刚刚是本功能在用」——渲染崩溃时用它做归因
        GeometrySources.markAt("容器填充", lineType,
                pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

        if (face)
        {
            GeometrySources.markAt("容器填充", fillType,
                    pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

            collector.submitCustomGeometry(poseStack, fillType,
                    (pose, consumer) -> HighlightStyles.writeUnitCubeFaces(consumer, pose, color, fillMask,
                            x0, y0, z0));
        }

        collector.submitCustomGeometry(poseStack, lineType,
                (pose, consumer) -> HighlightStyles.writeBoxEdges(consumer, pose, color, width, lineMask,
                        x0, y0, z0, x1, y1, z1));
    }

}
