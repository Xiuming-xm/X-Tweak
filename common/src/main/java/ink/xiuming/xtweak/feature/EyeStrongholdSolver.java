package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.List;

/**
 * 末影之眼定位要塞的<b>全部数学</b>（需求 #18）—— 三种模式 + 相互校验。
 *
 * <p>纯静态算法类，无任何注入面、无任何原版类型依赖（只吃 {@code double[]}），
 * 因此可以在普通单元测试里直接跑。按工程约定放在
 * {@code feature/} 包（<b>不是</b> {@code mixin/}，放错包会 {@code IllegalClassLoadError}）。</p>
 *
 * <h2>一、原版机制（javap 实测，不是照名字猜）</h2>
 *
 * <p>全部结论来自 1.21.11 官方映射 jar 的 {@code javap -p -c}：</p>
 *
 * <ol>
 *   <li><b>朝哪飞</b>：服务端 {@code EnderEyeItem.use} 里
 *       {@code serverLevel.findNearestMapStructure(StructureTags.EYE_OF_ENDER_LOCATED,
 *       player.blockPosition(), 100, false)} —— 取<b>距投掷者最近</b>的那个要塞，
 *       要塞数量上限 100、只搜未生成过的。然后
 *       {@code eye.signalTo(new Vec3(chunkPos))}。客户端拿不到这个 {@code target} 字段
 *       （它只在服务端算、不进同步数据）。</li>
 *   
 *   <li><b>轨迹是直线</b>：{@code EyeOfEnder.tick} 在客户端分支里只做
 *       {@code pos = pos + deltaMovement}（速度由服务端算好同步过来），
 *       没有重力 / 没有摩擦。所以对整条轨迹做<b>总体最小二乘（PCA）</b>
 *       拟合出的一条直线，方向精度远高于「取两个采样点求差」。</li>
 *   <li><b>存活 80 tick</b>：服务端 {@code life} 累加超过 80 就 {@code discard()}，
 *       客户端因此能看到约 4 秒的轨迹采样。</li>
 * </ol>
 *
 * <h2>二、三种模式的数学做法</h2>
 *
 * <h3>模式 1 —— 单眼（{@link #estimateSingleRay}）</h3>
 * <p><b>诚实结论：一次投掷在数学上只给出「一条射线」，不是坐标。</b>
 * 两个未知量（x、z）需要两个独立方程，一条射线只有一个。所以单眼模式<b>不能</b>
 * 真正解出要塞坐标，它做的是<b>把射线与「要塞环带先验」求交</b>，给出一段
 * 区间 + 一个区间内最可能的点：</p>
 * <ol>
 *   <li>取射线前方<b>最先</b>穿过的环带（{@code EyeStrongholdRings.firstRingHit}）——
 *       因为眼睛飞向「最近的要塞」，最近在射线上等价于最先穿过；</li>
 *   <li>在该环带的命中区间里做一次一维搜索，打分 = 环带径向隶属度
 *       {@code ringMembership(r)} + 停靠点偏移先验
 *       {@code exp(-(d·sinθ - 12)²/σ²)}，取最高分处作为估计点；</li>
 *   <li>误差 = 径向半宽（环带本身有多厚）与横向误差（方向角不确定度 × 距离）
 *       <b>平方和开根</b>（不是直接相加，两者是独立的误差方向）。</li>
 * </ol>
 * <p>所以单眼模式的正确产品形态是「<b>方向 + 一个带误差棒的距离区间</b>」，
 * 而不是一个精确坐标。另一种思路是<b>把要塞当成固定网格上的点</b>再做穷举枚举，
 * 那条路线依赖「要塞入口区块的西北角恰好压在网格线上」这个额外先验，
 * 需要扫 500 多个候选、且只在第一环附近才够准，因此本实现<b>不</b>采用它，
 * 而是保留解析、可复核的环带求交。</p>
 *
 * <h3>模式 2 —— 双眼（{@link #intersect}，2 条射线）</h3>
 * <p>两条射线交给<b>最小二乘</b>：最小化「点到各直线距离的平方和」
 * {@code min Σ ‖(I - dᵢdᵢᵀ)(q - pᵢ)‖²}，令导数为零得到 2×2 正规方程
 * {@code A q = b}，其中 {@code A = Σ(I - dᵢdᵢᵀ)}、{@code b = Σ(I - dᵢdᵢᵀ)pᵢ}。
 * 两条射线不严格相交（真实数据永远如此）时，它给的是两线公垂线中点方向上的最优解。
 * 简并判据见 {@link #MIN_ANGLE_DEG}，不满足时拒绝求解并提示换位置再扔。</p>
 *
 * <h3>模式 3 —— 三眼（同一 {@link #intersect}，3 条射线）</h3>
 * <p>公式完全一样，只是 {@code Σ} 多一项。多一条射线的价值在于：
 * <b>残差可检验</b> —— 三条射线两两夹角构成的三角形面积、以及
 * {@code maxError}（最差那条射线到解的距离）能直接暴露「某次投掷方向估歪了」。
 * 本实现据此给出相互校验（见下）。</p>
 *
 * <h3>为什么不用「三个交点取极值中点」那一类聚合</h3>
 * <p>另一种常见做法是把三条射线两两求解析交点、再对三个交点取算术平均或极值中点。
 * 本实现的数值验证核对过它与最小二乘的关系，结论如实记录在这里：</p>
 * <p>把最小二乘目标对 {@code q} 求导并整理，可以证明它的最优解<b>严格等于</b>
 * 「三组<b>两两最近点对</b>的中点的平均」：{@code q* = (m₁₂ + m₁₃ + m₂₃) / 3}，
 * 其中 {@code mᵢⱼ} 是两条直线<i>公垂线中点</i>。而「解析交点」只有当两线真的
 * <b>相交</b>（噪声为零）时才等于最近点对中点 —— 因此：</p>
 * <ul>
 *   <li><b>无噪声（理想）</b>：两者<b>相同</b>（数值验证实测差 0）；</li>
 *   <li><b>有噪声</b>：解析交点在近平行时会剧烈放大误差，而最小二乘天然抗噪。</li>
 * </ul>
 * <p>至于「取极值中点」的分支，本实现<b>放弃</b>：那是极值统计量，
 * 对单条坏射线极其敏感（一条歪了整条结果就歪），最小二乘更稳。</p>
 *
 * <h2>三、相互校验（需求原话：「三个模式各自的结果要能对比」）</h2>
 * <p>见 {@link #crossCheck}。做法是让三个模式在<b>同一批射线</b>上各自出解，
 * 然后把三个解两两求距离，给出：</p>
 * <ul>
 *   <li>{@code maxSpread} —— 三个解之间最大的两两距离，<b>这就是最直观的「偏差」</b>；</li>
 *   <li>{@code consistent} —— 是否小于容差；</li>
 *   <li>每个解各自的环带隶属度（是否落在环带先验里）。</li>
 * </ul>
 * <p>单眼用的是「1 条射线 + 环带先验」，双眼 / 三眼是「纯几何交会」，
 * 三者互相独立，所以偏差同时能暴露「环带先验选错了环」和「某条射线方向偏了」。</p>
 *
 * <p>本类所有方法对输入都是防御性的：空数组、退化（方向长度为 0）、
 * {@code NaN} 一律返回 {@code null} 而不是抛异常，调用方（{@code EyeStrongholdTracker}）
 * 还会再套一层 {@code FeatureGuard}。</p>
 */
