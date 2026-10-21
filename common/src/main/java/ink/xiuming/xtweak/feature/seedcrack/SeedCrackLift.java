package ink.xiuming.xtweak.feature.seedcrack;

import java.util.ArrayList;
import java.util.List;

/**
 * <b>结构通道的「逐位提升（lifting）」求解器</b>。
 *
 * <h2>为什么不用「枚举 2^48 个种子」</h2>
 *
 * <p>世界种子的低 48 位有 2^48 ≈ 2.8×10^14 种取值，逐个试是天文数字。
 * 真正的做法（SeedCrackerX 的 {@code TimeMachine.pokeLifting()}）是：
 * <b>先只用「低位」把候选空间砍掉一大半，再枚举高位</b>。</p>
 *
 * <h2>核心推导（本工程的独家推导，已用 1.21.11 字节码逐条核实）</h2>
 *
 * <p>原版放置一个结构时（{@code RandomSpreadStructurePlacement}）：</p>
 * <pre>
 * regionX = Math.floorDiv(chunkX, spacing);
 * regionZ = Math.floorDiv(chunkZ, spacing);
 * random.setLargeFeatureWithSalt(worldSeed, regionX, regionZ, salt);
 * int off = spacing - separation;
 * // LINEAR：    ox = random.nextInt(off);            oz = random.nextInt(off);
 * // TRIANGULAR：ox = (random.nextInt(off)+random.nextInt(off))/2;   （占 2 步）
 * chunk = (regionX * spacing + ox, regionZ * spacing + oz);
 * </pre>
 *
 * <p>而 {@code nextInt(bound)}（{@code RandomSupport.nextInt}）是：</p>
 * <pre>
 * bound 是 2 的幂： (int)(((long) bound * next(31)) &gt;&gt; 31);   // 取 next(31) 的高位
 * 否则          ： next(31) % bound;                            // 拒绝采样条件恒为假
 * </pre>
 *
 * <p>其中 {@code next(31)} = {@code (S1 >>> 17)}，{@code S1} 是 LCG 推进一步后的 48 位状态。</p>
 *
 * <h3>关键结论 ①：观测值能拆成「高位部分」和「低位部分」</h3>
 *
 * <p>记 {@code n31 = S1 >>> 17}（31 位），{@code bound = 2^k * m}（m 为奇数）。
 * 观测值 {@code ox = n31 % bound} 等价于：</p>
 * <pre>
 * n31 ≡ ox  (mod bound)
 * </pre>
 *
 * <p>于是：</p>
 * <ul>
 *   <li><b>模 2^k 的部分</b>：{@code n31 ≡ ox (mod 2^k)} ⇒
 *       这只涉及 {@code n31} 的<b>低 k 位</b>，也就是 {@code S1} 的第 17..17+k-1 位，
 *       再往前只涉及 <b>状态的低 17+k 位</b>（乘法的低位不进位到高位），
 *       再往前只涉及 <b>世界种子低 17+k 位</b>（region 种子 = 世界种子 + 常数）。</li>
 *   <li><b>模奇数 m 的部分</b>：涉及 {@code n31} 的全部 31 位 ⇒ 高位低位纠缠，无法单独提升。</li>
 * </ul>
 *
 * <p>⇒ <b>只要 bound 是偶数（k ≥ 1），每条观测就能给出「只依赖世界种子低 17+k 位」的
 * 硬约束</b>，每条观测提供 2k bit 信息（x、z 两个轴各 k bit）。</p>
 *
 * <h3>关键结论 ②：提升能钉住多少位</h3>
 *
 * <p>设所有观测里 {@code k} 的最大值为 {@code K}，那么：</p>
 * <pre>
 * 需要枚举的低位数 L = 17 + K
 * 每条观测提供 2k bit 信息
 * </pre>
 *
 * <p>只要「所有观测的信息总量 ≥ L」，低位就能被钉死 ⇒ 候选从 2^48 降到 2^(48-L)。
 * 以村庄（bound=26 ⇒ k=1 ⇒ L=18）为例，10 条观测就是 20 bit 信息，
 * 低 18 位基本钉死 ⇒ 剩下只需枚举 2^30 个高位 ⇒ <b>从「几小时」变成「几十秒」</b>。</p>
 *
 * <h3>TRIANGULAR 怎么办</h3>
 *
 * <p>三角形分布取的是两次 {@code nextInt} 的<b>平均</b>：{@code ox = (a+b)/2}，
 * 于是 {@code a + b = 2*ox} 精确成立。取模 2^k 后：</p>
 * <pre>
 * a ≡ n31_1 (mod 2^k)，b ≡ n31_2 (mod 2^k)
 * ⇒ n31_1 + n31_2 ≡ 2*ox  (mod 2^k)
 * </pre>
 * <p>同样只依赖低位 ⇒ 三角形结构也能参与提升（只是约束形式是「两个 n31 相加」）。</p>
 *
 * <h2>⚠ 与 LattiCG 的关系（为什么这里用不上它）</h2>
 *
 * <p>LattiCG 求解的是「<b>同一个</b> LCG 实例上的一串连续调用」；
 * 而结构通道的每条观测都是<b>不同 region 的不同实例</b>，
 * 两者状态之间是 {@code state_i = (worldSeed + K_i) ^ MULT} ——
 * 「加法 + 异或」的复合，<b>不是仿射变换</b>，无法塞进 LattiCG 的 Program 模型
 * （它的 Program 只能表达「一个种子 + 一串调用」）。
 * 所以 LattiCG 留在工程里（MIT、零依赖），
 * 但结构通道必须用这里的「逐位提升」——这也正是 SeedCrackerX 的做法。</p>
 */
