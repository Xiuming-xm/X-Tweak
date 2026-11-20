package ink.xiuming.xtweak.feature.easter;


import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * 干扰彩蛋的共享状态：目标玩家、强度、开关判定。
 *
 * <p>「污染」的噪域叠加层（{@code NoiseFieldOverlay}）、泛红、攻击/交互屏蔽、
 * nametag 隐藏与拾取过滤都读这里，
 * 保证画面与拦截判定看到的是同一份状态。</p>
 *
 * <p>触发只由"视线朝向目标玩家"决定，且<b>永远排除自己</b>：第一人称、第三人称正/背面、
 * 灵魂出窍（相机离体但 minecraft.player 仍是自己）都不会触发。</p>
 *
 * <p>瞄准锚点是<b>整具身体</b>（包围盒竖直采样点 + 中间高度四角），不是眼睛：
 * 瞄脚、瞄腿、瞄胸口、瞄头都算"瞄着目标"，近距离也不会因为眼睛偏在准星上方而掉强度。</p>
 */
public final class GlitchState
{
    /** 视线夹角阈值：低于这个点积完全不触发。 */
    /** 拿不到投影矩阵时的兜底阈值；正常路径用 {@link #minDotFor} 按 FOV 现算。 */
    private static final float MIN_DOT_FALLBACK = 0.55F;
    private static final double MAX_DISTANCE = 256.0D;
    private static final double NEAR_DISTANCE = 4.0D;
    private static final float SMOOTHING = 0.25F;
    private static final float MIN_INTENSITY = 0.02F;
    /** 近身整屏噪域的距离区间：≤1 格整屏，1~3 格之间平滑过渡。 */
    private static final double FULLSCREEN_NEAR = 1.0D;
    private static final double FULLSCREEN_FAR = 3.0D;
    /** 兜底：HUD 和叠加层可能在同一帧各调一次 tick，5ms 内只算一次。 */
    private static final long TICK_INTERVAL_NANOS = 5_000_000L;

    /** 噪域强度：瞄着目标（任意部位）就恒为 1，只做开/关平滑。 */
    private static float intensity;
    /** 视线正对目标的平滑程度（0..1），只驱动全屏泛红，与噪域强度无关。 */
    private static float gaze;
    private static long frame;
    private static long lastTickNanos;
    private static Player target;
    /** 最近一帧世界渲染使用的投影矩阵，由 GameRendererProjectionMixin 捕获。 */
    private static final Matrix4f WORLD_PROJECTION = new Matrix4f();
    private static boolean hasWorldProjection;
    private static boolean projectionFallbackLogged;

    private GlitchState()
    {
    }

    public static void tick(Minecraft minecraft)
    {
        long now = System.nanoTime();

        if (now - lastTickNanos < TICK_INTERVAL_NANOS)
        {
            return;
        }

        lastTickNanos = now;

        // 不再因为 hideGui（F1）或打开了界面就停：噪域要画在所有界面之上，
        // 只由「世界/玩家是否存在 + 彩蛋开关 + 视线是否对着目标」决定。
        if (minecraft.level == null || minecraft.player == null
                || !XTweakConfigs.Features.GLITCH_EGG.getBooleanValue())
        {
            intensity = 0.0F;
            gaze = 0.0F;
            target = null;
            return;
        }

        // 必须"看着"他才触发：阈值随 FOV 变化（minDotFor），侧看/背后不画。
        Player owner = findTarget(minecraft);
        float wanted = owner == null ? 0.0F : targetIntensity(minecraft, owner);
        target = wanted > 0.0F ? owner : null;

        // 视线正对程度（0..1）：驱动全屏泛红，越正对越红。
        gaze += (wanted - gaze) * (wanted > gaze ? SMOOTHING : SMOOTHING * 1.6F);

        // 噪域强度：看着目标（脚/腿/胸/头任意部位）就是满强度，不再随角度变弱。
        float noiseWanted = target != null ? 1.0F : 0.0F;
        intensity += (noiseWanted - intensity) * (noiseWanted > intensity ? SMOOTHING : SMOOTHING * 1.6F);

        if (target == null && intensity < MIN_INTENSITY)
        {
            intensity = 0.0F;
            gaze = 0.0F;
            return;
        }

        frame++;
    }