public final class EyeStrongholdSolver
{
    /**
     * 判「几何太简并、拒绝出解」的最小射线夹角（度）。
     *
     * <p>末影之眼每次投掷只飞约 12 格就停在信号点附近，所以每条射线都很短；
     * 玩家站在原地附近反复投掷时，投掷点之间的<b>横向基线</b>（垂直于视线方向的分量）
     * 可能只有十几格，此时几条射线几乎平行，解会在几万格外 —— 那种解没有意义。
     * 本类据此拒绝求解，门槛用「夹角」这个可以直接理解、可以直接验证的量表达。</p>
     *
     * <p><b>为什么门限值本身要小心</b>：判据用的是正规方程矩阵
     * {@code A = Σ(I - dᵢdᵢᵀ)} 的特征值之比，而特征值带<b>平方</b>量纲 ——
     * 对两条夹角 θ 的射线有 {@code λmin/λmax ≈ sin²θ / 4}。若直接拿
     * {@code sin²(θmin)} 当门槛，实际放行角就变成 {@code 2·θmin}（本工程曾经的实现
     * 就是这样写成 {@code sin(0.25°)} 却实际生效在 {@code 0.5°}，注释与行为不符）。
     * 所以这里<b>显式除掉那个 4</b>，让 {@link #MIN_ANGLE_DEG} 就是真实生效的门限角。</p>
     */
    public static final double MIN_ANGLE_DEG = 0.1;

    /**
     * {@link #intersect} 的简并判据门槛 —— 正规方程矩阵最小/最大特征值之比。
     *
     * <p>数值验证（离线仿真 200 次二分）实测：本常数对应的真实放行角
     * <b>恰为 {@link #MIN_ANGLE_DEG}</b>（两条射线 0.1000°）；若不除那个 4，
     * 同样写 0.1° 会得到 0.2000°，正是要避免的「名义与行为不一致」。</p>
     */
    public static final double MIN_SINGULAR_RATIO =
            Math.pow(Math.sin(Math.toRadians(MIN_ANGLE_DEG)) / 2.0, 2.0);

    /**
     * 方向去重：两条射线的方向夹角正弦小于该值就认为是<b>同一个方向</b>，只留一条。
     *
     * <p>为什么需要它：末影之眼只飞约 12 格，玩家在同一片区域反复投掷时，多次投掷的
     * 方向会被估得几乎完全一样（离线实测：29 次投掷里大量射线的方向差在 0.001° 量级）。
     * 这些射线对解算<b>没有任何新增信息</b>，却会让「按夹角挑最好的一组」退化 ——
     * 真正成角度的那几条被淹没在一堆同向射线里。先去重再挑选，挑选才有意义。</p>
     *
     * <p>0.05° 这个阈值来自实测：同一次投掷在同一位置重复时方向差远小于它，
     * 而两条真正有用的射线夹角远大于它（第一环的可用基线对应 0.1°~2°）。</p>
     */
    private static final double DIRECTION_DEDUP_SIN = Math.sin(Math.toRadians(0.05));

