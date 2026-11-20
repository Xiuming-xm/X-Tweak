package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.List;

public final class EyeStrongholdSolver
{
    public static final double MIN_ANGLE_DEG = 0.1;

    public static final double MIN_SINGULAR_RATIO =
            Math.pow(Math.sin(Math.toRadians(MIN_ANGLE_DEG)) / 2.0, 2.0);

    private static final double DIRECTION_DEDUP_SIN = Math.sin(Math.toRadians(0.05));

    private static final int MAX_SELECT_CANDIDATES = 12;

    public static final double MIN_STEP = 0.05;

    public static final double BASE_ANGLE_ERROR_RAD = Math.toRadians(1.0);

    public static final double HINT_OFFSET = 12.0;

    public static final double HINT_HEIGHT = 8.0;

    private static final double SINGLE_RAY_STEP = 4.0;

    private static final double MIN_SPAN = 1.0;

    private EyeStrongholdSolver()
    {
    }


    public record Ray(double originX, double originZ, double dirX, double dirZ, int samples, double span)
    {
        public boolean isValid()
        {
            return Double.isFinite(this.originX) && Double.isFinite(this.originZ)
                    && Double.isFinite(this.dirX) && Double.isFinite(this.dirZ)
                    && Math.hypot(this.dirX, this.dirZ) > 1.0E-6;
        }

        public double bearingTo(double x, double z)
        {
            double vx = x - this.originX;
            double vz = z - this.originZ;
            double len = Math.hypot(vx, vz);

            if (len < 1.0E-9)
            {
                return 0.0;
            }

            double cross = this.dirX * (vz / len) - this.dirZ * (vx / len);
            double dot = this.dirX * (vx / len) + this.dirZ * (vz / len);
            return Math.atan2(cross, dot);
        }
    }

    public record Solved(double x, double z, int rayCount, double rmsError, double maxError,
            double errorRadius, double angularUncertainty)
    {
        public double radiusFromOrigin()
        {
            return Math.hypot(this.x, this.z);
        }

        public int ringNumber()
        {
            int index = EyeStrongholdRings.ringIndexOfRadius(this.radiusFromOrigin());
            return index < 0 ? 0 : index + 1;
        }

        public double ringMembership()
        {
            return EyeStrongholdRings.ringMembership(this.radiusFromOrigin());
        }
    }

    public record CrossCheck(Solved single, Solved pair, Solved triple, double maxSpread, boolean consistent,
            String note)
    {
        public int solvedCount()
        {
            int n = 0;
            if (this.single != null) n++;
            if (this.pair != null) n++;
            if (this.triple != null) n++;
            return n;
        }
    }

    public record Spreads(double singleToPair, double singleToTriple, double pairToTriple, double max)
    {
    }


    public static Ray fitRay(double[] xs, double[] zs)
    {
        if (xs == null || zs == null || xs.length != zs.length || xs.length < 2)
        {
            return null;
        }

        int n = xs.length;
        double cx = 0.0;
        double cz = 0.0;

        for (int i = 0; i < n; i++)
        {
            if (Double.isFinite(xs[i]) == false || Double.isFinite(zs[i]) == false)
            {
                return null;
            }

            cx += xs[i];
            cz += zs[i];
        }

        cx /= n;
        cz /= n;
        double sxx = 0.0;
        double sxz = 0.0;
        double szz = 0.0;

        for (int i = 0; i < n; i++)
        {
            double dx = xs[i] - cx;
            double dz = zs[i] - cz;
            sxx += dx * dx;
            sxz += dx * dz;
            szz += dz * dz;
        }

        double mean = (sxx + szz) / 2.0;
        double det = sxx * szz - sxz * sxz;
        double radius = Math.sqrt(Math.max(0.0, mean * mean - det));
        double lambda = mean + radius;

        double dx;
        double dz;

        if (Math.abs(sxz) > 1.0E-9)
        {
            dx = sxz;
            dz = lambda - sxx;
        }
        else if (sxx >= szz)
        {
            dx = 1.0;
            dz = 0.0;
        }
        else
        {
            dx = 0.0;
            dz = 1.0;
        }

        double len = Math.hypot(dx, dz);

        if (len < 1.0E-9)
        {
            return null;
        }

        dx /= len;
        dz /= len;

        double travelX = xs[n - 1] - xs[0];
        double travelZ = zs[n - 1] - zs[0];
        double span = Math.hypot(travelX, travelZ);

        if (span < MIN_SPAN)
        {
            return null;
        }

        if (dx * travelX + dz * travelZ < 0.0)
        {
            dx = -dx;
            dz = -dz;
        }

        double perpendicularRms = 0.0;

        for (int i = 0; i < n; i++)
        {
            double vx = xs[i] - cx;
            double vz = zs[i] - cz;
            double along = vx * dx + vz * dz;
            double perpX = vx - along * dx;
            double perpZ = vz - along * dz;
            perpendicularRms += perpX * perpX + perpZ * perpZ;
        }

        perpendicularRms = Math.sqrt(perpendicularRms / n);

        return new Ray(xs[0], zs[0], dx, dz, n, span);
    }