public final class SeedCrackLift
{
    /**
     * 一条观测的<b>一个候选位置</b>。
     *
     * <p>一次观测（一个结构实例）通常唯一确定位置；但采集时结构起点可能有 ±1 区块的误差，
     * 而且「按尺寸猜类型」时可能同时匹配多个类型 ⇒ 一条观测会展开成多个候选。</p>
     */
    public static final class Alt
    {
        /** region 索引（区块坐标除以 spacing）。 */
        public final int regionX;

        /** region 索引（z 方向）。 */
        public final int regionZ;

        /** 期望的 x 方向区块内偏移（= nextInt 的结果）。 */
        public final int ox;

        /** 期望的 z 方向区块内偏移（= nextInt 的结果）。 */
        public final int oz;

        /** {@code nextInt} 的上界 = {@code spacing - separation}。 */
        public final int bound;

        /** 是否三角形分布（{@code (a+b)/2}，占 2 步）。 */
        public final boolean triangular;

        /** 该结构集的 salt。 */
        public final int salt;

        /** {@code bound} 的 2-adic 指数（{@code bound = 2^logJ * 奇数}）。 */
        public final int logJ;

        Alt(int regionX, int regionZ, int ox, int oz, int bound, boolean triangular, int salt, int logJ)
        {
            this.regionX = regionX;
            this.regionZ = regionZ;
            this.ox = ox;
            this.oz = oz;
            this.bound = bound;
            this.triangular = triangular;
            this.salt = salt;
            this.logJ = logJ;
        }

        /** 该候选用到的低位位数（{@code 17 + logJ}）。 */
        int lowBits()
        {
            return 17 + logJ;
        }
    }

    /** 一条观测（含它所有可能的「位置 × 类型」组合）。 */
    public static final class Obs
    {
        /** 候选列表；只要有一个候选成立，这条观测就算通过。 */
        public final List<Alt> alts = new ArrayList<>();

        /** 该观测能提供的最大低位约束位数。 */
        public int maxLogJ;

        /**
         * 是否存在「可用低位约束」的候选。
         *
         * <p>{@code bound} 是奇数时（{@code nextInt} 的结果与高位纠缠），
         * 这条观测<b>无法</b>参与低位提升 —— 但它<b>不能</b>被当成「不通过」，
         * 只能在最后的全量复核里检查。否则一条这样的观测就会否掉所有候选。</p>
         */
        public boolean liftable;
    }

    /** 进度回调。 */
    public interface Progress
    {
        /**
         * @param done    已完成的低位候选数
         * @param total   低位候选总数
         */
        void onLowProgress(long done, long total);
    }

    private SeedCrackLift()
    {
    }