    public static float intensity()
    {
        return intensity;
    }

    /** 视线正对目标的平滑程度（0..1）：噪域叠加层用它算全屏泛红的透明度。 */
    public static float redStrength()
    {
        return gaze;
    }

    public static long frame()
    {
        return frame;
    }

    public static boolean isActive()
    {
        return intensity > MIN_INTENSITY && XTweakConfigs.Features.GLITCH_EGG.getBooleanValue();
    }

    /** 「污染」总开关，供拾取过滤等热路径做零成本早退。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.GLITCH_EGG.getBooleanValue();
    }

    /** 退出世界/回标题界面时清零，避免下次进场时残留强度闪一下。 */
    public static void reset()
    {
        intensity = 0.0F;
        gaze = 0.0F;
        target = null;
    }

    /** 由 GameRendererProjectionMixin 在 renderLevel 里调用：记住本帧世界投影。 */
    public static void captureProjection(Matrix4f projection)
    {
        if (projection == null)
        {
            return;
        }

        WORLD_PROJECTION.set(projection);
        hasWorldProjection = true;
    }

    /**
     * 目标玩家当前帧的屏幕包围盒。
     *
     * @return {中心X, 中心Y, 半宽, 半高}，0..1 归一化屏幕坐标（y 向上，和噪域 mask 着色器一致）；
     *         null 表示这一帧不画（目标被移除、在相机背后、没有任何有效投影点）。
     */
    public static float[] targetZone()
    {
        Player owner = target;

        if (owner == null || owner.isRemoved())
        {
            return null;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null || minecraft.player == null)
        {
            return null;
        }

        return zoneFor(owner, minecraft.gameRenderer.getMainCamera(), projectionMatrix(minecraft));
    }