    public static double angularUncertainty(Ray ray, double perpendicularRms)
    {
        double fromResidual = (ray != null && ray.span() > 1.0E-6)
                ? Math.atan(perpendicularRms / ray.span())
                : 0.0;
        return Math.max(BASE_ANGLE_ERROR_RAD, fromResidual);
    }


    public static Solved intersect(List<Ray> rays, double playerX, double playerZ)
    {
        if (rays == null || rays.size() < 2)
        {
            return null;
        }

        List<Ray> valid = new ArrayList<>(rays.size());

        for (Ray ray : rays)
        {
            if (ray != null && ray.isValid())
            {
                valid.add(ray);
            }
        }

        if (valid.size() < 2)
        {
            return null;
        }

        double worstAngular = 0.0;
        double a00 = 0.0;
        double a01 = 0.0;
        double a11 = 0.0;
        double b0 = 0.0;
        double b1 = 0.0;

        for (Ray ray : valid)
        {
            double nxx = 1.0 - ray.dirX() * ray.dirX();
            double nzz = 1.0 - ray.dirZ() * ray.dirZ();
            double nxz = -ray.dirX() * ray.dirZ();
            a00 += nxx;
            a01 += nxz;
            a11 += nzz;
            b0 += nxx * ray.originX() + nxz * ray.originZ();
            b1 += nxz * ray.originX() + nzz * ray.originZ();
        }

        double det = a00 * a11 - a01 * a01;
        double trace = a00 + a11;

        double disc = Math.max(0.0, trace * trace - 4.0 * det);
        double root = Math.sqrt(disc);
        double lambdaMax = (trace + root) / 2.0;
        double lambdaMin = (trace - root) / 2.0;

        if (lambdaMax <= 0.0 || lambdaMin / lambdaMax < MIN_SINGULAR_RATIO)
        {
            return null;
        }

        double qx = (b0 * a11 - b1 * a01) / det;
        double qz = (a00 * b1 - a01 * b0) / det;

        if (Double.isFinite(qx) == false || Double.isFinite(qz) == false)
        {
            return null;
        }

        double sumSq = 0.0;
        double max = 0.0;

        for (Ray ray : valid)
        {
            double dist = perpendicularDistance(ray, qx, qz);
            sumSq += dist * dist;
            max = Math.max(max, dist);
            worstAngular = Math.max(worstAngular, angularFromRay(ray, qx, qz));
        }

        double rms = Math.sqrt(sumSq / valid.size());
        double errorRadius = confidenceRadius(a00, a01, a11, det, sumSq, valid.size(), rms);

        return new Solved(qx, qz, valid.size(), rms, max, errorRadius, worstAngular);
    }

    public static double perpendicularDistance(Ray ray, double x, double z)
    {
        double vx = x - ray.originX();
        double vz = z - ray.originZ();
        double along = vx * ray.dirX() + vz * ray.dirZ();
        return Math.hypot(vx - along * ray.dirX(), vz - along * ray.dirZ());
    }

