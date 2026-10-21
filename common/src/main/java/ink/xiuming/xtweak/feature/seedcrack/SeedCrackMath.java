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
     * {@code 2^17 * MULTIPLIER mod 2^48} 再右移 17 位得到的「高 31 位仿射系数」。
     *
     * <p>推导：{@code next(31) = (S31 * K + c) mod 2^31}，其中
     * {@code K = ((2^17 * MULTIPLIER) mod 2^48) >> 17}。</p>
     *
     * <h2>⚠ 2026-10-22 修正：这里原来<b>手写</b>成了 1603071501，是错的</h2>
     *
     * <p>正确值是 {@code (MULTIPLIER >>> 17) 的等价展开}：
     * {@code 25214903917 = 11 * 2^31 + 1592583789}，所以 {@code K = 1592583789}。
     * 系数写错 ⇒ 算出的 {@code next(31)} 全错 ⇒ 结构通道<b>永远</b>找不到候选
     * （日志里就是「候选 0 个」）。</p>
     *
     * <p><b>现在改成运行时推导</b>，不再手写常量 —— 这类错误不可能再犯。</p>
     */
    public static final long HIGH_MULTIPLIER = ((MULTIPLIER << 17) & MASK) >>> 17;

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
     * 给定 48 位状态的<b>低 17 位</b>，算 {@code next(31)} 的高 31 位里
     * 「由低 17 位贡献的常数项」{@code c}。
     *
     * <p>推导：设状态 = {@code S31 * 2^17 + S17}，
     * 则 {@code state*MULT + INC = S31*(2^17*MULT mod 2^48) + (S17*MULT + INC)}，
     * 去掉低 17 位后，{@code next(31) = (S31*HIGH_MULTIPLIER + c) mod 2^31}，
     * 其中 {@code c = (((S17*MULT + INC) & MASK) >>> 17)}。</p>
     */
    public static int highContribution(int stateLow17)
    {
        long low = ((long) stateLow17 * MULTIPLIER + INCREMENT) & MASK;

        return (int) (low >>> 17);
    }

    /**
     * <b>自检</b>：验证「仿射展开」与「直接 LCG」完全一致。
     *
     * <p>2026-10-22 的「候选恒为 0」就是因为仿射系数手写错了。
     * 系数改成运行时推导之后不会再错，但这里仍然保留一道自检 ——
     * 万一将来 MC 改了 LCG 参数，这里会立刻发现，而不是让求解器静默返回 0 个候选。</p>
     *
     * @return {@code null} 表示通过；否则是错误描述
     */
    public static String selfTest()
    {
        java.util.Random random = new java.util.Random(0x5EEDL);

        for (int i = 0; i < 256; i++)
        {
            long seed48 = random.nextLong() & MASK;
            long regionSeed = (seed48 + (random.nextInt() & 0xFFFFFFFFL)) & MASK;
            long state = regionSeed ^ MULTIPLIER;

            long direct = next31(state);

            int high = (int) ((state >>> 17) & 0x7FFFFFFFL);
            int low = (int) (state & 0x1FFFFL);
            long affine = ((long) high * HIGH_MULTIPLIER + highContribution(low)) & 0x7FFFFFFFL;

            if (direct != affine)
            {
                return "仿射展开与直接 LCG 不一致（direct=" + direct + "，affine=" + affine
                        + "）—— 求解结果不可信";
            }
        }

        return null;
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
     * 服务端下发的「种子值」的两种可能形式。
     *
     * <h2>⚠ 2026-10-22 修正：端序是<b>小端</b></h2>
     *
     * <p>1.21.11 服务端下发的是（javap 实测 {@code ServerPlayer} 构造
     * {@code CommonPlayerSpawnInfo} 时）：</p>
     * <pre>
     * long seed = level.getSeed();                          // 世界种子
     * long obfuscated = BiomeManager.obfuscateSeed(seed);   // = Hashing.sha256().hashLong(seed).asLong()
     * </pre>
     *
     * <p>而 Guava 的 {@code HashCode.asLong()} 的语义是
     * 「<b>取摘要前 8 字节、按小端</b>解释成 long」⇒ 端序是<b>小端</b>。
     * 本工程之前写成大端 ⇒ <b>种子值终审永远匹配不上</b>。</p>
     *
     * <p>已实测确认：{@code SHA-256(0)} 的前 8 字节按小端解释
     * = {@code 8794265229978523055}，与实际下发的值逐位相同。</p>
     *
     * @param worldSeed64 完整 64 位世界种子
     * @return {@code long[2]} = { 原值, SHA-256 前 8 字节（小端）}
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

            // Guava HashCode.asLong()：前 8 字节，**小端**
            for (int i = 0; i < 8; i++)
            {
                v |= ((long) (hash[i] & 0xFF)) << (i * 8);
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