    /** 指定玩家当前帧的屏幕包围盒（不依赖 {@link #target}，供 tick 判断他在不在画面里）。 */
    private static float[] zoneFor(Player owner, Camera camera, Matrix4f projection)
    {
        if (owner == null || owner.isRemoved() || projection == null)
        {
            return null;
        }

        // 视图矩阵 = 相机朝向的逆旋转 * 平移到相机坐标原点。
        Vec3 eye = camera.position();
        Quaternionf inverseRotation = new Quaternionf(camera.rotation()).conjugate();
        Matrix4f view = new Matrix4f()
                .rotate(inverseRotation)
                .translate((float) -eye.x, (float) -eye.y, (float) -eye.z);
        Matrix4f mvp = new Matrix4f(projection).mul(view);

        // 稍微放大包围盒：盖住模型、名牌，并给膨胀出来的光晕留位置。
        AABB box = owner.getBoundingBox().inflate(0.15D);

        // 包围盒中心必须真正在相机前方：侧看/背后时哪怕个别角点在前，也不该走"跨平面整屏兜底"。
        Vector4f centerClip = new Vector4f((float) ((box.minX + box.maxX) * 0.5D),
                (float) ((box.minY + box.maxY) * 0.5D), (float) ((box.minZ + box.maxZ) * 0.5D), 1.0F);
        mvp.transform(centerClip);

        if (centerClip.w <= 0.05F)
        {
            return null;
        }

        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        int valid = 0;

        for (int corner = 0; corner < 8; corner++)
        {
            float x = (corner & 1) == 0 ? (float) box.minX : (float) box.maxX;
            float y = (corner & 2) == 0 ? (float) box.minY : (float) box.maxY;
            float z = (corner & 4) == 0 ? (float) box.minZ : (float) box.maxZ;

            Vector4f clip = new Vector4f(x, y, z, 1.0F);
            mvp.transform(clip);

            if (Math.abs(clip.w) <= 0.05F)
            {
                continue;
            }

            float screenX = Mth.clamp(clip.x / clip.w * 0.5F + 0.5F, 0.0F, 1.0F);
            float screenY = Mth.clamp(clip.y / clip.w * 0.5F + 0.5F, 0.0F, 1.0F);

            minX = Math.min(minX, screenX);
            minY = Math.min(minY, screenY);
            maxX = Math.max(maxX, screenX);
            maxY = Math.max(maxY, screenY);
            valid++;
        }

        if (valid == 0)
        {
            return null;
        }

        // 身体跨过相机平面（贴脸、侧身、宽 FOV 下只露出边缘）：屏幕里仍看得见他，
        // 直接整屏兜底，避免只投影出几个角点导致噪域缺一块、人在屏幕边缘露出来。
        if (valid < 8)
        {
            return new float[] {0.5F, 0.5F, 1.0F, 1.0F};
        }

        minX = Mth.clamp(minX - 0.012F, 0.0F, 1.0F);
        minY = Mth.clamp(minY - 0.012F, 0.0F, 1.0F);
        maxX = Mth.clamp(maxX + 0.012F, 0.0F, 1.0F);
        maxY = Mth.clamp(maxY + 0.012F, 0.0F, 1.0F);

        float halfW = (maxX - minX) * 0.5F;
        float halfH = (maxY - minY) * 0.5F;

        if (halfW <= 0.0F || halfH <= 0.0F)
        {
            return null;
        }

        // 近身平滑长大：≤1 格 grow=1（整屏），1~3 格 smoothstep 过渡，≥3 格 grow=0（只盖身体）。
        double boxDistance = Math.sqrt(box.distanceToSqr(eye));
        float t = (float) Mth.clamp((boxDistance - FULLSCREEN_NEAR) / (FULLSCREEN_FAR - FULLSCREEN_NEAR), 0.0D, 1.0D);
        float grow = 1.0F - t * t * (3.0F - 2.0F * t);

        if (grow > 0.0F)
        {
            halfW = Mth.lerp(grow, halfW, 1.0F);
            halfH = Mth.lerp(grow, halfH, 1.0F);
        }

        return new float[] {(minX + maxX) * 0.5F, (minY + maxY) * 0.5F, halfW, halfH};
    }

    private static Matrix4f projectionMatrix(Minecraft minecraft)
    {
        if (hasWorldProjection)
        {
            return WORLD_PROJECTION;
        }

        if (!projectionFallbackLogged)
        {
            projectionFallbackLogged = true;
            System.err.println("[X-Tweak] 未捕获世界投影，噪域使用基础 FOV 估算");
        }

        // 兜底：没有捕获到世界投影时用基础 FOV 估算（冲刺/水下/变焦时略有偏差）。
        return minecraft.gameRenderer.getProjectionMatrix(minecraft.options.fov().get());
    }

    /** 是否正在屏蔽对目标玩家的攻击/交互。 */
    public static boolean isBlocking()
    {
        return isActive()
                && XTweakConfigs.Features.GLITCH_EGG_BLOCK.getBooleanValue()
                && target != null
                && target.isAlive()
                && !target.isSpectator();
    }

    public static boolean shouldBlock(Entity entity)
    {
        return entity != null && entity == target && isBlocking();
    }

    /** 名字是否在「污染源」列表里（忽略大小写与首尾空格；自己永远不算）。 */
    public static boolean isWhitelisted(Entity entity)
    {
        if (!(entity instanceof Player player))
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && minecraft.player == player)
        {
            return false;
        }