    /**
     * 把「观测 + 候选类型」展开成约束。
     *
     * <p><b>⚠ 一条观测只生成一个 {@link Obs}</b>，里面装它所有可能的
     * 「位置 × 类型」组合 —— 这是<b>析取</b>（任一成立即可）。</p>
     *
     * <h2>为什么必须是析取而不是合取（2026-10-22 修的真 bug）</h2>
     *
     * <p>早先的写法是「每种类型各生成一条 Obs」，也就是<b>合取</b>：
     * 「这条观测必须同时满足村庄的公式和沉船的公式」。但不同类型的
     * salt / spacing / offset 完全不同 ⇒ 约束<b>互相矛盾</b> ⇒ 必然 0 候选。</p>
     *
     * <p>这不是理论问题，是真实发生的：跑图碰到 6 个沉船，界面却提示
     * 「villages」，而且怎么算都算不出来。原因是尺寸容差太宽 ——
     * 沉船模板 7×7×7、村庄 13×12×13，而实测包围盒 8×8×8
     * <b>同时</b>落在两者「0.55~1.25 倍」的容差区间里。</p>
     *
     * @param observations 观测
     * @param types        这些观测各自可能的结构集类型
     * @param out          收集约束的列表
     */
    public static void expand(List<SeedCrackObservations.StructureObservation> observations,
            List<Obs> out)
    {
        for (SeedCrackObservations.StructureObservation observation : observations)
        {
            if (observation.blocksX <= 0 || observation.blocksY <= 0 || observation.blocksZ <= 0)
            {
                continue;
            }

            Obs obs = new Obs();

            for (StructureSets.Type type : StructureSets.candidateTypes(observation))
            {
                int bound = type.offset();

                if (bound <= 1)
                {
                    continue;
                }

                int logJ = logJOf(bound);
                boolean triangular = type.spread == StructureSets.Spread.TRIANGULAR;

                // 精确观测只有 1 个候选；不精确观测在 ±1 区块的邻域里找。
                int radius = observation.precise ? 0 : 1;

                for (int dx = -radius; dx <= radius; dx++)
                {
                    for (int dz = -radius; dz <= radius; dz++)
                    {
                        int px = observation.chunkX + dx;
                        int pz = observation.chunkZ + dz;
                        int regionX = Math.floorDiv(px, type.spacing);
                        int regionZ = Math.floorDiv(pz, type.spacing);
                        int offX = px - regionX * type.spacing;
                        int offZ = pz - regionZ * type.spacing;

                        // nextInt 的结果必然落在 [0, spacing-separation)，
                        // 所以「区块内偏移 ≥ bound」的候选直接不可能成立。
                        if (offX < 0 || offX >= bound || offZ < 0 || offZ >= bound)
                        {
                            continue;
                        }

                        obs.alts.add(new Alt(regionX, regionZ, offX, offZ, bound, triangular, type.salt, logJ));
                    }
                }
            }

            if (obs.alts.isEmpty() == false)
            {
                int maxLogJ = 0;

                for (Alt alt : obs.alts)
                {
                    maxLogJ = Math.max(maxLogJ, alt.logJ);
                }

                obs.maxLogJ = maxLogJ;
                obs.liftable = maxLogJ >= 1;
                out.add(obs);
            }
        }
    }

    /**
     * {@code bound} 的 2-adic 指数（{@code bound = 2^logJ * 奇数}）。
     *
     * <p>⚠ {@code bound} 是 2 的幂时原版走的是「取 next(31) 高位」分支，
     * 约束落在状态高位上 ⇒ <b>不能</b>参与低位提升 ⇒ 这里返回 0。</p>
     */
    private static int logJOf(int bound)
    {
        if (SeedCrackMath.isPowerOfTwo(bound))
        {
            return 0;
        }

        int logJ = 0;
        int rest = bound;

        while ((rest & 1) == 0)
        {
            rest >>= 1;
            logJ++;
        }

        return logJ;
    }

    /**
     * 把「观测 + 结构集类型」展开成约束（单类型版本，保留给按类型分开求解的老路径）。
     */
    public static void expand(List<SeedCrackObservations.StructureObservation> observations,
            StructureSets.Type type, List<Obs> out)
    {
        List<Obs> tmp = new java.util.ArrayList<>();
        expand(observations, tmp);

        for (Obs obs : tmp)
        {
            for (Alt alt : obs.alts)
            {
                if (alt.salt == type.salt && alt.bound == type.offset())
                {
                    Obs single = new Obs();
                    single.alts.add(alt);
                    single.maxLogJ = alt.logJ;
                    single.liftable = alt.logJ >= 1;
                    out.add(single);
                    break;
                }
            }
        }
    }

