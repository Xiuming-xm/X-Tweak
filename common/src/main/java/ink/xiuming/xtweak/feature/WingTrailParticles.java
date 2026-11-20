package ink.xiuming.xtweak.feature;

import net.minecraft.core.particles.TrailParticleOption;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class WingTrailParticles
{
    private static final Vec3 FALLBACK_PERPENDICULAR = new Vec3(1.0, 0.0, 0.0);

    private static final double MIN_VELOCITY_FOR_PERPENDICULAR = 0.01;

    private static final int MIN_SEGMENTS = 2;

    private static final double RAINBOW_BASE_PERIOD_TICKS = 200.0;

    private WingTrailParticles()
    {
    }

    public static void spawnTrail(
            Level level, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 velocity,
            double width, int budget, double spreadRadius,
            int color, int lifetimeTicks, RandomSource random)
    {
        int rgb = color & 0xFFFFFF;
        Vec3 perpendicular = perpendicularOf(velocity);

        int flanks = (int) Math.round(Math.max(0.0, width));
        int curves = flanks * 2 + 1;

        int count = Math.max(MIN_SEGMENTS, Math.max(MIN_SEGMENTS, budget) / curves);

        for (int flank = -flanks; flank <= flanks; flank++)
        {
            Vec3 laneOffset = perpendicular.scale(flank);

            for (int i = 0; i < count; i++)
            {
                double t = (double) i / (double) count;
                Vec3 onCurve = quadraticBezier(p0, p1, p2, t);
                Vec3 spawnPos = onCurve.add(laneOffset);

                Vec3 target = spreadRadius > 0.0
                        ? spawnPos.add(randomOffset(random, spreadRadius))
                        : spawnPos;

                level.addParticle(
                        new TrailParticleOption(target, rgb, lifetimeTicks),
                        spawnPos.x, spawnPos.y, spawnPos.z,
                        0.0, 0.0, 0.0);
            }
        }
    }

    public static Vec3 quadraticBezier(Vec3 p0, Vec3 p1, Vec3 p2, double t)
    {
        double u = 1.0 - t;
        double w0 = u * u;
        double w1 = 2.0 * u * t;
        double w2 = t * t;

        return new Vec3(
                w0 * p0.x + w1 * p1.x + w2 * p2.x,
                w0 * p0.y + w1 * p1.y + w2 * p2.y,
                w0 * p0.z + w1 * p1.z + w2 * p2.z);
    }


    public static double sideSign(int lane)
    {
        return lane == 1 ? -1.0 : 1.0;
    }

    public static Vec3 bodyRight(float yawDegrees)
    {
        double radians = Math.toRadians(yawDegrees);
        return new Vec3(-Math.cos(radians), 0.0, -Math.sin(radians));
    }

    public static Vec3 sideOffsetForLane(float yawDegrees, double spacing, double heightOffset, int lane)
    {
        Vec3 lateral = bodyRight(yawDegrees).scale(-sideSign(lane) * spacing);
        double vertical = WingTrail.WING_VERTICAL_OFFSET + heightOffset;

        return lateral
                .add(0.0, vertical, 0.0)
                .add(backward(yawDegrees).scale(WingTrail.WING_DEPTH_OFFSET));
    }

    public static Vec3 backward(float yawDegrees)
    {
        double radians = Math.toRadians(yawDegrees);
        return new Vec3(Math.sin(radians), 0.0, -Math.cos(radians));
    }

    public static Vec3[] laneOffsets(Player player)
    {
        return laneOffsets(player.getYRot(), WingTrail.getSideOffset(), WingTrail.getHeightOffset());
    }

    public static Vec3[] laneOffsets(float yawDegrees, double spacing, double heightOffset)
    {
        Vec3[] offsets = new Vec3[WingTrail.LANE_COUNT];

        for (int lane = 0; lane < offsets.length; lane++)
        {
            offsets[lane] = sideOffsetForLane(yawDegrees, spacing, heightOffset, lane);
        }

        return offsets;
    }


    public static Vec3 perpendicularOf(Vec3 velocity)
    {
        Vec3 perpendicular = velocity.cross(new Vec3(0.0, 1.0, 0.0));

        if (perpendicular.length() < MIN_VELOCITY_FOR_PERPENDICULAR)
        {
            return FALLBACK_PERPENDICULAR;
        }

        return perpendicular.normalize();
    }

    public static Vec3 randomOffset(RandomSource random, double radius)
    {
        float angle = random.nextFloat() * (float) Math.PI * 2.0F;
        float pitch = (random.nextFloat() - 0.5F) * (float) Math.PI;
        double cosPitch = Math.cos(pitch);

        return new Vec3(
                Math.cos(angle) * cosPitch * radius,
                Math.sin(pitch) * radius,
                Math.sin(angle) * cosPitch * radius);
    }

    public static int brighten(int rgb)
    {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        r = Math.min(255, r + (255 - r) * 2 / 5);
        g = Math.min(255, g + (255 - g) * 2 / 5);
        b = Math.min(255, b + (255 - b) * 2 / 5);

        return (r << 16) | (g << 8) | b;
    }

    public static int rainbowRgb(double hue, double saturation, double value)
    {
        double h = hue - Math.floor(hue);
        double s = clamp01(saturation);
        double v = clamp01(value);

        double sector = h * 6.0;
        int index = (int) Math.floor(sector);
        double fraction = sector - index;

        double p = v * (1.0 - s);
        double q = v * (1.0 - s * fraction);
        double t = v * (1.0 - s * (1.0 - fraction));

        double r;
        double g;
        double b;

        switch (index % 6)
        {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }

        return (toByte(r) << 16) | (toByte(g) << 8) | toByte(b);
    }

    public static double rainbowHue(long ticks, Vec3 velocity)
    {
        double speed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        double speedFactor = Math.min(2.0, 0.5 + speed);
        double periodTicks = RAINBOW_BASE_PERIOD_TICKS / speedFactor;

        return (ticks % (long) Math.max(1.0, periodTicks)) / periodTicks;
    }

    private static int toByte(double channel)
    {
        return (int) Math.round(clamp01(channel) * 255.0);
    }

    private static double clamp01(double value)
    {
        if (value < 0.0)
        {
            return 0.0;
        }

        if (value > 1.0)
        {
            return 1.0;
        }

        return value;
    }
}
