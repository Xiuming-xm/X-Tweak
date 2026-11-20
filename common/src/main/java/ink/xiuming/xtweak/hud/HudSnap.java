package ink.xiuming.xtweak.hud;

import java.util.ArrayList;
import java.util.List;

public final class HudSnap
{
    public static final double THRESHOLD = 6.0;

    public record Axis(double delta, double guide)
    {
        public boolean hit()
        {
            return Double.isNaN(this.guide) == false;
        }

        public static Axis none()
        {
            return new Axis(0.0, Double.NaN);
        }
    }

    private HudSnap()
    {
    }

    public static Axis snapMoveX(HudRect moving, List<HudRect> targets, int screenWidth)
    {
        return snap(moving.x(), moving.centerX(), moving.right(), xCandidates(targets, screenWidth));
    }

    public static Axis snapMoveY(HudRect moving, List<HudRect> targets, int screenHeight)
    {
        return snap(moving.y(), moving.centerY(), moving.bottom(), yCandidates(targets, screenHeight));
    }

    public static Axis snapEdge(double edgeValue, List<HudRect> targets,
            boolean horizontal, int screenSize)
    {
        List<Double> candidates = horizontal
                ? xCandidates(targets, screenSize) : yCandidates(targets, screenSize);
        Axis best = Axis.none();
        double bestAbs = THRESHOLD + 1.0E-6;

        for (double candidate : candidates)
        {
            double delta = candidate - edgeValue;

            if (Math.abs(delta) < bestAbs)
            {
                bestAbs = Math.abs(delta);
                best = new Axis(delta, candidate);
            }
        }

        return best;
    }

    public static List<Double> xCandidates(List<HudRect> targets, int screenWidth)
    {
        List<Double> values = new ArrayList<>();

        for (HudRect rect : targets)
        {
            values.add(rect.x());
            values.add(rect.centerX());
            values.add(rect.right());
        }

        values.add(screenWidth / 2.0);
        values.add(0.0);
        values.add((double) screenWidth);

        return values;
    }

    public static List<Double> yCandidates(List<HudRect> targets, int screenHeight)
    {
        List<Double> values = new ArrayList<>();

        for (HudRect rect : targets)
        {
            values.add(rect.y());
            values.add(rect.centerY());
            values.add(rect.bottom());
        }

        values.add(screenHeight / 2.0);
        values.add(0.0);
        values.add((double) screenHeight);

        return values;
    }

    private static Axis snap(double a, double b, double c, List<Double> candidates)
    {
        Axis best = Axis.none();
        double bestAbs = THRESHOLD + 1.0E-6;

        for (double moving : new double[] { a, b, c })
        {
            for (double candidate : candidates)
            {
                double delta = candidate - moving;

                if (Math.abs(delta) < bestAbs)
                {
                    bestAbs = Math.abs(delta);
                    best = new Axis(delta, candidate);
                }
            }
        }

        return best;
    }
}
