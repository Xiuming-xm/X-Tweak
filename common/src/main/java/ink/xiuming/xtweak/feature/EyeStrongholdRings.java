package ink.xiuming.xtweak.feature;

import java.util.List;

/**
 * Java 版末地要塞的环带分布数据 + 「射线 × 环带」求交（需求 #18 的数学底座）。
 *
 * <p><b>为什么会有这个类</b>：末影之眼能定位要塞，前提是要塞的世界位置服从一个
 * <b>客户端可推知的先验分布</b>。Java 版每个世界固定生成 <b>128</b> 个要塞，
 * 分布在以世界原点 {@code (0,0)}（不是出生点）为圆心的 <b>8 个环带</b>上，
 * 每环上的要塞大致等角度分散，径向距离在该环带的 {@code (内半径, 外半径)} 区间内
 * 由世界种子决定。这个分布与种子<b>无关</b>（只有环内的具体角度 / 半径与种子有关），
 * 所以纯客户端可以拿来当先验 —— 这正是「单眼只能给方向」时仍能给出一个
 * <b>有意义的坐标估计</b>的原因。</p>
 *
 * <h2>数据来源与核对</h2>
 * <p>数值沿用常见的
 * （本身注明与 Minecraft Wiki 「Java 版 1.16.2+」一致），
 * 并做了两处交叉核对：</p>
 * <ul>
 *   <li>总数 {@code 3+6+10+15+21+28+36+9 = 128}，与 Wiki 的 128 个要塞一致（数值验证已断言）；</li>
 *   <li>相邻环带的间距实测为 {@code 3071, 3072, 3072, 3072, 3072, 3072, 3072} ——
 *       除第一段差 1 格外恒为 {@code 3072}；环带宽实测
 *       {@code 1618, 1620, 1620, 1620, 1620, 1620, 1620, 1620}，即 1618~1620 之间，
 *       与 Wiki 给的「环 {@code n} 的距离区间」公式吻合。</li>
 * </ul>
 * <p>⚠️ 本文件最初的注释把这两条都写得过于整齐（「间距都等于 3072」「带宽 1618」），
 * 是随包交付的<b>独立数值验证程序</b>把公差测出来的，这里按实测值更正 ——
 * 注释里的数字应当能在真实数据上复现，否则就是过度断言。</p>
 *
 * <h2>为什么要「射线 × 环带」求交</h2>
 * <p>要塞只可能落在这些环带里，所以一条投掷射线与环带的<b>交集</b>就是要塞
 * 可能出现的整段区间。另一种路线用的是另一条等价路线
 * （沿射线以 16 格步进、枚举所有落进环带的区块），本类改用解析求交，
 * 结果更准（不受步长限制）也更快。</p>
 *
 * <p>纯算法类，<b>没有任何注入面</b>，按工程约定放在 {@code feature/} 包（不是 {@code mixin/}）。</p>
 */
public final class EyeStrongholdRings
{
    /**
     * 一个要塞环带。
     *
     * @param count   该环上的要塞总数
     * @param minDist 距世界原点的最小距离（格）
     * @param maxDist 距世界原点的最大距离（格）
     */
    public record Ring(int count, double minDist, double maxDist)
    {
        /** 环带中值半径 —— 环内径向位置由种子决定时，「最可能」的半径。 */
        public double midDist()
        {
            return (this.minDist + this.maxDist) / 2.0;
        }

        /** 环带径向半宽。 */
        public double halfWidth()
        {
            return (this.maxDist - this.minDist) / 2.0;
        }
    }

    /** 第 1 环到第 8 环（列表下标 0..7，环号 = 下标 + 1）。 */
    public static final List<Ring> RINGS = List.of(
            new Ring(3, 1239, 2857),
            new Ring(6, 4310, 5930),
            new Ring(10, 7382, 9002),
            new Ring(15, 10454, 12074),
            new Ring(21, 13526, 15146),
            new Ring(28, 16598, 18218),
            new Ring(36, 19670, 21290),
            new Ring(9, 22742, 24362));

    /** 全部 8 个环上的要塞总数：3+6+10+15+21+28+36+9 = 128。 */
    public static final int TOTAL = 128;

    /** 最外圈半径 —— 射线搜索的上界（比第 8 环外径再放一点余量）。 */
    public static final double MAX_RADIUS = 25000.0;

    /**
     * 判定「某坐标属于某个环带」的容差（格）。
     *
     * <p>要塞从入口的螺旋楼梯开始生成，<b>入口楼梯所在区块的西北角</b>才保证落在环带内，
     * 要塞主体（以及末影之眼实际指向的那个「区块中心」）可能略微越界，
     * 所以判定时放宽 64 格。该功能 {@code eye-cross} 的
     * {@code StrongholdSolver.RING_TOLERANCE} 取的就是 64。</p>
     */
    public static final double RING_TOLERANCE = 64.0;

    private EyeStrongholdRings()
    {
    }

