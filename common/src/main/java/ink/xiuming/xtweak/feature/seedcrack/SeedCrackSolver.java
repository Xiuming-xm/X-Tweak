package ink.xiuming.xtweak.feature.seedcrack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * <b>种子破解的求解器</b> —— 后台线程里跑的纯计算。
 *
 * <h2>通道A：结构观测 → 有效种子的低 48 位</h2>
 *
 * <p>数学基础（全部由 1.21.11 字节码反推得出，见 {@link SeedCrackMath}）：</p>
 *
 * <pre>
 * seed_i = (regionX_i*A + regionZ_i*B + worldSeed + salt) mod 2^48   // A=341873128712, B=132897987541
 * state0_i = seed_i ^ MULT                                            // MULT=25214903917
 * n1_i = next(31) 之后的高 31 位
 * n2_i = 再 next(31) 之后的高 31 位
 * ox_i = nextInt(offset)  // 第一次
 * oz_i = nextInt(offset)  // 第二次
 * </pre>
 *
 * <p><b>关键性质</b>：把 48 位状态拆成「高 31 位 S」与「低 17 位」，
 * 低 17 位一旦定下，{@code n1} 就是 S 的<b>仿射函数</b>
 * （{@code n1 = (S * 1603071501 + c) mod 2^31}，系数是奇数 ⇒ 双射）。
 * 于是可以<b>按观测筛</b>而不是无脑枚举 2^48。</p>
 *
 * <p><b>代价</b>：外层枚举低 17 位（2^17 种），内层枚举第一条观测的
 * {@code next(31)} 取值（2^31/offset 种）⇒ 最坏约 {@code 2^48/offset} 次候选。
 * 这是<b>纯暴力</b>，没有用格攻击（LattiCG 之类）—— 观测足够多时
 * （同一类型的结构 ≥ 3 个，且都在不同区域格）每个 B 的存活候选会骤降到个位数，
 * 但<b>枚举本身的量级不会变</b>。所以本通道被设计成「可中断、带时间预算、
 * 有进度」的长任务，而不是「一键出结果」。</p>
 *
 * <h2>通道C：低 48 位 → 完整 64 位</h2>
 *
 * <p>高 16 位有 65536 种可能。对每个候选 × 每个高 16 位，算出 64 位种子，
 * 再和「服务端在登录包里下发的种子值」比对（原文值与 SHA-256 两种都试）。
 * 这是把 48 位补成 64 位的唯一可靠途径（除非能拿到群系前向模拟通道）。</p>
 */
public final class SeedCrackSolver
{
    /** 进度回调。 */
    public interface Progress
    {
        /**
         * @param done    已完成的单位数
         * @param total   总单位数（未知时给 0）
         * @param message 当前阶段说明
         */
        void onProgress(long done, long total, String message);
    }

    /** 求解结果。 */
    public static final class Result
    {
        /** 命中的 48 位候选（低 48 位）。 */
        public final List<Long> candidates48 = new ArrayList<>();

        /** 命中的 64 位候选（经 seed 值终审确认）。 */
        public final List<Long> candidates64 = new ArrayList<>();

        /** 过程说明（用于聊天栏/日志）。 */
        public final List<String> notes = new ArrayList<>();

        /** 是否被取消。 */
        public boolean cancelled;
    }

    /** 取消标志。 */
    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    /** 已完成的单位数（进度）。 */
    private final AtomicLong progress = new AtomicLong();

    /** 请求取消。 */
    public void cancel()
    {
        cancelled.set(true);
    }

    /** 是否已取消。 */
    public boolean isCancelled()
    {
        return cancelled.get();
    }

    /** 当前进度。 */
    public long progress()
    {
        return progress.get();
    }

    // ==================================================================
    // 通道A：结构观测 → 48 位候选
    // ==================================================================