    private static double angularFromRay(Ray ray, double x, double z)
    {
        double distance = Math.hypot(x - ray.originX(), z - ray.originZ());

        if (distance < 1.0E-6)
        {
            return 0.0;
        }

        return Math.asin(Math.min(1.0, perpendicularDistance(ray, x, z) / distance));
    }

    public static double sinAngle(Ray a, Ray b)
    {
        return Math.abs(a.dirX() * b.dirZ() - a.dirZ() * b.dirX());
    }

    public static boolean isUsableDirection(double dirX, double dirZ, double travelX, double travelZ)
    {
        if (Double.isFinite(dirX) == false || Double.isFinite(dirZ) == false)
        {
            return false;
        }

        double length = Math.hypot(dirX, dirZ);
        double travelLength = Math.hypot(travelX, travelZ);

        if (length < 1.0E-6 || travelLength < 1.0E-6)
        {
            return false;
        }

        double dot = (dirX / length) * (travelX / travelLength)
                + (dirZ / length) * (travelZ / travelLength);

        return dot >= 0.707;
    }

    private static double confidenceRadius(double a00, double a01, double a11, double det,
            double sumSq, int rayCount, double rms)
    {
        double sigmaSq = (rayCount > 1) ? (sumSq / (rayCount - 1)) : sumSq;
        double invTrace = (a11 + a00) / det;
        double invDet = (a11 * a00 - a01 * a01) / (det * det);
        double disc = Math.max(0.0, invTrace * invTrace - 4.0 * invDet);
        double lambdaMax = sigmaSq * (invTrace + Math.sqrt(disc)) / 2.0;
        double half = 2.4477 * Math.sqrt(Math.max(0.0, lambdaMax));
        return Math.max(0.5, Math.max(half, rms));
    }


    public record SingleRayEstimate(double x, double z, int ringIndex, double tEstimate,
            double tNear, double tFar, double errorRadius, double lateralError)
    {
        public int ringNumber()
        {
            return this.ringIndex + 1;
        }

        public int ringCount()
        {
            return EyeStrongholdRings.RINGS.get(this.ringIndex).count();
        }

        public double radiusFromOrigin()
        {
            return Math.hypot(this.x, this.z);
        }
    }

    public static SingleRayEstimate estimateSingleRay(Ray ray, double angularError)
    {
        if (ray == null || ray.isValid() == false)
        {
            return null;
        }

        EyeStrongholdRings.Hit hit = EyeStrongholdRings.firstRingHit(ray.originX(), ray.originZ(),
                ray.dirX(), ray.dirZ());

        if (hit == null)
        {
            return null;
        }

        double bestT = hit.midDistance();
        double bestScore = Double.NEGATIVE_INFINITY;

        for (double t = Math.max(1.0, hit.tNear()); t <= hit.tFar() + 1.0E-6; t += SINGLE_RAY_STEP)
        {
            double px = ray.originX() + t * ray.dirX();
            double pz = ray.originZ() + t * ray.dirZ();
            double radius = Math.hypot(px, pz);

            double ringScore = EyeStrongholdRings.ringMembership(radius);

            if (ringScore > bestScore)
            {
                bestScore = ringScore;
                bestT = t;
            }
        }

        double ex = ray.originX() + bestT * ray.dirX();
        double ez = ray.originZ() + bestT * ray.dirZ();
        double lateral = bestT * Math.tan(Math.max(BASE_ANGLE_ERROR_RAD, angularError));
        double halfWidth = hit.halfWidth();
        double errorRadius = Math.hypot(halfWidth, lateral);

        return new SingleRayEstimate(ex, ez, hit.ringIndex(), bestT,
                hit.tNear(), hit.tFar(), errorRadius, lateral);
    }

    public static Solved asSolved(SingleRayEstimate estimate)
    {
        if (estimate == null)
        {
            return null;
        }

        return new Solved(estimate.x(), estimate.z(), 1, 0.0, 0.0,
                estimate.errorRadius(), BASE_ANGLE_ERROR_RAD);
    }


