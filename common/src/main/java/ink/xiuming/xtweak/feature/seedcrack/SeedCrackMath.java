package ink.xiuming.xtweak.feature.seedcrack;

/**
 * <b>种子破解的数学内核</b> —— 1.21.11 原版 LCG 与哈希的<b>逐字节还原</b>。
 *
 * <h2>LCG（javap 实测 {@code LegacyRandomSource}）</h2>
 *
 * <pre>
 * setSeed(long seed):  this.seed = (seed ^ 25214903917L) &amp; 281474976710655L;
 * next(int bits):      this.seed = (this.seed * 25214903917L + 11L) &amp; 281474976710655L;
 *                      return (int)(this.seed &gt;&gt;&gt; (48 - bits));
 * </pre>
 *
 * <p>即 MC 自研的 {@code BaseRandom}：乘数 {@code 25214903917}、加数 {@code 11}、
 * 48 位状态（掩码 {@code 281474976710655} = 2^48-1），
 * 与 {@code java.util.Random} 数学等价，但 {@code setSeed} 多了一步「与乘数异或」。</p>
 *
 * <h2>结构 region 种子（javap 实测 {@code WorldgenRandom.setLargeFeatureWithSalt}）</h2>
 *
 * <pre>
 * long s = (long)regionX * 341873128712L + (long)regionZ * 132897987541L + worldSeed + (long)salt;
 * setSeed(s);
 * </pre>
 *
 * <h2>结构偏移（javap 实测 {@code RandomSpreadStructurePlacement.getPotentialStructureChunk}）</h2>
 *
 * <pre>
 * regionX = Math.floorDiv(chunkX, spacing);
 * regionZ = Math.floorDiv(chunkZ, spacing);
 * random.setLargeFeatureWithSalt(seed, regionX, regionZ, salt);
 * int offset = spacing - separation;
 * int ox = spreadType.evaluate(random, offset);   // LINEAR: nextInt(offset)
 * int oz = spreadType.evaluate(random, offset);   // LINEAR: nextInt(offset)
 * chunk  = (regionX * spacing + ox, regionZ * spacing + oz);
 * </pre>
 *
 * <p><b>注意</b>：区域索引用的是 {@code spacing}（不是 16），偏移范围是
 * {@code spacing - separation}，且「三角形」分布类型会连续取两次 {@code nextInt} 再相减
 * （结果可为负）。</p>
 */
public final class SeedCrackMath
{
    /** LCG 乘数。 */
    public static final long MULTIPLIER = 25214903917L;

    /** LCG 加数。 */
    public static final long INCREMENT = 11L;

    /** 48 位状态掩码。 */
    public static final long MASK = 281474976710655L;

    /** region 种子里 regionX 的系数。 */
    public static final long REGION_X_MULT = 341873128712L;

    /** region 种子里 regionZ 的系数。 */
    public static final long REGION_Z_MULT = 132897987541L;

    /**
     * {@code 2^17 * MULTIPLIER mod 2^48} = {@code 1603071501 * 2^17}。
     *
     * <p>推导：{@code MULTIPLIER = 11 * 2^31 + 1603071501}，
     * 所以 {@code 2^17 * MULTIPLIER mod 2^48 = 1603071501 * 2^17}。
     * 于是「取 48 位状态的低 17 位后，{@code next(31)} 的高 31 位
     * 等于 {@code (S31 * 1603071501 + c) mod 2^31}」——
     * <b>关于高 31 位是仿射的</b>，而 1603071501 是奇数 ⇒ 仿射映射是<b>双射</b>。
     * 这是本求解器能做到「按区间过滤」而不是「全 48 位暴力」的根基。</p>
     */
    public static final long HIGH_MULTIPLIER = 1603071501L;

    /** {@code MULTIPLIER} 的低 17 位（{@code setSeed} 异或用）。 */
    public static final int MULT_LOW = (int) (MULTIPLIER & 0x1FFFFL);

    /** {@code MULTIPLIER} 的高 31 位（{@code setSeed} 异或用）。 */
    public static final int MULT_HIGH = (int) (MULTIPLIER >>> 17);

    /** 2^48。 */
    public static final long TWO48 = 281474976710656L;

    private SeedCrackMath()
    {
    }

    /** {@code setSeed}：与乘数异或后取 48 位。 */
    public static long setSeed(long seed)
    {
        return (seed ^ MULTIPLIER) & MASK;
    }

    /** {@code next(bits)}：推进 LCG 并返回高位。 */
    public static long next(long state, int bits)
    {
        return ((state * MULTIPLIER + INCREMENT) & MASK) >>> (48 - bits);
    }

    /** {@code nextInt(bound)}（java.util.Random 语义）的取值区间下界。 */
    /**
     * {@code nextInt(bound)}（1.21.11 {@code BitRandomSource.nextInt} 的精确语义）。
     *
     * <p>javap 实测：2 的幂走「取高位」{@code (bound * next(31)) >> 31}；
     * 否则 {@code next(31) % bound}（拒绝采样的条件恒为假，永不触发）。</p>
     */
    public static int nextIntValue(long n31, int bound)
    {
        if (isPowerOfTwo(bound))
        {
            return (int) (((long) bound * n31) >> 31);
        }

        return (int) (n31 % bound);
    }