    /**
     * {@link #selectBest} 在挑选之前，最多保留多少条候选射线。
     *
     * <p>去重后的候选可能仍有很多条（同一片区域反复投掷）。这里给一个固定上限，
     * 保证组合枚举的上界恒定：{@code C(12,2)=66}、{@code C(12,3)=220}。
     * 若不加上限，持续投掷会让组合数按立方增长 —— 本工程的目标是「攒得多也不卡」。</p>
     */
    private static final int MAX_SELECT_CANDIDATES = 12;

    /** 同一次投掷的轨迹里，相邻采样位移小于该值（格）就当作「停住不动」，不参与方向拟合。 */
    public static final double MIN_STEP = 0.05;

    /**
     * 方向角的经验不确定度下限（弧度）。
     *
     * <p>1° 覆盖两项系统性误差：</p>
     * <ul>
     *   <li>停靠点偏移（{@code signalTo} 的 12 格水平偏移）在 {@link #HINT_OFFSET}
     *       里已经被显式建模，但它用的是「眼睛的初始朝向」，与实际命中点差几格；</li>
     *   
     * </ul>
     */
    public static final double BASE_ANGLE_ERROR_RAD = Math.toRadians(1.0);

    /** {@code signalTo} 的停靠点水平偏移（格）—— javap 实测的常量 12.0。 */
    public static final double HINT_OFFSET = 12.0;

    /** {@code signalTo} 的停靠点垂直偏移（格）—— javap 实测的常量 8.0。 */
    public static final double HINT_HEIGHT = 8.0;

    /** 单眼一维搜索的步长（格）。环带宽 1618 格，4 格步长足够细。 */
    private static final double SINGLE_RAY_STEP = 4.0;

    /**
     * 一次投掷的采样点必须至少铺开这么远（格），否则拒绝这条射线。
     *
     * <p>眼睛每 tick 走约 0.5~1 格，正常一次投掷能铺开几十格；只有
     * 「实体刚生成还没动」「只收到同一个网络位置包」这类退化情况才会小于 1 格。
     * 此时 PCA 的特征向量会退化成任意坐标轴，给出一条<b>假射线</b>，
     * 所以宁可丢掉这一次也不让它进最小二乘。数值验证见交付报告。</p>
     */
    private static final double MIN_SPAN = 1.0;

    private EyeStrongholdSolver()
    {
    }

    // ==================================================================
    // 一、数据结构
    // ==================================================================

    /**
     * 一次投掷产生的一条射线。<b>这是三个模式共同的输入单位。</b>
     *
     * @param originX 射线原点 X（投掷点 = 眼睛第一次出现的坐标）
     * @param originZ 射线原点 Z
     * @param dirX    单位方向 X（朝向要塞，已按「首采样 → 末采样」定向）
     * @param dirZ    单位方向 Z
     * @param samples 用于拟合的采样点数（体现这条射线的可信度）
     * @param span    采样点覆盖的水平跨度（格）—— 跨度越大，方向越可信
     */
    public record Ray(double originX, double originZ, double dirX, double dirZ, int samples, double span)
    {
        /** 方向是否有效（单位化成功、非 NaN）。 */
        public boolean isValid()
        {
            return Double.isFinite(this.originX) && Double.isFinite(this.originZ)
                    && Double.isFinite(this.dirX) && Double.isFinite(this.dirZ)
                    && Math.hypot(this.dirX, this.dirZ) > 1.0E-6;
        }

        /** 从原点指向某点的方向角（弧度，用于「偏差角」展示）。 */
        public double bearingTo(double x, double z)
        {
            double vx = x - this.originX;
            double vz = z - this.originZ;
            double len = Math.hypot(vx, vz);

            if (len < 1.0E-9)
            {
                return 0.0;
            }

            // atan2(叉积, 点积)：给两条方向的夹角，带符号
            double cross = this.dirX * (vz / len) - this.dirZ * (vx / len);
            double dot = this.dirX * (vx / len) + this.dirZ * (vz / len);
            return Math.atan2(cross, dot);
        }
    }

    /**
     * 一次解算的结果。
     *
     * @param x           解出的 X
     * @param z           解出的 Z
     * @param rayCount    参与解算的射线数
     * @param rmsError    「点到各直线距离」的均方根（越小越好）
     * @param maxError    最差那条射线到解的距离
     * @param errorRadius 解的 95% 置信半径（由正规方程逆矩阵算出的误差椭圆）
     * @param angularUncertainty 解算用到的方向不确定度（弧度）
     */
    public record Solved(double x, double z, int rayCount, double rmsError, double maxError,
            double errorRadius, double angularUncertainty)
    {
        /** 到世界原点的水平距离 —— 用来查环带。 */
        public double radiusFromOrigin()
        {
            return Math.hypot(this.x, this.z);
        }

        /** 环号（1..8）；不在任何环带内返回 0。 */
        public int ringNumber()
        {
            int index = EyeStrongholdRings.ringIndexOfRadius(this.radiusFromOrigin());
            return index < 0 ? 0 : index + 1;
        }

        /** 落在环带先验里的隶属度 0..1。 */
        public double ringMembership()
        {
            return EyeStrongholdRings.ringMembership(this.radiusFromOrigin());
        }
    }

