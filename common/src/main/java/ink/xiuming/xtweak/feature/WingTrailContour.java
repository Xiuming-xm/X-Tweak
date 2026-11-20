package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class WingTrailContour
{
    private static final Identifier WHITE_TEXTURE =
            Identifier.fromNamespaceAndPath("xtweak", "textures/misc/white.png");

    private static final int SUBDIVISIONS_PER_SEGMENT = 8;

    private static final double HALF_WIDTH = 0.06D;

    private static final double FADE_IN_DISTANCE = 0.5D;

    private static final Map<Integer, Snapshot> SNAPSHOTS = new ConcurrentHashMap<>();

    private WingTrailContour()
    {
    }

    public static void record(Player player, int colorRgb, int lifetimeTicks, Vec3[] left, Vec3[] right)
    {
        if (player == null || left == null || right == null
                || left.length < 3 || right.length < 3)
        {
            return;
        }

        long now = player.level().getGameTime();
        int interval = WingTrail.getSegmentIntervalTicks();
        double fromT = interval <= 1 ? 0.5D : 0.0D;

        List<Segment> fresh = new ArrayList<>(SUBDIVISIONS_PER_SEGMENT * 2);
        addCurve(fresh, left[0], left[1], left[2], now, colorRgb, fromT);
        addCurve(fresh, right[0], right[1], right[2], now, colorRgb, fromT);

        if (fresh.isEmpty())
        {
            return;
        }

        Snapshot snapshot = SNAPSHOTS.computeIfAbsent(player.getId(), id -> new Snapshot());
        snapshot.lifetimeTicks = Math.max(1, lifetimeTicks);
        snapshot.lastRecordTick = now;
        snapshot.segments.addAll(fresh);

        while (true)
        {
            Segment oldest = snapshot.segments.peekFirst();

            if (oldest == null || now - oldest.spawnTick < snapshot.lifetimeTicks)
            {
                break;
            }

            snapshot.segments.pollFirst();
        }
    }

    public static void render(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector collector)
    {
        if (SNAPSHOTS.isEmpty() || levelRenderState == null
                || levelRenderState.cameraRenderState == null)
        {
            return;
        }

        Vec3 cameraPos = levelRenderState.cameraRenderState.pos;

        if (cameraPos == null)
        {
            return;
        }

        long now = clientGameTime();

        if (now < 0L)
        {
            return;
        }

        collector.submitCustomGeometry(poseStack,
                RenderTypes.entityTranslucentEmissive(WHITE_TEXTURE),
                (pose, consumer) ->
                {
                    for (Snapshot snapshot : SNAPSHOTS.values())
                    {
                        int lifetime = snapshot.lifetimeTicks;

                        if (lifetime <= 0)
                        {
                            continue;
                        }

                        for (Segment segment : snapshot.segments)
                        {
                            int age = (int) (now - segment.spawnTick);

                            if (age < 0 || age >= lifetime)
                            {
                                continue;
                            }

                            double alpha = 1.0D - (double) age / (double) lifetime;

                            if (alpha <= 0.01D)
                            {
                                continue;
                            }

                            renderSegment(consumer, pose, segment, cameraPos, alpha);
                        }
                    }
                });
    }

    public static void clearAll()
    {
        SNAPSHOTS.clear();
    }

    public static boolean hasSnapshots()
    {
        return SNAPSHOTS.isEmpty() == false;
    }

    public static void prune(Collection<Integer> loadedPlayerIds, long now)
    {
        if (SNAPSHOTS.isEmpty())
        {
            return;
        }

        SNAPSHOTS.entrySet().removeIf(entry ->
        {
            Snapshot snapshot = entry.getValue();

            return loadedPlayerIds.contains(entry.getKey()) == false
                    || now - snapshot.lastRecordTick >= snapshot.lifetimeTicks;
        });
    }


    private static void addCurve(List<Segment> out, Vec3 p0, Vec3 p1, Vec3 p2,
                                 long spawnTick, int colorRgb, double fromT)
    {
        double clamped = Math.max(0.0D, Math.min(1.0D, fromT));
        int firstStep = (int) Math.round(clamped * SUBDIVISIONS_PER_SEGMENT);

        if (firstStep >= SUBDIVISIONS_PER_SEGMENT)
        {
            firstStep = SUBDIVISIONS_PER_SEGMENT - 1;
        }

        Vec3 prev = WingTrailParticles.quadraticBezier(p0, p1, p2,
                firstStep / (double) SUBDIVISIONS_PER_SEGMENT);

        for (int i = firstStep + 1; i <= SUBDIVISIONS_PER_SEGMENT; i++)
        {
            double t = i / (double) SUBDIVISIONS_PER_SEGMENT;
            Vec3 next = WingTrailParticles.quadraticBezier(p0, p1, p2, t);
            out.add(new Segment(prev, next, spawnTick, colorRgb));
            prev = next;
        }
    }

    private static void renderSegment(VertexConsumer consumer,
                                      PoseStack.Pose pose,
                                      Segment segment,
                                      Vec3 cameraPos,
                                      double baseAlpha)
    {
        Vec3 a = segment.a.subtract(cameraPos);
        Vec3 b = segment.b.subtract(cameraPos);
        Vec3 mid = a.add(b).scale(0.5D);

        double dist = mid.length();
        double fadeIn = 1.0D;

        if (dist < FADE_IN_DISTANCE)
        {
            fadeIn = dist <= 1.0E-5D ? 0.0D : dist / FADE_IN_DISTANCE;
        }

        double alpha = baseAlpha * fadeIn;

        if (alpha <= 0.01D)
        {
            return;
        }

        Vec3 tangent = segment.b.subtract(segment.a);
        double tangentLen = tangent.length();
        Vec3 dir = tangentLen > 1.0E-5D
                ? tangent.scale(1.0D / tangentLen)
                : new Vec3(1.0D, 0.0D, 0.0D);
        Vec3 view = dist > 1.0E-5D ? mid.scale(1.0D / dist) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 side = sideVector(dir, view);

        Vec3 a1 = a.add(side);
        Vec3 a2 = a.subtract(side);
        Vec3 b1 = b.add(side);
        Vec3 b2 = b.subtract(side);

        Vec3 crossVec = dir.cross(side);
        Vector3f normal = new Vector3f((float) crossVec.x, (float) crossVec.y, (float) crossVec.z).normalize();
        int argb = (segment.colorRgb & 0xFFFFFF) | ((int) Math.round(alpha * 255.0D) << 24);

        emit(consumer, pose, a1, argb, normal);
        emit(consumer, pose, b1, argb, normal);
        emit(consumer, pose, b2, argb, normal);
        emit(consumer, pose, a2, argb, normal);
    }

    private static Vec3 sideVector(Vec3 dir, Vec3 view)
    {
        Vec3 side = dir.cross(view);
        double len = side.length();

        if (len > 1.0E-5D)
        {
            return side.scale(HALF_WIDTH / len);
        }

        Vec3 fallback = dir.cross(new Vec3(0.0D, 1.0D, 0.0D));
        double fallbackLen = fallback.length();

        if (fallbackLen > 1.0E-5D)
        {
            return fallback.scale(HALF_WIDTH / fallbackLen);
        }

        return new Vec3(0.0D, 0.0D, HALF_WIDTH);
    }

    private static void emit(VertexConsumer consumer, PoseStack.Pose pose, Vec3 v, int argb, Vector3f normal)
    {
        consumer.addVertex(pose, (float) v.x, (float) v.y, (float) v.z)
                .setColor(argb)
                .setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, normal);
    }

    private static long clientGameTime()
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft == null ? null : minecraft.level;

        return level == null ? -1L : level.getGameTime();
    }

    private static final class Segment
    {
        private final Vec3 a;
        private final Vec3 b;
        private final long spawnTick;
        private final int colorRgb;

        private Segment(Vec3 a, Vec3 b, long spawnTick, int colorRgb)
        {
            this.a = a;
            this.b = b;
            this.spawnTick = spawnTick;
            this.colorRgb = colorRgb;
        }
    }

    private static final class Snapshot
    {
        private final Deque<Segment> segments = new ConcurrentLinkedDeque<>();

        private volatile long lastRecordTick;

        private volatile int lifetimeTicks = 100;
    }
}