    /**
     * 只保留「最像这个类型」的观测（按类型分开求解时用）。
     */
    public static List<SeedCrackObservations.StructureObservation> observationsOfType(
            List<SeedCrackObservations.StructureObservation> observations, StructureSets.Type type)
    {
        List<SeedCrackObservations.StructureObservation> out = new java.util.ArrayList<>();

        for (SeedCrackObservations.StructureObservation observation : observations)
        {
            if (observation.blocksX <= 0 || observation.blocksY <= 0 || observation.blocksZ <= 0)
            {
                continue;
            }

            java.util.List<StructureSets.Type> candidates = StructureSets.candidateTypes(observation);

            if (candidates.isEmpty())
            {
                continue;
            }

            if (candidates.size() == 1)
            {
                if (candidates.get(0) == type)
                {
                    out.add(observation);
                }

                continue;
            }

            if (StructureSets.bestBySize(observation, candidates) == type)
            {
                out.add(observation);
            }
        }

        return out;
    }

    /**
     * 求解：返回满足所有观测的 48 位世界种子候选。
     *
     * @param constraints  约束（跨结构集类型合并）
     * @param deadlineMillis 截止时间（{@code System.currentTimeMillis()} 口径，{@code <=0} 表示不限）
     * @param progress     进度回调（可为 null）
     * @return 48 位候选（世界种子的低 48 位）
     */
    public static List<Long> solve(List<Obs> constraints, long deadlineMillis, Progress progress)
    {
        return solve(constraints, deadlineMillis, progress, null);
    }

    /**
     * 求解（带取消回调）。
     *
     * @param constraints  约束（跨结构集类型合并）
     * @param deadlineMillis 截止时间（{@code System.currentTimeMillis()} 口径，{@code <=0} 表示不限）
     * @param progress     进度回调（可为 null）
     * @param cancelled    取消判定（可为 null；返回 true 时立刻中止）
     * @return 48 位候选（世界种子的低 48 位）
     */
    public static List<Long> solve(List<Obs> constraints, long deadlineMillis, Progress progress,
            java.util.function.BooleanSupplier cancelled)
    {
        List<Long> out = new ArrayList<>();

        if (constraints.isEmpty())
        {
            return out;
        }

        // 提升需要「至少有一条观测的 bound 是偶数」。
        int maxLogJ = 0;

        for (Obs obs : constraints)
        {
            maxLogJ = Math.max(maxLogJ, obs.maxLogJ);
        }

        if (maxLogJ <= 0)
        {
            // 所有 bound 都是 2 的幂（或 1）：约束落在 next(31) 的高位，
            // 无法用低位提升 ⇒ 只能全量枚举 2^48（太慢），这里明确放弃。
            return out;
        }

        int lowBits = 17 + maxLogJ;
        long lowCount = 1L << lowBits;
        long highCount = 1L << (48 - lowBits);

        List<Long> survivors = new ArrayList<>();
        long lastReport = 0L;

        for (long low = 0; low < lowCount; low++)
        {
            if (deadlineMillis > 0L && (low & 0xFFFFL) == 0L && System.currentTimeMillis() > deadlineMillis)
            {
                return out;
            }

            if (cancelled != null && (low & 0xFFFFL) == 0L && cancelled.getAsBoolean())
            {
                return out;
            }

            if (progress != null && low - lastReport >= (lowCount >> 6))
            {
                lastReport = low;
                progress.onLowProgress(low, lowCount);
            }

            if (passesLow(low, constraints, lowBits))
            {
                survivors.add(low);
            }
        }

        if (progress != null)
        {
            progress.onLowProgress(lowCount, lowCount);
        }

        if (survivors.isEmpty())
        {
            return out;
        }

        // 高位枚举 + 全量复核。
        for (long low : survivors)
        {
            for (long high = 0; high < highCount; high++)
            {
                if (deadlineMillis > 0L && (high & 0xFFFFFFL) == 0L && System.currentTimeMillis() > deadlineMillis)
                {
                    return out;
                }

                if (cancelled != null && (high & 0xFFFFFFL) == 0L && cancelled.getAsBoolean())
                {
                    return out;
                }

                long candidate = (high << lowBits) | low;

                if (passesFull(candidate, constraints))
                {
                    out.add(candidate);
                }
            }
        }

        return out;
    }

    /**
     * <b>低位筛选</b>：只用世界种子的低 {@code lowBits} 位，检查每条观测的「模 2^k」约束。
     *
     * @param low       世界种子的低 {@code lowBits} 位
     * @param constraints 约束
     * @param lowBits   低位数
     */
    private static boolean passesLow(long low, List<Obs> constraints, int lowBits)
    {
        for (Obs obs : constraints)
        {
            if (passesLowObs(obs, low) == false)
            {
                return false;
            }
        }

        return true;
    }

