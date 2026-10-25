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

/**
 * <b>「龙蛋瞬移高亮」</b>—— 右键龙蛋后，把瞬移落点框出来并在动作栏报坐标。
 *
 * <h2>为什么要「等包」而不是自己算</h2>
 *
 * <p>1.21.11 的 {@code DragonEggBlock#teleport} 在客户端只负责<b>撒粒子</b>：
 * javap 实测里头 {@code if (level.isClientSide())} 分支跑完 128 次粒子循环就直接
 * {@code return}，真正改方块的 {@code Level.setBlock / removeBlock} 只在服务端执行。
 * 客户端是<b>靠服务端发来的方块更新包</b>才知道蛋去了哪。</p>
 *
 * <p>所以这里不猜目的地（目的地的随机数来自 {@code Level.random}，两端本来就不同步），
 * 而是：右键时<b>记下起点与时间戳</b>，随后在
 * {@code ClientPacketListener#handleBlockUpdate} 里看到「新位置变成龙蛋」就认账。
 * 距离上再卡一道（瞬移范围是 ±16 / ±8 / ±16，留到 48 格足够），避免误认别的龙蛋。</p>
 *
 * <h2>连续右键为什么不会漏报</h2>
 *
 * <p>判断顺序是「<b>先看有没有刚右键的起点</b>，再看是不是上一颗蛋在跟随下落」。
 * 反过来的话，两次落点相距不远时，第二次会被当成「上一颗蛋又落了一格」，
 * 只挪框不报坐标（实机复现过）。</p>
 *
 * <h2>为什么会「跟着走」</h2>
 *
 * <p>龙蛋落在没有支撑的位置会继续下落（{@code FallingBlock}）。下落每走一格都会再来一个
 * 方块更新包，于是高亮框会跟着最新位置走；只要还在高亮窗口内、且与上一格相距不远，
 * 就只移动框子，不重复报坐标。</p>
 *
 * <h2>提示与时长</h2>
 *
 * <p>坐标走<b>动作栏</b>（{@code displayClientMessage(..., true)}），连续右键不会刷满聊天栏。
 * 高亮时长由子设置控制：1–300 秒，默认 15 秒。</p>
 *
 * <h2>渲染</h2>
 *
 * <p>和本模组其它世界内高亮共用 {@link HighlightStyles}：自建一条「原版 LINES 着色器 +
 * 关深度」的管线，所以被地形挡住也能看见。只画一个框，每帧最多一次提交，
 * 高亮结束后第一行就返回。</p>
 */
public final class DragonEggTeleportHighlight
{
    private static final String LOG_TAG = "龙蛋瞬移高亮";

    /** 右键之后等包的时间：2 秒。网络再慢也够了，超过就当这次没瞬移。 */
    private static final int ARM_TICKS = 40;

    /** 起点 → 落点的最大允许距离（平方）。瞬移本身最大约 ±16/±8/±16。 */
    private static final double MAX_TELEPORT_DISTANCE_SQR = 48.0D * 48.0D;

    /** 落点 → 后续更新（下落）的最大允许距离（平方）。 */
    private static final double MAX_FOLLOW_DISTANCE_SQR = 24.0D * 24.0D;

    /** 超过这个距离不画（与其它高亮保持一致）。 */
    private static final double MAX_RENDER_DISTANCE = 128.0D;

    private static final float LINE_WIDTH = 3.0F;

    /** 龙蛋的紫色。 */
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

    /**
     * 右键龙蛋（客户端预测调用 {@code DragonEggBlock#useWithoutItem} 时）记下起点。
     *
     * <p>只在客户端记录，不 cancel、不改返回值 —— 原版的粒子与发包照旧。</p>
     */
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

    /** 方块更新包：新位置是龙蛋时认账。 */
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

        // ⚠ 顺序很重要：**先**判断「这是不是刚刚右键的那次瞬移」。
        // 如果先走下面的「跟随」分支，连续两次右键且落点相距不远时，
        // 第二次会被当成「上一颗蛋又下落了一格」，只挪框不报坐标（实机复现过）。
        if (armedPos != null && armedDimension != null && now <= armedUntil
                && armedDimension.equals(minecraft.level.dimension())
                && center.distanceToSqr(Vec3.atCenterOf(armedPos)) <= MAX_TELEPORT_DISTANCE_SQR)
        {
            highlightDimension = minecraft.level.dimension();
            highlightPos = immutable;
            highlightUntil = now + highlightTicks();

            // 一次右键只认一个落点。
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

            // 动作栏而不是聊天栏：连续右键不会把聊天记录刷满。
            minecraft.player.displayClientMessage(message, true);
            return;
        }

        // 已经在高亮：下落/再次更新只把框子挪过去，不重复报坐标。
        if (highlightPos != null && highlightDimension != null
                && highlightDimension.equals(minecraft.level.dimension())
                && now <= highlightUntil
                && center.distanceToSqr(Vec3.atCenterOf(highlightPos)) <= MAX_FOLLOW_DISTANCE_SQR)
        {
            highlightPos = immutable;
        }
    }

    /** 高亮持续 tick 数：子设置里的秒数 × 20。 */
    private static int highlightTicks()
    {
        return PersonalConfig.DragonEggTeleportHighlight.DURATION_SECONDS.getIntegerValue() * 20;
    }

    /** 由 {@code LevelRenderer#submitEntities} 的 TAIL 调用。 */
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

        // 关深度的线框：被地形挡住也能看见。
        RenderType type = HighlightStyles.linesType(true);
        int mask = HighlightStyles.maskOf(type);

        // 外扩一点点：与相邻方块轮廓重合时避免 z-fighting。
        AABB box = new AABB(highlightPos).inflate(0.002D);
        double ox = box.minX - cameraPos.x;
        double oy = box.minY - cameraPos.y;
        double oz = box.minZ - cameraPos.z;

        collector.submitCustomGeometry(poseStack, type,
                (pose, consumer) -> HighlightStyles.writeUnitCubeEdges(consumer, pose, COLOR, LINE_WIDTH,
                        mask, ox, oy, oz));
    }
}
