package ink.xiuming.xtweak.math;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * 可编辑的平滑曲线。节点按 x 升序保存，使用单调三次 Hermite 插值，
 * 因此拖动节点不会在节点之间产生超出范围的过冲。
 */
public final class Curve
{
    public record Point(double x, double y)
    {
        public Point clamped()
        {
            return new Point(clamp01(this.x), clamp01(this.y));
        }
    }

    private static final double EPSILON = 1.0E-6D;

    private final List<Point> points;

    public Curve(List<Point> points)
    {
        this.points = normalize(points);
    }

    /** 界面位移动画默认曲线：快速启动、尾部平缓（ease-out）。 */
    public static Curve defaultUiEase()
    {
        return new Curve(List.of(
                new Point(0.0D, 0.0D),
                new Point(0.22D, 0.62D),
                new Point(0.55D, 0.90D),
                new Point(0.85D, 0.98D),
                new Point(1.0D, 1.0D)));
    }

    public static Curve defaultWallSpeed()
    {
        return new Curve(List.of(
                new Point(0.0D, 0.0D),
                new Point(0.18D, 0.10D),
                new Point(0.50D, 0.48D),
                new Point(0.82D, 0.88D),
                new Point(1.0D, 1.0D)));
    }

    public Curve copy()
    {
        return new Curve(this.points);
    }

    public List<Point> points()
    {
        return List.copyOf(this.points);
    }

    public int size()
    {
        return this.points.size();
    }

    public double evaluate(double x)
    {
        final double t = clamp01(x);

        if (this.points.isEmpty())
        {
            return t;
        }

        if (this.points.size() == 1)
        {
            return this.points.get(0).y();
        }

        if (t <= this.points.get(0).x())
        {
            return this.points.get(0).y();
        }

        final int last = this.points.size() - 1;

        if (t >= this.points.get(last).x())
        {
            return this.points.get(last).y();
        }

        int i = 0;

        while (i < last && t > this.points.get(i + 1).x())
        {
            i++;
        }

        final Point p0 = this.points.get(i);
        final Point p1 = this.points.get(i + 1);
        final double h = Math.max(EPSILON, p1.x() - p0.x());
        final double u = (t - p0.x()) / h;

        final double m0 = tangentAt(i);
        final double m1 = tangentAt(i + 1);
        final double u2 = u * u;
        final double u3 = u2 * u;

        final double value = (2.0D * u3 - 3.0D * u2 + 1.0D) * p0.y()
                + (u3 - 2.0D * u2 + u) * h * m0
                + (-2.0D * u3 + 3.0D * u2) * p1.y()
                + (u3 - u2) * h * m1;

        return clamp01(value);
    }

    private double tangentAt(int index)
    {
        final int last = this.points.size() - 1;

        if (index == 0)
        {
            return slope(0);
        }

        if (index == last)
        {
            return slope(last - 1);
        }

        final double previous = slope(index - 1);
        final double next = slope(index);

        if (previous * next <= 0.0D)
        {
            return 0.0D;
        }

        return 2.0D * previous * next / (previous + next);
    }

    private double slope(int index)
    {
        final Point a = this.points.get(index);
        final Point b = this.points.get(index + 1);
        return (b.y() - a.y()) / Math.max(EPSILON, b.x() - a.x());
    }

    public JsonElement toJson()
    {
        final JsonObject root = new JsonObject();
        final JsonArray array = new JsonArray();

        for (final Point point : this.points)
        {
            final JsonObject entry = new JsonObject();
            entry.addProperty("x", point.x());
            entry.addProperty("y", point.y());
            array.add(entry);
        }

        root.add("points", array);
        root.addProperty("version", 1);
        return root;
    }

    public static Curve fromJson(JsonElement element, Curve fallback)
    {
        if (element == null || element.isJsonObject() == false)
        {
            return fallback;
        }

        try
        {
            final JsonArray array = element.getAsJsonObject().getAsJsonArray("points");

            if (array == null || array.size() < 2)
            {
                return fallback;
            }

            final List<Point> parsed = new ArrayList<>();

            for (final JsonElement entry : array)
            {
                if (entry.isJsonObject())
                {
                    final JsonObject object = entry.getAsJsonObject();
                    parsed.add(new Point(object.get("x").getAsDouble(), object.get("y").getAsDouble()));
                }
            }

            return parsed.size() >= 2 ? new Curve(parsed) : fallback;
        }
        catch (RuntimeException ignored)
        {
            return fallback;
        }
    }

    private static List<Point> normalize(List<Point> source)
    {
        final List<Point> out = new ArrayList<>();

        if (source != null)
        {
            for (final Point point : source)
            {
                if (point != null)
                {
                    out.add(point.clamped());
                }
            }
        }

        if (out.size() < 2)
        {
            return List.of(new Point(0.0D, 0.0D), new Point(1.0D, 1.0D));
        }

        out.sort(Comparator.comparingDouble(Point::x));
        return List.copyOf(out);
    }

    private static double clamp01(double value)
    {
        return Math.max(0.0D, Math.min(1.0D, value));
    }

    @Override
    public boolean equals(Object object)
    {
        if (this == object)
        {
            return true;
        }

        return object instanceof Curve other && this.points.equals(other.points);
    }

    @Override
    public int hashCode()
    {
        return this.points.hashCode();
    }

    @Override
    public String toString()
    {
        return "Curve" + this.points;
    }
}