    public static Solved solveForMode(int modeOrdinal, List<Ray> rays, double playerX, double playerZ)
    {
        List<Ray> valid = validRays(rays);

        if (valid.isEmpty())
        {
            return null;
        }

        return switch (modeOrdinal)
        {
            case 0 -> asSolved(estimateSingleRay(valid.get(0), BASE_ANGLE_ERROR_RAD));
            case 1 -> intersect(selectBest(valid, 2), playerX, playerZ);
            case 2 -> intersect(selectBest(valid, 3), playerX, playerZ);
            default -> null;
        };
    }

    public static List<Ray> selectBest(List<Ray> valid, int wanted)
    {
        if (valid == null || valid.size() <= wanted)
        {
            return valid;
        }

        if (wanted < 2 || wanted > 3)
        {
            return valid;
        }

        List<Ray> candidates = dedupeDirections(valid);

        candidates = capCandidates(candidates, MAX_SELECT_CANDIDATES);

        if (candidates.size() <= wanted)
        {
            return candidates;
        }

        List<Ray> best = null;
        double bestScore = -1.0;

        if (wanted == 2)
        {
            for (int i = 0; i < candidates.size(); i++)
            {
                for (int j = i + 1; j < candidates.size(); j++)
                {
                    double score = sinAngle(candidates.get(i), candidates.get(j));

                    if (score > bestScore)
                    {
                        bestScore = score;
                        best = List.of(candidates.get(i), candidates.get(j));
                    }
                }
            }
        }
        else
        {
            for (int i = 0; i < candidates.size(); i++)
            {
                for (int j = i + 1; j < candidates.size(); j++)
                {
                    for (int k = j + 1; k < candidates.size(); k++)
                    {
                        double score = Math.min(sinAngle(candidates.get(i), candidates.get(j)),
                                Math.min(sinAngle(candidates.get(i), candidates.get(k)),
                                        sinAngle(candidates.get(j), candidates.get(k))));

                        if (score > bestScore)
                        {
                            bestScore = score;
                            best = List.of(candidates.get(i), candidates.get(j), candidates.get(k));
                        }
                    }
                }
            }
        }

        return (best != null) ? best : candidates;
    }

    private static List<Ray> dedupeDirections(List<Ray> rays)
    {
        List<Ray> kept = new ArrayList<>(rays.size());

        for (Ray ray : rays)
        {
            boolean duplicate = false;

            for (Ray other : kept)
            {
                if (sinAngle(ray, other) < DIRECTION_DEDUP_SIN)
                {
                    duplicate = true;
                    break;
                }
            }

            if (duplicate == false)
            {
                kept.add(ray);
            }
        }

        return kept;
    }

    private static List<Ray> capCandidates(List<Ray> rays, int cap)
    {
        if (rays.size() <= cap)
        {
            return rays;
        }

        int seedA = 0;
        int seedB = 1;
        double bestPair = -1.0;

        for (int i = 0; i < rays.size(); i++)
        {
            for (int j = i + 1; j < rays.size(); j++)
            {
                double score = sinAngle(rays.get(i), rays.get(j));

                if (score > bestPair)
                {
                    bestPair = score;
                    seedA = i;
                    seedB = j;
                }
            }
        }

        List<Integer> chosen = new ArrayList<>(cap);
        chosen.add(seedA);
        chosen.add(seedB);

        while (chosen.size() < cap)
        {
            int next = -1;
            double nextScore = -1.0;

            for (int i = 0; i < rays.size(); i++)
            {
                if (chosen.contains(i))
                {
                    continue;
                }

                double minScore = Double.MAX_VALUE;

                for (int index : chosen)
                {
                    minScore = Math.min(minScore, sinAngle(rays.get(i), rays.get(index)));
                }

                if (minScore > nextScore)
                {
                    nextScore = minScore;
                    next = i;
                }
            }

            if (next < 0)
            {
                break;
            }

            chosen.add(next);
        }

        List<Ray> out = new ArrayList<>(chosen.size());

        for (int index : chosen)
        {
            out.add(rays.get(index));
        }

        return out;
    }

    public static int requiredRays(int modeOrdinal)
    {
        return switch (modeOrdinal)
        {
            case 0 -> 1;
            case 1 -> 2;
            case 2 -> 3;
            default -> 0;
        };
    }

