package ink.xiuming.xtweak.hud;

import java.util.ArrayList;
import java.util.List;

/**
 * 拖动 / 缩放时的吸附计算。
 *
 * <p>候选值有三类，全部一视同仁：</p>
 * <ul>
 *   <li>其它组件的左 / 中 / 右、上 / 中 / 下；</li>
 *   <li>屏幕的竖向中线、横向中线；</li>
 *   <li>屏幕四边（贴边）。</li>
 * </ul>
 *
 * <p>「组件对齐任意一条边」和「组件边缘贴中线」在实现上是同一件事：
 * 把移动元素的三条参考线（左中右）与候选值逐对求差，取绝对值最小且小于阈值的那一对。</p>
 */
public final class HudSnap
{
    /** 吸附阈值（GUI 像素）。 */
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

    /**
     * 拖动的吸附：给定期望矩形，返回需要追加的位移。
     */
    public static Axis snapMoveX(HudRect moving, List<HudRect> targets, int screenWidth)
    {
        return snap(moving.x(), moving.centerX(), moving.right(), xCandidates(targets, screenWidth));
    }

    public static Axis snapMoveY(HudRect moving, List<HudRect> targets, int screenHeight)
    {
        return snap(moving.y(), moving.centerY(), moving.bottom(), yCandidates(targets, screenHeight));
    }

    /**
     * 缩放的吸附：只吸附正在被拖动的那条边。
     *
     * @param edge 0 = 左/上边，1 = 中，2 = 右/下边（目前只传 0 或 2）
     */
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

        // 屏幕中线 + 左右边缘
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