    /**
     * 用一组同类型的结构观测，求有效种子的低 48 位。
     *
     * @param observations 观测（必须是<b>同一个结构集</b>的）
     * @param type         结构集参数
     * @param budgetMillis 时间预算（毫秒）；到点就停，返回已找到的候选
     * @param callback     进度回调（可空）
     * @return 求解结果
     */
    public Result solveStructureSeed(List<SeedCrackObservations.StructureObservation> observations,
            StructureSets.Type type, long budgetMillis, Progress callback)
    {
        Result result = new Result();
        int offset = type.offset();

        if (observations.size() < 2)
        {
            result.notes.add("同类型结构观测只有 " + observations.size()
                    + " 个，至少要 2 个（且在不同区域格）才能开始求解");

            return result;
        }

        if (type.spread != StructureSets.Spread.LINEAR)
        {
            result.notes.add("结构集 " + type.id + " 是三角分布，两次 nextInt 的中间值不可观测，无法做约束求解");

            return result;
        }

        // ---- 预计算每个观测的常量 ----
        int count = observations.size();
        int[] regionX = new int[count];
        int[] regionZ = new int[count];
        int[] ox = new int[count];
        int[] oz = new int[count];
        long[] kHi = new long[count];
        long[] kLo = new long[count];

        for (int i = 0; i < count; i++)
        {
            SeedCrackObservations.StructureObservation observation = observations.get(i);
            int[] region = StructureSets.regionOf(observation.chunkX, observation.chunkZ, type);
            int[] offsets = StructureSets.offsetsOf(observation.chunkX, observation.chunkZ, type);

            regionX[i] = region[0];
            regionZ[i] = region[1];
            ox[i] = offsets[0];
            oz[i] = offsets[1];

            long k = (region[0] * SeedCrackMath.REGION_X_MULT
                    + region[1] * SeedCrackMath.REGION_Z_MULT
                    + type.salt) & SeedCrackMath.MASK;

            kHi[i] = (k >>> 17) & 0x7FFFFFFFL;
            kLo[i] = k & 0x1FFFFL;
        }

        // ---- 外层枚举低 17 位，内层枚举第一条观测的 next(31) ----
        long start = System.currentTimeMillis();
        long total = 1L << 17;
        long km = SeedCrackMath.HIGH_MULTIPLIER;
        int multHigh = SeedCrackMath.MULT_HIGH;
        int multLow = SeedCrackMath.MULT_LOW;

        // 第一条观测的 next(31) 取值集合
        long lo = SeedCrackMath.nextIntLowerBound(ox[0], offset);
        long hi = SeedCrackMath.nextIntUpperBound(ox[0], offset);
        long step = SeedCrackMath.nextIntStep(offset);

        for (long b17 = 0; b17 < total; b17++)
        {
            if (cancelled.get())
            {
                result.cancelled = true;
                break;
            }

            if (((b17 & 0x3FFL) == 0) && callback != null)
            {
                callback.onProgress(b17, total, "枚举低 17 位…");

                if (System.currentTimeMillis() - start > budgetMillis)
                {
                    result.notes.add("时间预算用尽，已停止（已找到 " + result.candidates48.size() + " 个候选）");

                    break;
                }
            }

            // 每个观测的低位常量（随 b17 变化）
            int[] d31First = new int[count];
            int[] d31Second = new int[count];

            for (int i = 0; i < count; i++)
            {
                long sum = kLo[i] + b17;
                long carry = (sum >>> 17) & 1L;
                long bLow = sum & 0x1FFFFL;
                long stateLow = bLow ^ multLow;
                long d = (stateLow * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & SeedCrackMath.MASK;
                long d17 = d & 0x1FFFFL;

                d31First[i] = (int) (d >>> 17);
                d31Second[i] = (int) highContribution(d17);
            }

            for (long n1 = lo; n1 < hi; n1 += step)
            {
                if (cancelled.get())
                {
                    result.cancelled = true;
                    break;
                }

                int s0 = SeedCrackMath.invertHigh((int) n1, d31First[0]);
                long a31 = ((s0 ^ multHigh) - kHi[0] - carryOf(kLo[0], b17)) & 0x7FFFFFFFL;

                // 第一条观测的第二个 nextInt
                long n2 = (n1 * km + d31Second[0]) & 0x7FFFFFFFL;

                if (SeedCrackMath.nextIntValue(n2, offset) != oz[0])
                {
                    continue;
                }

                // 其余观测
                boolean ok = true;

                for (int i = 1; i < count; i++)
                {
                    long sum = kLo[i] + b17;
                    long carry = (sum >>> 17) & 1L;

                    int si = (int) (((a31 + kHi[i] + carry) & 0x7FFFFFFFL) ^ multHigh);
                    long n1i = (si * km + d31First[i]) & 0x7FFFFFFFL;

                    if (SeedCrackMath.nextIntValue(n1i, offset) != ox[i])
                    {
                        ok = false;
                        break;
                    }

                    long n2i = (n1i * km + d31Second[i]) & 0x7FFFFFFFL;

                    if (SeedCrackMath.nextIntValue(n2i, offset) != oz[i])
                    {
                        ok = false;
                        break;
                    }
                }

                if (ok)
                {
                    long candidate = ((a31 << 17) | b17) & SeedCrackMath.MASK;

                    if (result.candidates48.contains(candidate) == false)
                    {
                        result.candidates48.add(candidate);
                    }
                }
            }
        }

        progress.set(total);
        result.notes.add("结构通道：候选 " + result.candidates48.size() + " 个"
                + "（用时 " + (System.currentTimeMillis() - start) + " ms）");

        return result;
    }

    /** 低 17 位对高 31 位贡献的常数项（{@code next(31)} 展开式里的 c）。 */
    private static long highContribution(long low17)
    {
        long d = (low17 * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & SeedCrackMath.MASK;

        return d >>> 17;
    }

    /** {@code kLo + b17} 是否产生进位（进位会加到高 31 位上）。 */
    private static long carryOf(long kLo, long b17)
    {
        return ((kLo + b17) >>> 17) & 1L;
    }

    // ==================================================================
    // 通道C：48 位 → 64 位（用服务端下发的种子值终审）
    // ==================================================================

    /**
     * 用「服务端在登录包里下发的种子值」给 48 位候选补齐高 16 位。
     *
     * <p>比对两种形式：原文值，以及 {@code SHA-256(long)} 的前 8 字节（大端）。
     * 到底服务端下发的是哪一种，必须实测确认 —— 需求文档明确要求「不要直接抄
     * 别人的实现」，所以这里两种都试，命中后标注是哪一种。</p>
     */
    public Result completeHighBits(List<Long> candidates48, Long serverSeed)
    {
        Result result = new Result();

        if (serverSeed == null)
        {
            result.notes.add("没有采到服务端下发的种子值，无法补高 16 位"
                    + "（需要先进一次服务器，登录/重生包里才有）");

            return result;
        }

        if (candidates48.isEmpty())
        {
            result.notes.add("没有 48 位候选");

            return result;
        }

        long target = serverSeed;
        int foundRaw = 0;
        int foundHash = 0;

        for (long low48 : candidates48)
        {
            for (int high = 0; high < 65536; high++)
            {
                long full = ((long) high << 48) | (low48 & SeedCrackMath.MASK);
                long[] fingerprints = SeedCrackMath.seedFingerprints(full);

                if (fingerprints[0] == target)
                {
                    result.candidates64.add(full);
                    ++foundRaw;
                }
                else if (fingerprints[1] == target)
                {
                    result.candidates64.add(full);
                    ++foundHash;
                }
            }
        }

        result.notes.add("种子值终审：命中 " + result.candidates64.size() + " 个"
                + "（原文值匹配 " + foundRaw + "，SHA-256 匹配 " + foundHash + "）");

        return result;
    }

    // ==================================================================
    // 正向验证：给定种子 → 预测结构位置 → 与观测比对
    // ==================================================================

    /**
     * 给定一个 64 位种子，算出各结构集在该区域格里的预测位置，
     * 与已有观测比对，报告命中/不命中。
     *
     * <p>这个方向的计算量是常数级（每个观测几次 LCG 步），所以
     * <b>可以立刻验证一个猜测的种子</b>，也可以用来发现
     * 「服务端的 spacing / salt 被改过」。</p>
     */
    public Result verifySeed(long worldSeed64)
    {
        Result result = new Result();
        Map<String, Integer> matched = new LinkedHashMap<>();
        Map<String, Integer> mismatched = new LinkedHashMap<>();

        for (SeedCrackObservations.StructureObservation observation : SeedCrackObservations.structures())
        {
            for (StructureSets.Type type : StructureSets.all())
            {
                int[] region = StructureSets.regionOf(observation.chunkX, observation.chunkZ, type);
                int[] predicted = StructureSets.predictOffsets(worldSeed64, region[0], region[1], type);

                if (predicted == null)
                {
                    continue;
                }

                int[] actual = StructureSets.offsetsOf(observation.chunkX, observation.chunkZ, type);

                if (predicted[0] == actual[0] && predicted[1] == actual[1])
                {
                    matched.merge(type.id, 1, Integer::sum);
                }
                else
                {
                    mismatched.merge(type.id, 1, Integer::sum);
                }
            }
        }

        int best = 0;
        String bestType = null;

        for (Map.Entry<String, Integer> entry : matched.entrySet())
        {
            if (entry.getValue() > best)
            {
                best = entry.getValue();
                bestType = entry.getKey();
            }
        }

        result.notes.add("正向验证：种子 " + worldSeed64
                + " 命中 " + best + " 条结构观测"
                + (bestType == null ? "" : "（最可能类型：" + bestType + "）"));

        if (best == 0)
        {
            result.notes.add("一条都没命中：这个种子与观测不自洽"
                    + "（或服务端的 spacing / salt 被改过）");
        }

        return result;
    }

    /**
     * 反推某个观测对应的结构集 salt（MCeed-A 的 "Find Feature Seeds" 思路）。
     *
     * <p>已知世界种子时，{@code salt = seed_i - regionX*A - regionZ*B - worldSeed}，
     * 于是「服务端把 salt 改成多少」可以直接算出来。多个观测算出的 salt
     * 若一致，就说明该结构集<b>没被混淆</b>；不一致说明被改过。</p>
     */
    public Result deriveSalt(long worldSeed64)
    {
        Result result = new Result();
        Map<String, Long> salts = new LinkedHashMap<>();
        boolean conflict = false;

        for (SeedCrackObservations.StructureObservation observation : SeedCrackObservations.structures())
        {
            for (StructureSets.Type type : StructureSets.all())
            {
                int[] region = StructureSets.regionOf(observation.chunkX, observation.chunkZ, type);
                long base = (region[0] * SeedCrackMath.REGION_X_MULT
                        + region[1] * SeedCrackMath.REGION_Z_MULT) & SeedCrackMath.MASK;
                long salt = (base + (worldSeed64 & SeedCrackMath.MASK) - type.salt) & SeedCrackMath.MASK;

                Long known = salts.get(type.id);

                if (known == null)
                {
                    salts.put(type.id, salt);
                }
                else if (known.longValue() != salt)
                {
                    conflict = true;
                }
            }
        }

        int shown = 0;

        for (Map.Entry<String, Long> entry : salts.entrySet())
        {
            if (shown++ >= 6)
            {
                break;
            }

            result.notes.add("结构集 " + entry.getKey() + " 推出的 salt = " + entry.getValue());
        }

        result.notes.add(conflict
                ? "同一结构集的不同观测推出了不同的 salt ⇒ 服务端改过 salt（观测已能区分）"
                : "同一结构集的不同观测推出的 salt 一致");

        return result;
    }
}