    /** bound 是否为 2 的幂。 */
    public static boolean isPowerOfTwo(int bound)
    {
        return (bound & (bound - 1)) == 0;
    }

    /**
     * 「{@code nextInt(bound) == value}」对 {@code next(31)} 的<b>取值下界</b>。
     *
     * <p>2 的幂时是连续区间的起点；非 2 的幂时是等差数列的起点
     * （{@code n31 = value + k * bound}）。</p>
     */
    public static long nextIntLowerBound(int value, int bound)
    {
        if (isPowerOfTwo(bound))
        {
            return ((long) value * 2147483648L + bound - 1L) / bound;
        }

        return value;
    }

    /** 「{@code nextInt(bound) == value}」对 {@code next(31)} 的<b>取值上界</b>（不含）。 */
    public static long nextIntUpperBound(int value, int bound)
    {
        if (isPowerOfTwo(bound))
        {
            return ((long) (value + 1) * 2147483648L + bound - 1L) / bound;
        }

        // 非 2 的幂时约束是「n31 % bound == value」，
        // 即 n31 ∈ {value, value+bound, value+2*bound, …}，一直到 2^31。
        // ⚠ 2026-10-22 修：这里原来返回 value+1，导致内层枚举只跑 1 个候选
        //   （整轮求解 22ms 就结束、候选恒为 0）。
        return 2147483648L;
    }

    /** 「{@code nextInt(bound) == value}」时 {@code next(31)} 的步长（非 2 的幂时为 bound，2 的幂时为 1）。 */
    public static long nextIntStep(int bound)
    {
        return isPowerOfTwo(bound) ? 1L : bound;
    }


    /**
     * 结构 region 种子：{@code regionX*A + regionZ*B + worldSeed + salt}。
     *
     * @param worldSeed48 世界种子的低 48 位
     */
    public static long regionSeed(long worldSeed48, int regionX, int regionZ, int salt)
    {
        return (regionX * REGION_X_MULT + regionZ * REGION_Z_MULT + worldSeed48 + salt) & MASK;
    }

    /**
     * {@code next(31)}：48 位状态推进一步后取高 31 位。
     */
    public static long next31(long state)
    {
        return next(state, 31);
    }

    /**
     * 给定 48 位状态的<b>高 31 位</b>，算 {@code next(31)} 的高 31 位里
     * 「由低 17 位贡献的常数项」{@code c31}。
     *
     * <p>推导：设状态 = {@code S31 * 2^17 + S17}，
     * 则 {@code state*MULT + INC = S31*(1603071501*2^17) + (S17*MULT + INC)}，
     * 去掉低 17 位后，{@code next(31) = (S31*1603071501 + c31) mod 2^31}，
     * 其中 {@code c31 = (((S17*MULT + INC) & MASK) >>> 17)}。</p>
     */
    public static int constant31(int stateLow17)
    {
        long low = ((long) stateLow17 * MULTIPLIER + INCREMENT) & MASK;

        return (int) (low >>> 17);
    }

    /**
     * 仿射映射 {@code n1 = (S31 * HIGH_MULTIPLIER + c31) mod 2^31} 的逆。
     *
     * @param n1    已知的 {@code next(31)} 高 31 位
     * @param c31  常数项
     * @return 对应的状态高 31 位
     */
    public static int invertHigh(int n1, int c31)
    {
        int diff = (n1 - c31) & 0x7FFFFFFF;

        return (int) (Integer.toUnsignedLong(diff) * invertOdd(HIGH_MULTIPLIER) & 0x7FFFFFFF);
    }

    /** 奇数模 2^31 的乘法逆元（扩展欧几里得）。 */
    private static long invertOdd(long odd)
    {
        // 牛顿迭代求 2^31 模逆：x_{k+1} = x_k * (2 - odd * x_k) mod 2^31
        long x = odd;

        for (int i = 0; i < 5; i++)
        {
            x = x * (2L - odd * x) & 0x7FFFFFFFL;
        }

        return x;
    }

    /**
     * 服务端下发的「种子值」的两种可能形式的哈希。
     *
     * <p>1.19+ 起登录包里的 seed 字段被改成了<b>哈希</b>，客户端拿不到原种子。
     * 到底是不是哈希、哈希算法是什么，需求文档明确要求「必须实测校准，不要直接抄」，
     * 所以这里<b>两种都算</b>：先按原值比，再按 SHA-256 比，命中后标注是哪一种。</p>
     *
     * @param worldSeed64 完整 64 位世界种子
     * @return {@code long[2]} = { 原值, SHA-256 前 8 字节（大端）}
     */
    public static long[] seedFingerprints(long worldSeed64)
    {
        long[] out = new long[2];

        out[0] = worldSeed64;

        try
        {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            digest.update(longToBytes(worldSeed64));
            byte[] hash = digest.digest();
            long v = 0L;

            for (int i = 0; i < 8; i++)
            {
                v = (v << 8) | (hash[i] & 0xFFL);
            }

            out[1] = v;
        }
        catch (Exception ignored)
        {
            out[1] = worldSeed64;
        }

        return out;
    }

    /** long → 8 字节大端（Guava {@code hashLong} 的写法）。 */
    public static byte[] longToBytes(long value)
    {
        byte[] out = new byte[8];

        for (int i = 0; i < 8; i++)
        {
            out[i] = (byte) (value >>> (56 - i * 8));
        }

        return out;
    }
}