        return matches(player);
    }

    /**
     * 客户端内是否把该实体当作不存在：隐藏 nametag、屏蔽准星拾取、不计入实体数量 HUD。
     *
     * <p>只在「污染」开启时生效，关闭后所有副作用一并消失。</p>
     */
    public static boolean shouldHideEntity(Entity entity)
    {
        return XTweakConfigs.Features.GLITCH_EGG.getBooleanValue() && isWhitelisted(entity);
    }

    /**
     * 屏幕上某点是否被噪域盖住（GUI 像素坐标，y 向下）。
     *
     * <p>只有开着界面、污染激活且目标在屏幕内时才返回 true；游戏内（screen == null）恒为 false，
     * 攻击/交互仍然由 {@link #shouldBlock(Entity)} 负责。</p>
     */
    public static boolean isScreenPointBlocked(Minecraft minecraft, double guiX, double guiY)
    {
        if (minecraft == null || minecraft.screen == null
                || !XTweakConfigs.Features.GLITCH_EGG.getBooleanValue()
                || target == null)
        {
            return false;
        }

        float[] zone = targetZone();

        if (zone == null)
        {
            return false;
        }

        int guiWidth = minecraft.getWindow().getGuiScaledWidth();
        int guiHeight = minecraft.getWindow().getGuiScaledHeight();

        if (guiWidth <= 0 || guiHeight <= 0)
        {
            return false;
        }

        // 噪域 zone 是 0..1、y 向上（gl_FragCoord）；GUI 是像素、y 向下。
        double nx = guiX / guiWidth;
        double ny = 1.0D - guiY / guiHeight;
        double marginX = 2.0D / guiWidth;
        double marginY = 2.0D / guiHeight;

        return Math.abs(nx - zone[0]) <= zone[2] + marginX
                && Math.abs(ny - zone[1]) <= zone[3] + marginY;
    }

    /** 第一个「正被看着」的污染源玩家：按 FOV 锥角判定，侧看/背后不算，避免第一个在背后的人挡住候选人。 */
    private static Player findTarget(Minecraft minecraft)
    {
        Vec3 eye = minecraft.gameRenderer.getMainCamera().position();

        for (Player player : minecraft.level.players())
        {
            // 关键：永远排除自己。
            if (player == null || player == minecraft.player || !matches(player))
            {
                continue;
            }

            // 隐身/旁观保持旧行为：不触发，别把隐身玩家暴露出来。
            if (player.isInvisible() || player.isSpectator())
            {
                continue;
            }

            if (Math.sqrt(player.getBoundingBox().distanceToSqr(eye)) > MAX_DISTANCE)
            {
                continue;
            }

            if (targetIntensity(minecraft, player) > 0.0F)
            {
                return player;
            }
        }

        return null;
    }

    /**
     * 当前视野的余弦阈值：屏幕角半径（垂直/水平取大者）×1.05 作为"看着"的范围。
     *
     * <p>FOV 改成 30 或 110，屏幕边缘的人都算看着；90° 侧看、背后永远不算。</p>
     */
    private static float minDotFor(Minecraft minecraft)
    {
        Matrix4f projection = projectionMatrix(minecraft);

        if (projection == null)
        {
            return MIN_DOT_FALLBACK;
        }

        float m11 = Math.abs(projection.m11());
        float m00 = Math.abs(projection.m00());

        if (m11 < 1.0E-4F || m00 < 1.0E-4F)
        {
            return MIN_DOT_FALLBACK;
        }

        float halfVertical = (float) Math.atan(1.0F / m11);
        float halfHorizontal = (float) Math.atan(1.0F / m00);
        float cone = Math.max(halfVertical, halfHorizontal) * 1.05F;
        cone = Mth.clamp(cone, (float) Math.toRadians(20.0D), (float) Math.toRadians(75.0D));

        return (float) Math.cos(cone);
    }

    /**
     * 目标玩家对当前视线的强度。
     *
     * <p>锚点不是眼睛，而是<b>整具身体</b>：沿包围盒竖直方向取 5 个点（脚 → 头），
     * 再加中间高度的 4 个水平角点，取最正对视线的那一个。这样瞄脚、瞄腿、瞄胸口、
     * 瞄头都算"瞄着目标"，近距离也不会因为眼睛偏在准星上方而掉强度。</p>
     */
    private static float targetIntensity(Minecraft minecraft, Player owner)
    {
        if (owner.isInvisible() || owner.isSpectator())
        {
            return 0.0F;
        }

        AABB box = owner.getBoundingBox();
        Camera camera = minecraft.gameRenderer.getMainCamera();
        Vec3 eye = camera.position();
        double boxDistance = Math.sqrt(box.distanceToSqr(eye));

        // 相机几乎贴在模型上（甚至进入包围盒）：直接满强度，避免方向归一化抖动。
        if (boxDistance < 0.5D)
        {
            return 1.0F;
        }

        Vector3f forward = new Vector3f(0.0F, 0.0F, -1.0F).rotate(camera.rotation());
        Vec3 forwardVec = new Vec3(forward.x, forward.y, forward.z);
        double centerX = (box.minX + box.maxX) * 0.5D;
        double centerZ = (box.minZ + box.maxZ) * 0.5D;
        double midY = (box.minY + box.maxY) * 0.5D;
        double height = box.maxY - box.minY;

        double bestDot = -1.0D;
        double bestDistance = Double.MAX_VALUE;

        // 竖直 5 点：脚(10%) → 小腿(30%) → 腰(50%) → 胸(70%) → 肩/头(90%)。
        for (int i = 0; i <= 4; i++)
        {
            double[] sample = sampleAim(eye, forwardVec, centerX, box.minY + height * (0.1D + 0.2D * i), centerZ);

            if (sample[0] > bestDot)
            {
                bestDot = sample[0];
                bestDistance = sample[1];
            }
        }

        // 中间高度的四个角点：斜着瞄手臂/侧身时也能命中。
        double[][] corners = {
                {box.minX, midY, box.minZ}, {box.minX, midY, box.maxZ},
                {box.maxX, midY, box.minZ}, {box.maxX, midY, box.maxZ}
        };

        for (double[] corner : corners)
        {
            double[] sample = sampleAim(eye, forwardVec, corner[0], corner[1], corner[2]);

            if (sample[0] > bestDot)
            {
                bestDot = sample[0];
                bestDistance = sample[1];
            }
        }

        float minDot = minDotFor(minecraft);

        if (bestDot <= minDot)
        {
            return 0.0F;
        }

        double distance = Math.min(bestDistance, boxDistance);

        if (distance > MAX_DISTANCE)
        {
            return 0.0F;
        }

        float byAngle = (float) ((bestDot - minDot) / (1.0D - minDot));
        float byDistance = (float) Mth.clamp(1.0D - (distance - NEAR_DISTANCE) / (MAX_DISTANCE - NEAR_DISTANCE), 0.0D, 1.0D);

        return Mth.clamp(byAngle * byAngle * byDistance, 0.0F, 1.0F);
    }

    /** 采样点相对视线的 {点积, 距离}；点就在眼前时按正对处理。 */
    private static double[] sampleAim(Vec3 eye, Vec3 forward, double x, double y, double z)
    {
        Vec3 to = new Vec3(x, y, z).subtract(eye);
        double length = to.length();

        if (length < 0.05D)
        {
            return new double[] {1.0D, length};
        }

        return new double[] {to.scale(1.0D / length).dot(forward), length};
    }

    /** 名字是否在「干扰列表」里（忽略大小写与首尾空格）。 */
    private static boolean matches(Player player)
    {
        String name = player.getName().getString();

        for (String candidate : XTweakConfigs.Features.GLITCH_EGG_PLAYERS.getStrings())
        {
            if (candidate == null)
            {
                continue;
            }

            String trimmed = candidate.trim();

            if (!trimmed.isEmpty() && trimmed.equalsIgnoreCase(name))
            {
                return true;
            }
        }

        return false;
    }
}
