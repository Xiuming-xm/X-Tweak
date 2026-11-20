package ink.xiuming.xtweak.feature;

import java.util.List;

public final class EyeStrongholdRings
{
    public record Ring(int count, double minDist, double maxDist)
    {
        public double midDist()
        {
            return (this.minDist + this.maxDist) / 2.0;
        }

        public double halfWidth()
        {
            return (this.maxDist - this.minDist) / 2.0;
        }
    }

    public static final List<Ring> RINGS = List.of(
            new Ring(3, 1239, 2857),
            new Ring(6, 4310, 5930),
            new Ring(10, 7382, 9002),
            new Ring(15, 10454, 12074),
            new Ring(21, 13526, 15146),
            new Ring(28, 16598, 18218),
            new Ring(36, 19670, 21290),
            new Ring(9, 22742, 24362));

    public static final int TOTAL = 128;

    public static final double MAX_RADIUS = 25000.0;

    public static final double RING_TOLERANCE = 64.0;

    private EyeStrongholdRings()
    {
    }

    public static double[] forwardAnnulus(double ox, double oz, double dx, double dz, Ring ring)
    {
        double b = ox * dx + oz * dz;
        double o2 = ox * ox + oz * oz;

        double[] outer = circleInterval(b, o2, ring.maxDist());

        if (outer == null || outer[1] < 0.0)
        {
            return null;
        }

        double start = Math.max(0.0, outer[0]);
        double end = outer[1];
        double[] inner = circleInterval(b, o2, ring.minDist());

        if (inner == null)
        {
            return (end >= start) ? new double[] {start, end} : null;
        }

        double a0 = start;
        double a1 = Math.min(end, inner[0]);
        double b0 = Math.max(0.0, inner[1]);
        double b1 = end;
        boolean hasA = a1 >= a0;
        boolean hasB = b1 >= b0;

        if (hasA && hasB)
        {
            return (a0 <= b0) ? new double[] {a0, a1} : new double[] {b0, b1};
        }

        if (hasA)
        {
            return new double[] {a0, a1};
        }

        if (hasB)
        {
            return new double[] {b0, b1};
        }

        return null;
    }

    private static double[] circleInterval(double b, double o2, double r)
    {
        double disc = r * r - o2 + b * b;

        if (disc < 0.0)
        {
            return null;
        }

        double s = Math.sqrt(disc);
        return new double[] {-b - s, -b + s};
    }

    public static Hit firstRingHit(double ox, double oz, double dx, double dz)
    {
        Hit forward = firstRingHit(ox, oz, dx, dz, true);

        if (forward != null)
        {
            return forward;
        }

        return firstRingHit(ox, oz, dx, dz, false);
    }

    public static Hit firstRingHit(double ox, double oz, double dx, double dz, boolean forward)
    {
        Hit best = null;
        double sign = forward ? 1.0 : -1.0;

        for (int i = 0; i < RINGS.size(); i++)
        {
            double[] interval = forwardAnnulus(ox, oz, dx * sign, dz * sign, RINGS.get(i));

            if (interval == null)
            {
                continue;
            }

            if (best == null || interval[0] < best.tNear())
            {
                best = new Hit(i, interval[0], interval[1]);
            }
        }

        return best;
    }

    public record Hit(int ringIndex, double tNear, double tFar)
    {
        public int ringNumber()
        {
            return this.ringIndex + 1;
        }

        public int ringCount()
        {
            return RINGS.get(this.ringIndex).count();
        }

        public double midDistance()
        {
            return (this.tNear + this.tFar) / 2.0;
        }

        public double halfWidth()
        {
            return (this.tFar - this.tNear) / 2.0;
        }
    }

    public static int ringIndexOfRadius(double radius)
    {
        for (int i = 0; i < RINGS.size(); i++)
        {
            Ring ring = RINGS.get(i);

            if (radius >= ring.minDist() - RING_TOLERANCE && radius <= ring.maxDist() + RING_TOLERANCE)
            {
                return i;
            }
        }

        return -1;
    }

    public static double ringMembership(double radius)
    {
        double best = 0.0;

        for (Ring ring : RINGS)
        {
            double mid = ring.midDist();
            double half = ring.halfWidth();
            double deviation = Math.abs(radius - mid);
            double score;

            if (deviation <= half)
            {
                score = 1.0 - 0.5 * (deviation / half);
            }
            else
            {
                double outside = deviation - half;

                if (outside > RING_TOLERANCE)
                {
                    continue;
                }

                score = 0.5 * (1.0 - outside / RING_TOLERANCE);
            }

            if (score > best)
            {
                best = score;
            }
        }

        return best;
    }
}
