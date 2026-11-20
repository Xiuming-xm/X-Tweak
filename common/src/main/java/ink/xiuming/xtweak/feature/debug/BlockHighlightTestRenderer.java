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

public final class BlockHighlightTestRenderer
{
    private static final String LOG_TAG = "高亮测试";

    private static final double MAX_RENDER_DISTANCE = 128.0D;

    private static final float LINE_WIDTH = 2.0F;

    private static final int FILL_ALPHA_PERCENT = 35;

    private static final int FILL_ALPHA_MIN = 0x10;

    private BlockHighlightTestRenderer()
    {
    }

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

    private static int withFillAlpha(int color)
    {
        int alpha = ((color >>> 24) & 0xFF) * FILL_ALPHA_PERCENT / 100;
        alpha = Math.max(FILL_ALPHA_MIN, Math.min(0xFF, alpha));

        return (alpha << 24) | (color & 0x00FFFFFF);
    }
}