    /**
     * 求射线 {@code O + t·d}（{@code d} 为单位向量，只取 {@code t >= 0}）上
     * <b>最先</b>进入环带的 {@code t} 区间。
     *
     * <p>环带是一个<b>圆环</b>（annulus）：射线可能先穿过外圆、再穿出内圆，
     * 于是把「在外圆内」的区间与「在内圆内」的区间做差，取更靠前的那一段。
     * 该功能 {@code eye-cross} 的 {@code forwardAnnulus} 是同一套逻辑
     * （本类照它的语义重写，去掉了它内部 {@code circleInterval} 的重复构造）。</p>
     *
     * @param ox 射线原点 X（投掷点）
     * @param oz 射线原点 Z
     * @param dx 射线方向 X（单位向量）
     * @param dz 射线方向 Z（单位向量）
     * @return {@code [tNear, tFar]}，{@code tNear >= 0}；射线前方不经过该环带返回 {@code null}
     */
    public static double[] forwardAnnulus(double ox, double oz, double dx, double dz, Ring ring)
    {
        // |O + t·d|² = o2 + 2·b·t + t²，其中 b = O·d（d 是单位向量）
        double b = ox * dx + oz * dz;
        double o2 = ox * ox + oz * oz;

        double[] outer = circleInterval(b, o2, ring.maxDist());

        if (outer == null || outer[1] < 0.0)
        {
            return null; // 外圆压根碰不到，或整段都在射线身后
        }

        double start = Math.max(0.0, outer[0]);
        double end = outer[1];
        double[] inner = circleInterval(b, o2, ring.minDist());

        if (inner == null)
        {
            // 射线不穿过内圆（在环带的「洞」之外）：环带就是一段连续区间
            return (end >= start) ? new double[] {start, end} : null;
        }

        // 穿过内圆 ⇒ 环带被切成两段，取更靠前的一段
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

    /**
     * 圆 {@code |O + t·d| = r} 与射线的交点，返回 {@code |O + t·d| <= r} 的 {@code t} 区间。
     *
     * <p>把 {@code |O + t·d|² = r²} 展开成 {@code t² + 2·b·t + (o2 - r²) = 0}，
     * 判别式 {@code disc = r² - o2 + b²}；{@code disc < 0} 表示射线与圆无交。</p>
     *
     * @return {@code [tLeft, tRight]}；无交点返回 {@code null}
     */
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

    /**
     * 求射线前方<b>最先</b>穿过的那个环带（要塞最可能在的环）。
     *
     * <p>末影之眼总是飞向<b>距投掷者最近</b>的要塞，而「最近」在射线上等价于
     * 「最先被射线穿过的环带」；这就是该功能 {@code eye-cross} 的
     * {@code estimateSingleThrow} 里的 {@code best}/{@code bestT0} 选择逻辑。</p>
     *
     * @return 命中的结果；射线前方不经过任何环带（例如站在世界外朝外扔）返回 {@code null}
     */
    public static Hit firstRingHit(double ox, double oz, double dx, double dz)
    {
        Hit forward = firstRingHit(ox, oz, dx, dz, true);

        if (forward != null)
        {
            return forward;
        }

        // 修复 ①（本轮）：方向被拟合反了（或玩家站在环带内侧朝外扔）时，
        // 眼睛仍然会飞向要塞 —— 它在射线的<b>反方向</b>延长线上。原先这里只查正向，
        // 于是「射线入库了、条数也够了、就是不出结果」。回退查一次反向即可覆盖。
        return firstRingHit(ox, oz, dx, dz, false);
    }

    /**
     * 单向版本：{@code forward=true} 查射线前方，{@code false} 查反方向。
     *
     * @return 命中的环带；该方向上不经过任何环带返回 {@code null}
     */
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

    /**
     * 一次「射线 × 环带」命中。
     *
     * @param ringIndex 环带下标（0..7，环号 = 下标 + 1）
     * @param tNear     沿射线进入该环带的距离
     * @param tFar      沿射线离开该环带的距离
     */
    public record Hit(int ringIndex, double tNear, double tFar)
    {
        /** 环号（1..8），给玩家看的那个。 */
        public int ringNumber()
        {
            return this.ringIndex + 1;
        }

        /** 该环上的要塞总数。 */
        public int ringCount()
        {
            return RINGS.get(this.ringIndex).count();
        }

        /** 命中区间中点距投掷点的距离 —— 单眼模式给出的「最可能距离」。 */
        public double midDistance()
        {
            return (this.tNear + this.tFar) / 2.0;
        }

        /** 命中区间的径向半宽。 */
        public double halfWidth()
        {
            return (this.tFar - this.tNear) / 2.0;
        }
    }

    /**
     * 判断一个距原点的半径属于哪个环带（含 {@link #RING_TOLERANCE} 容差）。
     *
     * @return 环带下标（0..7）；不在任何环带内返回 -1
     */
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

    /**
     * 一个坐标「落在环带先验里」的程度，返回 {@code 0..1}（1 = 正好在该环带中值半径上）。
     *
     * <p>用来给解算结果打分 / 交叉校验：落在环带内给高分，掉在两环之间的
     * 「空隙」里给低分。径向分布是均匀的（种子决定），所以用三角 / 梯形
     * 隶属度而不是高斯更贴近真实先验。</p>
     */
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
                // 环带内：离中值越近越高（中值 1.0，边缘 0.5）
                score = 1.0 - 0.5 * (deviation / half);
            }
            else
            {
                // 环带外：64 格容差内线性衰减到 0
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
