package ink.xiuming.xtweak.feature.display;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.feature.highlight.HighlightStyles;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class DragonEggTeleportHighlight
{
    private static final String LOG_TAG = "龙蛋瞬移高亮";

    private static final int ARM_TICKS = 40;

    private static final double MAX_TELEPORT_DISTANCE_SQR = 48.0D * 48.0D;

    private static final double MAX_FOLLOW_DISTANCE_SQR = 24.0D * 24.0D;

    private static final double MAX_RENDER_DISTANCE = 128.0D;

    private static final float LINE_WIDTH = 3.0F;

    private static final int COLOR = 0xFFFF55FF;

    private static boolean loggedActive;

    private static ResourceKey<Level> armedDimension;
    private static BlockPos armedPos;
    private static long armedUntil;

    private static ResourceKey<Level> highlightDimension;
    private static BlockPos highlightPos;
    private static long highlightUntil;

    private DragonEggTeleportHighlight()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.DRAGON_EGG_TELEPORT_HIGHLIGHT.getBooleanValue();
    }

    public static void onUse(Level level, BlockPos pos)
    {
        if (isEnabled() == false || level == null || pos == null || level.isClientSide() == false)
        {
            return;
        }

        if (level.getBlockState(pos).is(Blocks.DRAGON_EGG) == false)
        {
            return;
        }

        armedDimension = level.dimension();
        armedPos = pos.immutable();
        armedUntil = level.getGameTime() + ARM_TICKS;
    }

    public static void onBlockUpdate(BlockPos pos, BlockState state)
    {
        if (isEnabled() == false || pos == null || state == null || state.is(Blocks.DRAGON_EGG) == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.level == null || minecraft.player == null)
        {
            return;
        }

        long now = minecraft.level.getGameTime();
        BlockPos immutable = pos.immutable();
        Vec3 center = Vec3.atCenterOf(immutable);

        if (armedPos != null && armedDimension != null && now <= armedUntil
                && armedDimension.equals(minecraft.level.dimension())
                && center.distanceToSqr(Vec3.atCenterOf(armedPos)) <= MAX_TELEPORT_DISTANCE_SQR)
        {
            highlightDimension = minecraft.level.dimension();
            highlightPos = immutable;
            highlightUntil = now + highlightTicks();

            armedPos = null;
            armedUntil = 0L;

            if (loggedActive == false)
            {
                loggedActive = true;
                XtweakLog.info(LOG_TAG, "生效", "已捕获龙蛋瞬移落点，并开始高亮 + 报坐标");
            }

            double distance = Math.sqrt(minecraft.player.blockPosition().distSqr(immutable));
            Component message = Component.translatable("xtweak.message.dragonEggTeleport",
                    immutable.getX(), immutable.getY(), immutable.getZ(),
                    String.format(java.util.Locale.ROOT, "%.1f", distance))
                    .withStyle(ChatFormatting.LIGHT_PURPLE);

            minecraft.player.displayClientMessage(message, true);
            return;
        }

        if (highlightPos != null && highlightDimension != null
                && highlightDimension.equals(minecraft.level.dimension())
                && now <= highlightUntil
                && center.distanceToSqr(Vec3.atCenterOf(highlightPos)) <= MAX_FOLLOW_DISTANCE_SQR)
        {
            highlightPos = immutable;
        }
    }

    private static int highlightTicks()
    {
        return PersonalConfig.DragonEggTeleportHighlight.DURATION_SECONDS.getIntegerValue() * 20;
    }

    public static void submit(PoseStack poseStack, LevelRenderState levelRenderState,
            SubmitNodeCollector collector)
    {
        if (isEnabled() == false || poseStack == null || levelRenderState == null || collector == null)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.level == null
                || highlightPos == null || highlightDimension == null
                || highlightDimension.equals(minecraft.level.dimension()) == false)
        {
            return;
        }

        if (minecraft.level.getGameTime() > highlightUntil)
        {
            return;
        }

        Vec3 cameraPos = levelRenderState.cameraRenderState == null
                ? null : levelRenderState.cameraRenderState.pos;

        if (cameraPos == null)
        {
            return;
        }

        if (cameraPos.distanceToSqr(Vec3.atCenterOf(highlightPos)) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE)
        {
            return;
        }

        RenderType type = HighlightStyles.linesType(true);
        int mask = HighlightStyles.maskOf(type);

        AABB box = new AABB(highlightPos).inflate(0.002D);
        double ox = box.minX - cameraPos.x;
        double oy = box.minY - cameraPos.y;
        double oz = box.minZ - cameraPos.z;

        collector.submitCustomGeometry(poseStack, type,
                (pose, consumer) -> HighlightStyles.writeUnitCubeEdges(consumer, pose, COLOR, LINE_WIDTH,
                        mask, ox, oy, oz));
    }
}
