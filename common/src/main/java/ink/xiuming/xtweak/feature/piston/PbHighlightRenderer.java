package ink.xiuming.xtweak.feature.piston;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.fix.GeometrySources;
import ink.xiuming.xtweak.feature.highlight.HighlightStyles;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class PbHighlightRenderer
{
    private static final int TARGET_NEAR_COLOR = 0xFF00E5FF;

    private static final int TARGET_FAR_COLOR = 0xFFFF8C00;

    private static final int PISTON_STRUCTURE_COLOR = 0x8022D3EE;
    private static final int LEVER_STRUCTURE_COLOR = 0x80FFD54F;

    private static final float TARGET_LINE_WIDTH = 2.0F;
    private static final float STRUCTURE_LINE_WIDTH = 1.0F;

    private static final double MAX_RENDER_DISTANCE = 64.0D;

    private static final double BREATH_PERIOD_MS = 900.0D;

    private PbHighlightRenderer()
    {
    }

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

        if (XTweakConfigs.Features.PISTON_FORCE_BREAK.getBooleanValue()
                && PistonForceBreak.currentMode() == PbMode.CORNER)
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
        HighlightStyles.Kind kind = reachable ? HighlightStyles.Kind.WORKING : HighlightStyles.Kind.ERROR;
        int targetLineColor = HighlightStyles.color(kind, reachable ? TARGET_NEAR_COLOR : TARGET_FAR_COLOR);
        int targetFillColor = withPulseAlpha(targetLineColor, 0x22, 0x18, breath);

        emitBox(poseStack, collector, cameraPos, targetPos, kind, targetLineColor, targetFillColor,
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

        int color = HighlightStyles.color(HighlightStyles.Kind.SELECTION, 0xFFFFFFFF);
        float width = HighlightStyles.width(HighlightStyles.Kind.SELECTION, 2.0F);
        boolean penetrate = HighlightStyles.penetrate(HighlightStyles.Kind.SELECTION);
        RenderType lineType = HighlightStyles.linesType(penetrate);
        int lineMask = HighlightStyles.maskOf(lineType);

        GeometrySources.markAt("活塞破坏（选区）", lineType,
                min.getX() + 0.5D, min.getY() + 0.5D, min.getZ() + 0.5D);

        collector.submitCustomGeometry(poseStack, lineType,
                (pose, consumer) -> HighlightStyles.writeBoxEdges(consumer, pose, color, width, lineMask,
                        x0, y0, z0, x1, y1, z1));
    }

    private static float breath()
    {
        return (float) (0.5D + 0.5D * Math.sin(Util.getMillis() / BREATH_PERIOD_MS * Math.PI * 2.0D));
    }

    private static int withPulseAlpha(int color, int minAlpha, int amplitude, float breath)
    {
        int alpha = Math.min(0xFF, minAlpha + (int) (amplitude * breath));

        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private static void emitBox(PoseStack poseStack, SubmitNodeCollector collector, Vec3 cameraPos,
            BlockPos pos, HighlightStyles.Kind kind, int lineColor, int fillColor, float lineWidth)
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

        float width = HighlightStyles.width(kind, lineWidth);
        boolean penetrate = HighlightStyles.penetrate(kind);
        boolean face = HighlightStyles.face(kind, true);

        RenderType lineType = HighlightStyles.linesType(penetrate);
        RenderType fillType = HighlightStyles.filledBoxType(penetrate);
        int lineMask = HighlightStyles.maskOf(lineType);
        int fillMask = HighlightStyles.maskOf(fillType);

        GeometrySources.markAt("活塞破坏", lineType,
                pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

        if (face)
        {
            GeometrySources.markAt("活塞破坏", fillType,
                    pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

            collector.submitCustomGeometry(poseStack, fillType,
                    (pose, consumer) -> HighlightStyles.writeUnitCubeFaces(consumer, pose, fillColor, fillMask,
                            ox, oy, oz));
        }

        collector.submitCustomGeometry(poseStack, lineType,
                (pose, consumer) -> HighlightStyles.writeUnitCubeEdges(consumer, pose, lineColor, width,
                        lineMask, ox, oy, oz));
    }
}