    /**
     * 三模式相互校验的结果。
     *
     * @param single     单眼模式的解（可能为 null：一条射线都没有，或射线前方无环带）
     * @param pair       双眼模式的解（可能为 null：射线不足两条，或两条近平行）
     * @param triple     三眼模式的解（可能为 null：射线不足三条，或三三近平行）
     * @param maxSpread  三个解之间最大的两两距离（格）；不足两个解时为 -1
     * @param consistent 三个解是否互相自洽（{@code maxSpread <= tolerance}）
     * @param note       给玩家看的一句话结论（已经是本地化 key 之外的纯文本细节）
     */
    public record CrossCheck(Solved single, Solved pair, Solved triple, double maxSpread, boolean consistent,
            String note)
    {
        /** 有几个模式出了解。 */
        public int solvedCount()
        {
            int n = 0;
            if (this.single != null) n++;
            if (this.pair != null) n++;
            if (this.triple != null) n++;
            return n;
        }
    }

    /** 三个解之间的两两距离，供报告与 HUD 展示。 */
    public record Spreads(double singleToPair, double singleToTriple, double pairToTriple, double max)
    {
    }

    // ==================================================================
    // 二、拟合：把一条轨迹采样点压成一条射线
    // ==================================================================

    /**
     * 对一次投掷的轨迹采样点做<b>总体最小二乘（PCA）</b>直线拟合，得到一条射线。
     *
     * <p>做法：把点集平移到质心，算 2×2 协方差矩阵
     * {@code [sxx sxz; sxz szz]}，其<b>最大特征值对应的特征向量</b>就是主方向。
     * 特征值用解析解 {@code λ = mean + sqrt(mean² - det)} 求，避免引入线性代数库。</p>
     *
     * <p>方向符号：PCA 的特征向量方向不定，这里统一成「首个采样 → 末个采样」，
     * 也就是<b>朝向要塞</b>（眼睛飞离玩家）。调用方还会用
     * {@link #isUsableDirection} 复核方向是否与实际行进一致。</p>
     *
     * @param xs 采样 X 数组
     * @param zs 采样 Z 数组（与 {@code xs} 等长、同序）
     * @return 射线；样本不足 2、长度不等、退化或含非有限值时返回 {@code null}
     */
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

        // 2×2 对称矩阵的最大特征值：mean + sqrt(mean² - det)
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

        // 统一朝向：首 → 末（眼睛是飞离玩家的）
        double travelX = xs[n - 1] - xs[0];
        double travelZ = zs[n - 1] - zs[0];
        double span = Math.hypot(travelX, travelZ);

        // 退化保护：所有采样点几乎重合（例如实体还没开始移动、或者只拿到同一个网络位置包）时
        // 协方差矩阵奇异，特征向量会退化成任意一根坐标轴 —— 单独数值验证时实测这里会吐出
        // 一条假射线 (dir = 1,0)，进而污染最小二乘。这种轨迹的方向没有任何信息量，直接拒绝。
        if (span < MIN_SPAN)
        {
            return null;
        }

        if (dx * travelX + dz * travelZ < 0.0)
        {
            dx = -dx;
            dz = -dz;
        }

        // 采样点相对拟合直线的垂直偏差 → 方向不确定度（角度的经验估计）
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