    /**
     * 单条观测的低位筛选（诊断用：公开出来方便离线自测定位是哪条观测否掉了候选）。
     *
     * @param obs 观测
     * @param low 世界种子的低位
     */
    public static boolean passesLowObs(Obs obs, long low)
    {
        // 这条观测的 bound 是奇数 ⇒ 没有可用的低位约束 ⇒ 跳过（留到全量复核）。
        if (obs.liftable == false)
        {
            return true;
        }

        boolean ok = false;

        for (Alt alt : obs.alts)
        {
            if (alt.logJ <= 0)
            {
                // 这个候选是奇数 bound 的类型 ⇒ 低位层面判不了 ⇒ 忽略这一路，
                // 但不能因此把整条观测判负（后面还有全量复核）。
                continue;
            }

                int p = alt.lowBits();
                long mask = (1L << p) - 1L;
                int jMask = (1 << alt.logJ) - 1;

                // region 种子的低 p 位 = (世界种子低 p 位 + 常数) mod 2^p
                long k = (alt.regionX * SeedCrackMath.REGION_X_MULT
                        + alt.regionZ * SeedCrackMath.REGION_Z_MULT
                        + alt.salt) & mask;
                long regionLow = (low + k) & mask;

                // 状态 = region 种子 ^ MULTIPLIER（setSeed 的异或）
                long stateLow = regionLow ^ (SeedCrackMath.MULTIPLIER & mask);

                // S1 = 状态推进一步；n31 = S1 >>> 17
                long s1 = (stateLow * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & mask;
                long n1 = s1 >>> 17;
                long s2 = (s1 * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & mask;
                long n2 = s2 >>> 17;

                if (alt.triangular)
                {
                    // ox = (a+b)/2 ⇒ a+b = 2*ox ⇒ n1 + n2 ≡ 2*ox (mod 2^k)
                    if ((int) ((n1 + n2) & jMask) != ((2 * alt.ox) & jMask))
                    {
                        continue;
                    }

                    long s3 = (s2 * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & mask;
                    long n3 = s3 >>> 17;
                    long s4 = (s3 * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & mask;
                    long n4 = s4 >>> 17;

                    if ((int) ((n3 + n4) & jMask) != ((2 * alt.oz) & jMask))
                    {
                        continue;
                    }
                }
                else
                {
                    if ((int) (n1 & jMask) != (alt.ox & jMask))
                    {
                        continue;
                    }

                    if ((int) (n2 & jMask) != (alt.oz & jMask))
                    {
                        continue;
                    }
                }

                ok = true;
                break;
            }

        return ok;
    }

    /**
     * <b>全量复核</b>：用完整的 48 位种子重算每个观测的偏移，逐位比对。
     */
    private static boolean passesFull(long candidate, List<Obs> constraints)
    {
        for (Obs obs : constraints)
        {
            boolean ok = false;

            for (Alt alt : obs.alts)
            {
                long regionSeed = (alt.regionX * SeedCrackMath.REGION_X_MULT
                        + alt.regionZ * SeedCrackMath.REGION_Z_MULT
                        + candidate + alt.salt) & SeedCrackMath.MASK;
                long state = regionSeed ^ SeedCrackMath.MULTIPLIER;

                long s1 = (state * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & SeedCrackMath.MASK;
                long n1 = s1 >>> 17;
                long s2 = (s1 * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & SeedCrackMath.MASK;
                long n2 = s2 >>> 17;

                int ox;
                int oz;

                if (alt.triangular)
                {
                    ox = (SeedCrackMath.nextIntValue(n1, alt.bound) + SeedCrackMath.nextIntValue(n2, alt.bound)) / 2;
                    long s3 = (s2 * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & SeedCrackMath.MASK;
                    long n3 = s3 >>> 17;
                    long s4 = (s3 * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & SeedCrackMath.MASK;
                    long n4 = s4 >>> 17;
                    oz = (SeedCrackMath.nextIntValue(n3, alt.bound) + SeedCrackMath.nextIntValue(n4, alt.bound)) / 2;
                }
                else
                {
                    ox = SeedCrackMath.nextIntValue(n1, alt.bound);
                    oz = SeedCrackMath.nextIntValue(n2, alt.bound);
                }

                if (ox == alt.ox && oz == alt.oz)
                {
                    ok = true;
                    break;
                }
            }

            if (ok == false)
            {
                return false;
            }
        }

        return true;
    }
}