    public enum Failure
    {
        NEED_RAYS("needMore"),

        BASELINE_TOO_SMALL("baselineTooSmall"),

        DIRECTION_UNRELIABLE("directionUnreliable");

        private final String key;

        Failure(String key)
        {
            this.key = key;
        }

        public String keySuffix()
        {
            return this.key;
        }
    }

    public record Outcome(Solved solved, Failure failure)
    {
        public boolean hasSolution()
        {
            return this.solved != null;
        }
    }

    public static Outcome solveForModeOutcome(int modeOrdinal, List<Ray> rays,
            double playerX, double playerZ)
    {
        List<Ray> valid = validRays(rays);

        if (valid.size() < requiredRays(modeOrdinal) || valid.isEmpty())
        {
            return new Outcome(null, Failure.NEED_RAYS);
        }

        if (modeOrdinal == 0)
        {
            Solved single = asSolved(estimateSingleRay(valid.get(0), BASE_ANGLE_ERROR_RAD));

            return new Outcome(single, single == null ? Failure.NEED_RAYS : null);
        }

        int wanted = (modeOrdinal == 1) ? 2 : 3;
        List<Ray> selected = selectBest(valid, wanted);

        if (selected.size() < wanted)
        {
            return new Outcome(null, Failure.NEED_RAYS);
        }

        Solved solved = intersect(selected, playerX, playerZ);

        if (solved != null)
        {
            return new Outcome(solved, null);
        }

        return new Outcome(null, Failure.BASELINE_TOO_SMALL);
    }

    public static List<Ray> validRays(List<Ray> rays)
    {
        List<Ray> valid = new ArrayList<>();

        if (rays == null)
        {
            return valid;
        }

        for (Ray ray : rays)
        {
            if (ray != null && ray.isValid())
            {
                valid.add(ray);
            }
        }

        return valid;
    }

    public static CrossCheck crossCheck(List<Ray> rays, double playerX, double playerZ, double tolerance)
    {
        if (rays == null || rays.isEmpty())
        {
            return null;
        }

        List<Ray> valid = validRays(rays);

        if (valid.isEmpty())
        {
            return null;
        }

        Solved single = asSolved(estimateSingleRay(valid.get(0), BASE_ANGLE_ERROR_RAD));
        Solved pair = (valid.size() >= 2) ? intersect(valid.subList(0, 2), playerX, playerZ) : null;
        Solved triple = (valid.size() >= 3) ? intersect(valid.subList(0, 3), playerX, playerZ) : null;

        Spreads spreads = spreads(single, pair, triple);
        boolean consistent = spreads != null && spreads.max() >= 0.0 && spreads.max() <= tolerance;

        return new CrossCheck(single, pair, triple, spreads == null ? -1.0 : spreads.max(), consistent,
                describe(single, pair, triple, valid.size()));
    }

    public static Spreads spreads(Solved single, Solved pair, Solved triple)
    {
        if (single == null && pair == null && triple == null)
        {
            return null;
        }

        double sp = distance(single, pair);
        double st = distance(single, triple);
        double pt = distance(pair, triple);
        double max = Math.max(sp, Math.max(st, pt));

        return new Spreads(sp, st, pt, max);
    }

    private static double distance(Solved a, Solved b)
    {
        if (a == null || b == null)
        {
            return -1.0;
        }

        return Math.hypot(a.x() - b.x(), a.z() - b.z());
    }

    private static String describe(Solved single, Solved pair, Solved triple, int rayCount)
    {
        StringBuilder builder = new StringBuilder();
        builder.append("rays=").append(rayCount);

        if (single != null)
        {
            builder.append(" | ring=").append(single.ringNumber())
                    .append(" membership=").append(String.format("%.2f", single.ringMembership()));
        }

        if (pair == null && triple == null)
        {
            builder.append(" | need more throws for intersect");
        }

        return builder.toString();
    }

    public static String singleRayLimitation()
    {
        return "one ray = one linear equation, two unknowns (x, z): no unique solution without a prior";
    }
}