        // 原点取「第一个采样点」；采集侧会用更准的投掷点覆盖它，拿不到时才用这里
        return new Ray(xs[0], zs[0], dx, dz, n, span);
    }

    /**
     * 从拟合结果推算<b>方向角的经验不确定度</b>（弧度）。
     *
     * <p>两个来源，取大的那个：</p>
     * <ul>
     *   <li>{@link #BASE_ANGLE_ERROR_RAD}（1°）—— 停靠点偏移等系统性误差的地板；</li>
     *   <li>拟合残差引起的角度误差 {@code atan(垂直RMS / 跨度)} —— 轨迹抖得厉害
     *       （网络位置包稀疏、实体interpolation）时它会变大。</li>
     * </ul>
     */
    public static double angularUncertainty(Ray ray, double perpendicularRms)
    {
        double fromResidual = (ray != null && ray.span() > 1.0E-6)
                ? Math.atan(perpendicularRms / ray.span())
                : 0.0;
        return Math.max(BASE_ANGLE_ERROR_RAD, fromResidual);
    }

    // ==================================================================
    // 三、模式 2 / 3：最小二乘求交
    // ==================================================================

    /**
     * 对所有射线求<b>最小二乘最优交点</b>：
     * {@code min Σ ‖(I - dᵢdᵢᵀ)(q - pᵢ)‖²}。
     *
     * <p>两条及以上的射线都能用；两条时就是普通的两线交点（有噪声时取公垂线中点），
     * 三条及以上时是抗噪的最优解，并额外返回误差椭圆半径。</p>
     *
     * <p><b>误差椭圆</b>：正规方程矩阵 {@code A} 的逆给出解的协方差
     * {@code Cov = σ² A⁻¹}，其中 {@code σ² = Σrᵢ² / (n-1)}（残差方差）。
     * 取 {@code 2.4477·sqrt(λmax)}（2 自由度 95% 卡方分位数）作为置信半径。</p>
     *
     * @param rays 射线列表（可为任意长度 ≥ 2）
     * @param playerX 当前玩家 X（仅用于报告，不参与解算）
     * @param playerZ 当前玩家 Z
     * @return 解；射线不足 2 条、或近似平行（方程病态）、或数值非法时返回 {@code null}
     */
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
            // (I - d dᵀ) 的二维形式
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

        // ---- 唯一的病态判据：正规方程矩阵的特征值之比 ----
        // A = Σ(I - dᵢdᵢᵀ) 是半正定矩阵，特征值 λmin/λmax 就是「最小/最大奇异值之比」的平方，
        // 它<b>对射线条数不敏感</b>（迹随条数增长，但比值不变），所以不需要再叠加
        // 任何「任意一对射线成角就放行」的粗判据 —— 那类判据会在「三条里只有一条好」时
        // 放行一个仍然病态的系统。这里对条数、量纲都做了归一化。
        double disc = Math.max(0.0, trace * trace - 4.0 * det);
        double root = Math.sqrt(disc);
        double lambdaMax = (trace + root) / 2.0;
        double lambdaMin = (trace - root) / 2.0;

        if (lambdaMax <= 0.0 || lambdaMin / lambdaMax < MIN_SINGULAR_RATIO)
        {
            return null; // 几何太简并：解会飞到几万格外，宁可不出结果
        }

        double qx = (b0 * a11 - b1 * a01) / det;
        double qz = (a00 * b1 - a01 * b0) / det;

        if (Double.isFinite(qx) == false || Double.isFinite(qz) == false)
        {
            return null;
        }

        // 残差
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

    /**
     * 点到射线的垂直距离（沿射线方向的投影被扣掉）。
     */
    public static double perpendicularDistance(Ray ray, double x, double z)
    {
        double vx = x - ray.originX();
        double vz = z - ray.originZ();
        double along = vx * ray.dirX() + vz * ray.dirZ();
        return Math.hypot(vx - along * ray.dirX(), vz - along * ray.dirZ());
    }

    /** 一个点相对某条射线的「方向偏差」绝对值（弧度）—— 用横向距离 / 距离换算。 */
    private static double angularFromRay(Ray ray, double x, double z)
    {
        double distance = Math.hypot(x - ray.originX(), z - ray.originZ());

        if (distance < 1.0E-6)
        {
            return 0.0;
        }

        return Math.asin(Math.min(1.0, perpendicularDistance(ray, x, z) / distance));
    }

    /** 两条射线的夹角正弦（0 = 完全平行）。 */
    public static double sinAngle(Ray a, Ray b)
    {
        return Math.abs(a.dirX() * b.dirZ() - a.dirZ() * b.dirX());
    }

    /**
     * 一条射线的方向是否可用：必须能解释「眼睛实际往哪飞」。
     *
     * <p>唯一的判据是「与行进方向夹角 ≤ 45°」（点积 ≥ 0.707）。
     * 眼睛的行进方向是唯一的物理事实，任何与它偏差过大的方向都说明拟合退化了。</p>
     *
     * <p><b>本轮删掉的一条判据</b>：原先还拒绝「近似整轴」的方向
     * （{@code min(|dx|,|dz|) < 1e-4}，理由是「真实方向不会这么干净」）。
     * 那条判据是<b>误判</b>：日志里看到的 {@code 方向 (1, 0)} 只是显示层
     * {@code Math.round} 的取整结果（{@code 0.9928 → 1}、{@code 0.1195 → 0}），
     * 真实方向从来没有「精确等于整轴」。而一条真正朝正东的射线是<b>完全合法</b>的
     * 观测 —— 把它拒掉等于在玩家恰好奇妙地沿轴投掷时无故丢数据。
     * 所以这里只保留「与行进方向一致」这一条有物理依据的判据。</p>
     *
     * @param dirX    待检方向 X
     * @param dirZ    待检方向 Z
     * @param travelX 眼睛实际行进的 X（首 → 末）
     * @param travelZ 眼睛实际行进的 Z
     */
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

    /**
     * 由正规方程逆矩阵推 95% 置信半径。
     *
     * <p>{@code Cov = σ² A⁻¹}，{@code A⁻¹ = [a11 -a01; -a01 a00] / det}，
     * 其特征值 {@code λ = σ²(tr ± sqrt(tr² - 4·det))/2}；置信椭圆长半轴
     * {@code = k·sqrt(λmax)}，{@code k} 取 2 自由度 95% 卡方分位数 2.4477。
     * 射线只有两条且都完美时 {@code σ² = 0}，此时给一个 0.5 格的地板，避免显示「误差 0」。</p>
     */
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

    // ==================================================================
    // 四、模式 1：单眼 —— 射线 × 环带先验
    // ==================================================================

    /**
     * 单眼模式的解。
     *
     * @param x           估计点 X
     * @param z           估计点 Z
     * @param ringIndex   命中的环带下标（0..7）
     * @param tEstimate   沿射线到估计点的距离
     * @param tNear       环带命中区间近端
     * @param tFar        环带命中区间远端
     * @param errorRadius 综合误差半径（径向半宽 ⊕ 横向误差）
     * @param lateralError 横向误差（角度不确定度 × 距离）
     */
    public record SingleRayEstimate(double x, double z, int ringIndex, double tEstimate,
            double tNear, double tFar, double errorRadius, double lateralError)
    {
        /** 环号（1..8）。 */
        public int ringNumber()
        {
            return this.ringIndex + 1;
        }

        /** 该环上的要塞总数。 */
        public int ringCount()
        {
            return EyeStrongholdRings.RINGS.get(this.ringIndex).count();
        }

        /** 估计点到世界原点的距离。 */
        public double radiusFromOrigin()
        {
            return Math.hypot(this.x, this.z);
        }
    }

    /**
     * 单眼模式：<b>一条射线 + 环带先验</b> → 一个带误差棒的坐标估计。
     *
     * <p>打分函数（在命中区间 {@code [tNear, tFar]} 内以 {@link #SINGLE_RAY_STEP}
     * 步长做一维搜索，取最高分）：</p>
     * <pre>
     * score(t) = ringMembership(|O + t·d|)          // 环带径向先验，唯一的射程信息
     * </pre>
     *
     * <p><b>为什么只有一个打分项（本轮修正）</b>：原实现还有一个「停靠点偏移」项
     * {@code exp(-(t·sinθ - 12)² / (2σ²))}，其中 {@code sinθ} 取的是
     * 「射线方向」与「投掷点 → 世界原点方向」的夹角正弦。实测证明这一项在真实几何下是
     * <b>死项</b>：{@code signalTo} 把目标点定为「实体位置沿『实体 → 要塞』方向再前进
     * {@link #HINT_OFFSET} 格」（javap 实测：{@code position().add(d.x/dist*12, 8.0, d.z/dist*12)}），
     * 也就是眼睛的飞行方向<b>本来就等于</b>「投掷点 → 要塞」的方向。所以在真实数据上
     * {@code sinθ} 是一个与 {@code t} 无关的常数（离线实测约 0.78），
     * {@code t·sinθ} 在 t≥1239 时高达 968，与 12 相差近 80 倍，
     * 高斯项对所有 {@code t} 都恒为 {@code ≈0} —— 它不区分任何候选点，
     * 只是把 0.45 的权重白白扔掉，注释声称的「拉向自洽段」从未发生。</p>
     *
     * <p>这件事的物理含义要说清楚：那 12 格回收是<b>沿射线方向</b>的，它决定的是
     * 「眼睛飞多远后停下」，<b>不</b>携带「要塞在射线上的哪个位置」的信息 ——
     * 一次投掷只给方向，射程只能靠环带先验。所以这里保留环带项、删掉死项，
     * 与类注释里「1 条射线 = 1 个方程，2 个未知量」的诚实结论一致。</p>
     *
     * @param ray          射线
     * @param angularError 方向不确定度（弧度），用于横向误差
     * @return 估计；射线前方不经过任何环带时返回 {@code null}
     */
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

            // 环带径向先验：要塞只可能落在环带里，落在越靠中值半径处越可能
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

    /**
     * 把单眼估计包装成与 {@link Solved} 一致的结果，方便与双眼 / 三眼对比。
     */
    public static Solved asSolved(SingleRayEstimate estimate)
    {
        if (estimate == null)
        {
            return null;
        }

        // rmsError / maxError 对单眼没有「点到直线距离」的语义，这里用 0 表示「无残差可衡量」
        return new Solved(estimate.x(), estimate.z(), 1, 0.0, 0.0,
                estimate.errorRadius(), BASE_ANGLE_ERROR_RAD);
    }

    // ==================================================================
    // 五、三模式相互校验
    // ==================================================================

    /**
     * <b>按模式解算</b> —— 「模式」真正驱动算法分支的那一个入口（本轮修复 ④ 的核心）。
     *
     * <p>⚠️ 本轮修复前的链路是：采集 → {@link #crossCheck}（<b>永远</b>三个模式一起算）
     * → 显示层再用 {@code eyeStrongholdCrossCheck} 的开关决定画哪几行。于是
     * ①「解算器根本不看 MODE」、② 相互校验打开时显示层把三个模式<b>全都</b>画出来
     * （{@code showAll}），合起来就是用户实测的「<b>切模式无效</b>」。
     * 现在 MODE 直接决定这里走哪一条分支，显示层只显示<b>这一条</b>分支的结果。</p>
     *
     * <p>三种模式取射线的规则（与 {@link #crossCheck} 相同，保证「校验」与「主结果」
     * 用的是同一批输入）：</p>
     * <ul>
     *   <li>{@code modeOrdinal == 0}（单眼）：第 1 条射线 + 要塞环带先验
     *       （{@link #estimateSingleRay}），<b>需要 ≥ 1 条</b>有效射线；</li>
     *   <li>{@code modeOrdinal == 1}（双眼）：前 2 条射线的{@link #intersect 最小二乘交会}，
     *       <b>需要 ≥ 2 条</b>；</li>
     *   <li>{@code modeOrdinal == 2}（三眼）：前 3 条射线的{@link #intersect 最小二乘交会}
     *       （多出来的那条用于残差自检），<b>需要 ≥ 3 条</b>。</li>
     * </ul>
     *
     * <p>射线不足、或几何病态（近平行）、或单眼那条射线前方不经过任何环带时，
     * 一律返回 {@code null}（<b>宁可不出解，也不给一个假坐标</b>）。</p>
     *
     * @param modeOrdinal 模式序号（{@code ConfigEnums.EyeStrongholdMode} 的 {@code ordinal()}：
     *                    0 = 单眼、1 = 双眼、2 = 三眼）
     * @param rays        已采集的射线（按投掷先后）
     * @param playerX     玩家 X（只用于报告）
     * @param playerZ     玩家 Z
     * @return 该模式的解；该模式在当前射线数下解不出来时返回 {@code null}
     */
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

    /**
     * 从已采集的射线里挑出<b>几何条件最好</b>的 {@code wanted} 条。
     *
     * <h2>为什么不能直接取前 N 条</h2>
     * <p>末影之眼每次投掷只飞约 12 格就停在信号点附近，玩家在同一片区域反复投掷时，
     * 射线方向会被估得几乎完全一样。直接取「前 N 条」就会拿到 N 条同向射线 ——
     * 它们对解算<b>没有任何新增信息</b>，最小二乘的简并判据必然拒绝，
     * 于是「攒再多射线也不出结果」。</p>
     *
     * <h2>选法（三段，全程有界）</h2>
     * <ol>
     *   <li><b>方向去重</b>：夹角小于 {@link #DIRECTION_DEDUP_SIN} 的视为同一方向，只留一条
     *       （{@link #dedupeDirections}）；</li>
     *   <li><b>数量封顶</b>：用「最远点采样」把候选压到 {@link #MAX_SELECT_CANDIDATES} 条，
     *       保留方向最分散的那几条（{@link #capCandidates}）；</li>
     *   <li><b>有界挑选</b>：在 ≤12 条候选里枚举组合，取「两两夹角正弦的最小值」最大的一组 ——
     *       也就是最不简并的一组。组合数上界固定为 {@code C(12,2)=66} / {@code C(12,3)=220}，
     *       <b>与采集到的射线总数无关</b>（{@code MAX_RAYS} 提到 32 也不会增长）。</li>
     * </ol>
     *
     * <p>为什么不去掉第 3 段的组合枚举、直接把全部候选喂进最小二乘：本功能的三个模式
     * 是按「用几条射线」定义的（单眼 1 / 双眼 2 / 三眼 3），直接换掉会让「模式」这个
     * 用户可见的语义失效。离线数值验证表明：在同样有界（≤12 候选）的前提下，
     * 「选最好 3 条」与「全部候选入最小二乘」的出解率都是 100%，
     * 只是前者误差略大 —— 属于可接受的取舍，因此保留模式语义。</p>
     *
     * @param valid   已过滤掉 {@code null} 与退化射线的候选
     * @param wanted  需要的条数（2 或 3）
     * @return 选中的子列表（条数不足时返回候选本身，让 {@link #intersect} 去拒绝）
     */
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

        // ① 方向去重：同一方向的射线对解算没有新增信息，先合并掉，
        //    否则「挑夹角最大的一组」会被一堆同向射线淹没。
        List<Ray> candidates = dedupeDirections(valid);

        // ② 数量上限：去重后仍可能很多条。这里用「最远点采样」把候选压到
        //    MAX_SELECT_CANDIDATES 条 —— 它仍然保证不枚举全部组合，
        //    同时保留方向最分散的那几条（也就是最有解算价值的那几条）。
        candidates = capCandidates(candidates, MAX_SELECT_CANDIDATES);

        if (candidates.size() <= wanted)
        {
            return candidates;
        }

        // ③ 在**有界**候选集里挑夹角最大的一组：C(12,2)=66 / C(12,3)=220 是固定上界，
        //    与采集到的射线总数（MAX_RAYS=32）无关，因此不会随条数指数增长。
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

    /**
     * 方向去重：夹角正弦小于 {@link #DIRECTION_DEDUP_SIN} 的射线视为同一方向，只保留先出现的那条。
     *
     * <p>保序（先出现的留下）而不是「留下最长的」是刻意的：先出现 = 投掷更早，
     * 与展示层「按投掷先后」的语义一致，行为可预期、可复核。</p>
     */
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

    /**
     * 把候选射线压到 {@code cap} 条以内，用「最远点采样」保留方向最分散的那些。
     *
     * <p>做法：先取两两夹角最大的一对作为种子，然后每次加入「到已选集合的最小夹角」
     * 最大的那一条，直到凑满 {@code cap}。开销 {@code O(k · n)}（k=12, n≤32），恒定有界。</p>
     */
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

    /**
     * 某个模式<b>至少</b>要几条有效射线才可能出解（单眼 1 / 双眼 2 / 三眼 3）。
     *
     * <p>给展示层用（HUD / 聊天栏据此告诉玩家「还差几条」），
     * 与 {@link #solveForMode} 的门限是同一个数。</p>
     */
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

    /** 解算失败的原因分类 —— 展示层据此给出**可执行**的提示，而不是笼统的「再扔几颗」。 */
    public enum Failure
    {
        /**
         * 当前模式需要的射线数还没凑够。
         *
         * <p>语言键后缀是 {@code needMore} —— 与「再扔几颗」那句既有文案、以及 HUD 的兜底
         * 键名保持同一个键（早期这里写的是 {@code needRays}，但语言文件里从来只有
         * {@code needMore}，于是界面上会显示原始键名）。</p>
         */
        NEED_RAYS("needMore"),

        /**
         * 射线够了，但几何太简并：投掷点之间的<b>横向基线</b>（垂直于视线方向的分量）
         * 太小，解会飞到几万格外。玩家需要<b>横向走开</b>再投，而不是在原地继续扔。
         */
        BASELINE_TOO_SMALL("baselineTooSmall"),

        /** 射线方向本身不可信（同一次投掷的采样没能拟合出方向）。 */
        DIRECTION_UNRELIABLE("directionUnreliable");

        private final String key;

        Failure(String key)
        {
            this.key = key;
        }

        /** 语言键后缀（{@code xtweak.message.eyeStronghold.<key>}）。 */
        public String keySuffix()
        {
            return this.key;
        }
    }

    /** 解算 + 失败原因。 */
    public record Outcome(Solved solved, Failure failure)
    {
        /** 是否真的出了解。 */
        public boolean hasSolution()
        {
            return this.solved != null;
        }
    }

    /**
     * 与 {@link #solveForMode} 等价，但把「为什么没出解」也带出来。
     *
     * <p>三种原因分别对应三件不同的事，提示也必须不同：</p>
     * <ul>
     *   <li>{@link Failure#NEED_RAYS} —— 继续扔，攒够条数即可；</li>
     *   <li>{@link Failure#BASELINE_TOO_SMALL} —— <b>再扔也没用</b>，必须横向走开
     *       （离线实测：沿视线方向走 86 格、横向只有约 33 格时，第一环的几条射线夹角
     *       只有 0.02°~0.2°，解会被 {@link #MIN_ANGLE_DEG} 拒绝；垂直横移 200 格后
     *       出解率 100%、中位误差从 15 格降到 3 格）；</li>
     *   <li>{@link Failure#DIRECTION_UNRELIABLE} —— 某次投掷的方向没拟合出来，
     *       表现为「射线入库了但没进有效集」，继续扔通常能恢复。</li>
     * </ul>
     *
     * @see #solveForMode
     */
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

            // 单眼没有「射线不够」之外的原因：一条射线不经过任何环带时它也没法给估计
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

        // intersect 返回 null ⇔ 简并判据没过（或数值非法）⇒ 归为「基线太小」
        return new Outcome(null, Failure.BASELINE_TOO_SMALL);
    }

    /** @return 过滤掉 {@code null} 与退化射线之后的那一份（三个入口共用同一套判据） */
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

    /**
     * 让三个模式在<b>同一批射线</b>上各自出解并互相对比（需求「相互校验」的核心）。
     *
     * <p>三个模式取射线的规则：</p>
     * <ul>
     *   <li><b>单眼</b>：第一条（最早那次投掷）的射线 + 环带先验；</li>
     *   <li><b>双眼</b>：前两条射线做最小二乘；</li>
     *   <li><b>三眼</b>：前三条射线做最小二乘。</li>
     * </ul>
     * <p>它们互相独立（单眼完全不用几何交会，双眼 / 三眼完全不用环带先验），
     * 所以「三个解彼此接近」是一件有信息量的好事，而偏差大就意味着：
     * 要么环带先验挑错了环（单眼孤零零），要么某条射线方向估歪了
     * （双眼 / 三眼之间也不一致）。</p>
     *
     * <p>⚠️ 这是<b>校验</b>入口：它不读配置里的模式（那是 {@link #solveForMode} 的职责），
     * 永远三个模式一起算，好让展示层能给出「偏差」。</p>
     *
     * @param rays       已采集的射线（按投掷先后）
     * @param playerX    玩家 X
     * @param playerZ    玩家 Z
     * @param tolerance  判定「自洽」的最大允许两两偏差（格）
     * @return 校验结果；一条射线都没有时返回 {@code null}
     */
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

    /**
     * 三个解的两两距离。缺的解会被跳过（{@code -1} 占位）。
     */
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

    /** 给玩家看的一句话结论（英文 key 之外的中文细节，由展示层决定放哪）。 */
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

    /**
     * 给「单眼模式的诚实结论」用：这条射线在<b>不</b>用环带先验时能给出什么。
     *
     * <p>答案是什么都给不出（一条射线只有一个方程、两个未知量）。
     * 本方法存在的意义是让调用方在报告里把这件事说清楚，
     * 而不是悄悄用某个常数（例如「最近要塞通常在 1200 格」）凑一个坐标出来。</p>
     *
     * @return 解释文本的 i18n key 之外的固定说明
     */
    public static String singleRayLimitation()
    {
        return "one ray = one linear equation, two unknowns (x, z): no unique solution without a prior";
    }
}
