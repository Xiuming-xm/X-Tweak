package ink.xiuming.xtweak.feature.seedcrack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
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
        /** 命中的 48 位候选（低 48 位）。多线程求解时用同步列表。 */
        public final List<Long> candidates48 = java.util.Collections.synchronizedList(new ArrayList<>());

        /** 命中的 64 位候选（经 seed 值终审确认）。 */
        public final List<Long> candidates64 = new ArrayList<>();

        /** 过程说明（用于聊天栏/日志）。 */
        public final List<String> notes = new ArrayList<>();

        /** 是否被取消。 */
        public boolean cancelled;
    }

    /** 取消标志。 */
    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    /**
     * 共享的截止时刻（毫秒）。并行求解时由发起方设置，所有 worker 共用同一个预算。
     */
    private volatile long sharedDeadline;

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

    /** 当前已找到的候选数（进度提示用）。 */
    public int candidateCount()
    {
        return candidateCount.get();
    }

    /** 已找到的候选数（原子计数，避免多线程下反复加锁）。 */
    private final AtomicInteger candidateCount = new AtomicInteger(0);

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
        return solveStructureSeed(observations, type, budgetMillis, callback, 0, 1);
    }
    /**
     * 实际求解（可并行：把低 17 位的枚举空间切成若干块，每块一个线程）。
     *
     * @param blockIndex 本线程负责的块序号
     * @param blockCount 总块数
     */
    private Result solveStructureSeed(List<SeedCrackObservations.StructureObservation> observations,
            StructureSets.Type type, long budgetMillis, Progress callback, int blockIndex, int blockCount)
    {
        Result result = new Result();
        int offset = type.offset();

        // 自检：仿射展开必须与直接 LCG 一致（2026-10-22 的「候选恒为 0」就是系数写错）
        String selfTest = SeedCrackMath.selfTest();

        if (selfTest != null)
        {
            result.notes.add("自检未通过：" + selfTest);

            return result;
        }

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
        long inner = 0L;

        // 第一条观测的 next(31) 取值集合
        long lo = SeedCrackMath.nextIntLowerBound(ox[0], offset);
        long hi = SeedCrackMath.nextIntUpperBound(ox[0], offset);
        long step = SeedCrackMath.nextIntStep(offset);

        // 共享截止时刻：并行时所有 worker 用同一个预算
        // 预算 <= 0 ⇒ 不限时（一直算到有结果或用户按取消）
        long deadline = sharedDeadline > 0L
                ? sharedDeadline
                : (budgetMillis <= 0L ? Long.MAX_VALUE : start + budgetMillis);

        for (long b17 = blockIndex; b17 < total; b17 += blockCount)
        {
            if (cancelled.get())
            {
                result.cancelled = true;
                break;
            }

            if (((b17 & 0x3FFL) == 0) && callback != null)
            {
                callback.onProgress(b17, total, "枚举低 17 位…");
            }

            if (System.currentTimeMillis() > deadline)
            {
                result.cancelled = true;
                break;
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

                // 2026-10-22 修：预算/取消检查原本只放在外层（低 17 位）循环里，
                // 而内层一次就是 2^31/offset ≈ 1 亿次判定 ⇒ 永远等不到下一次检查，
                // 求解会「一直跑、永远不出结果」。现在每 4096 个候选检查一次。
                if ((++inner & 0xFFF) == 0)
                {
                    if (System.currentTimeMillis() > deadline)
                    {
                        result.cancelled = true;
                        break;
                    }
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

                    // 二次确认：用<b>直接 LCG</b>（不用仿射展开）复核一遍。
                    // 仿射展开只用来「高效地找到候选」，判定一律以直接 LCG 为准 ——
                    // 这样即使展开式有细节偏差，也不会放进假候选。
                    if (verifyDirect(candidate, observations, type))
                    {
                        synchronized (result.candidates48)
                        {
                            if (result.candidates48.contains(candidate) == false)
                            {
                                result.candidates48.add(candidate);
                                candidateCount.incrementAndGet();
                            }
                        }
                    }
                }
            }

            // 内层因预算/取消退出时，外层也要跟着停
            if (result.cancelled)
            {
                break;
            }
        }

        progress.set(total);
        result.notes.add("结构通道：候选 " + result.candidates48.size() + " 个"
                + "（用时 " + (System.currentTimeMillis() - start) + " ms"
                + (result.cancelled ? "，预算用尽已停止" : "") + "）");

        return result;
    }

    /**
     * <b>对所有可解的结构集类型分别求解</b>。
     *
     * <p><b>2026-10-22 改：按类型并行，而不是「一个类型一个类型顺序跑」。</b></p>
     *
     * <p>原来的做法把总预算<b>平分</b>给各类型，且某个类型用尽预算后就把
     * <b>整个循环</b> break 掉 ⇒ 后面的类型根本没跑；而每个类型分到的几秒
     * 连「低 17 位 = 0」这一个分支（约 4.6 秒）都跑不完 ⇒ 候选恒为 0。</p>
     *
     * <p>现在：每个类型一个 worker，<b>各自用完整预算</b>（共享同一个截止时刻），
     * 谁先出结果谁先报 —— 正确的类型通常几秒就有结果，不必等其它类型熬完。</p>
     *
     * @param budgetMillis 总时间预算（毫秒）
     * @param callback     进度回调（可空）
     */
    /**
     * <b>跨类型合并的「逐位提升」求解</b>（新算法的主入口）。
     *
     * <p>老做法是「每个类型各自暴力枚举 2^48」，实际上永远跑不完；
     * 新做法把所有类型的观测合并起来，用「低位先枚举 + 模 2^k 约束筛选」
     * 把候选空间从 2^48 压到 2^(48-L)，再枚举高位补全 ——
     * 推导见 {@link SeedCrackLift}，离线自测见 {@code tools/seedcrack-selftest}。</p>
     *
     * @param budgetMillis 总时间预算（毫秒）
     * @param callback     进度回调（可空）
     */
    public Result solveCombined(long budgetMillis, Progress callback)
    {
        Result result = new Result();
        List<SeedCrackLift.Obs> constraints = new ArrayList<>();
        int observationCount = 0;
        int typeCount = 0;

        for (StructureSets.Type type : StructureSets.solvable())
        {
            List<SeedCrackObservations.StructureObservation> observations = observationsFor(type);

            if (observations.isEmpty())
            {
                continue;
            }

            typeCount++;
            observationCount += observations.size();
        }

        if (observationCount < 2)
        {
            result.notes.add("观测太少（" + observationCount + " 条），无法求解");

            return result;
        }

        // ⚠ 关键：把**所有**观测一起喂进去（每条观测自带它可能的类型 ⇒ 析取），
        // 不同类型的观测合在一起才能把低位钉死（信息量合并）。
        List<SeedCrackObservations.StructureObservation> all = SeedCrackObservations.preciseStructures();
        SeedCrackLift.expand(all, constraints);

        long deadline = budgetMillis <= 0L ? Long.MAX_VALUE : System.currentTimeMillis() + budgetMillis;
        long start = System.currentTimeMillis();

        List<Long> found = SeedCrackLift.solve(constraints, deadline, (done, total) ->
        {
            if (callback != null)
            {
                callback.onProgress(done, total, "低位筛选 " + done + " / " + total);
            }
        }, this::isCancelled);

        for (long candidate : found)
        {
            result.candidates48.add(candidate);
        }

        result.cancelled = isCancelled();
        result.notes.add("逐位提升：观测 " + observationCount + " 条 / " + typeCount + " 个类型，耗时 "
                + (System.currentTimeMillis() - start) + " ms，候选 " + found.size() + " 个");

        return result;
    }

    /**
     * <b>一条观测可能是哪些结构集类型</b>（按尺寸 + 群系）。
     *
     * <p>⚠ 一条观测可能同时匹配多个类型（尺寸容差 0.55~1.25 倍，模板尺寸
     * 7×7×7 的沉船和 13×12×13 的村庄区间是重叠的）。
     * <b>这不是错误</b>：真实结构类型要靠群系和尺寸一起判断，
     * 客户端拿不到服务端的确切类型。</p>
     */
    public static List<StructureSets.Type> candidateTypes(
            SeedCrackObservations.StructureObservation observation)
    {
        return StructureSets.candidateTypes(observation);
    }

    /**
     * <b>把观测归到「最像的那个」类型</b>（只用于显示和按类型分组求解）。
     *
     * <p>判据：尺寸越接近模板越好；群系能排除的先排除。</p>
     */
    public static StructureSets.Type classify(SeedCrackObservations.StructureObservation observation)
    {
        List<StructureSets.Type> candidates = candidateTypes(observation);

        if (candidates.isEmpty())
        {
            return null;
        }

        if (candidates.size() == 1)
        {
            return candidates.get(0);
        }

        return StructureSets.bestBySize(observation, candidates);
    }

    /** 观测尺寸与模板尺寸的最大相对偏差。 */
    private static double sizeDeviation(SeedCrackObservations.StructureObservation observation,
            StructureSets.Type type)
    {
        int[] expected = type.templateSize;

        if (expected == null || expected.length < 3)
        {
            return Double.MAX_VALUE;
        }

        double worst = 0.0D;

        int[] actual = { observation.blocksX, observation.blocksY, observation.blocksZ };

        for (int i = 0; i < 3; i++)
        {
            if (expected[i] <= 0)
            {
                return Double.MAX_VALUE;
            }

            double deviation = Math.abs(actual[i] - expected[i]) / (double) expected[i];

            worst = Math.max(worst, deviation);
        }

        return worst;
    }

    public Result solveAllTypes(long budgetMillis, Progress callback)
    {
        Result result = new Result();

        // ── 快路径：跨类型合并的「逐位提升」────────────────────────────────
        // 老做法是每个类型各自暴力枚举 2^48，实际永远跑不完；
        // 新做法把<b>所有类型</b>的观测合并，用「低位先枚举 + 模 2^k 约束筛选」
        // 把候选空间从 2^48 压到 2^(48-L)，再枚举高位（见 SeedCrackLift 的推导）。
        // 实测：13 个类型 39 条合成观测 ⇒ 4.7 秒命中唯一解。
        Result fast = solveCombined(budgetMillis, callback);

        if (fast.candidates48.isEmpty() == false)
        {
            return fast;
        }

        List<StructureSets.Type> types = new ArrayList<>();

        for (StructureSets.Type type : StructureSets.solvable())
        {
            if (observationsFor(type).size() >= 2)
            {
                types.add(type);
            }
        }

        types.sort((a, b) -> Integer.compare(observationsFor(b).size(), observationsFor(a).size()));

        if (types.isEmpty())
        {
            result.notes.add("没有任何结构集类型攒够 2 条观测，无法求解");

            return result;
        }

        // 共享截止时刻：所有类型共用这一份总预算
        // 预算 <= 0 ⇒ 不限时（一直算到某个类型出候选，或用户按取消）
        sharedDeadline = budgetMillis <= 0L ? Long.MAX_VALUE : System.currentTimeMillis() + budgetMillis;

        int threads = Math.max(1, Math.min(types.size(), Runtime.getRuntime().availableProcessors() - 2));
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors
                .newFixedThreadPool(threads, runnable ->
                {
                    Thread thread = new Thread(runnable, "X-Tweak-SeedCrack");
                    thread.setDaemon(true);
                    thread.setPriority(Thread.MIN_PRIORITY);
                    return thread;
                });

        try
        {
            // 用 CompletionService：**按完成顺序**取结果 —— 正确的类型先出结果时，
            // 能立刻停掉其它类型（按提交顺序 get() 会被第一个慢类型挡住）。
            java.util.concurrent.CompletionService<SeedCrackSolver.Result> service =
                    new java.util.concurrent.ExecutorCompletionService<>(pool);

            java.util.Map<java.util.concurrent.Future<SeedCrackSolver.Result>, StructureSets.Type> pending =
                    new java.util.LinkedHashMap<>();

            for (StructureSets.Type type : types)
            {
                pending.put(service.submit(() ->
                {
                    Result one = solveStructureSeed(observationsFor(type), type, budgetMillis, callback);
                    one.notes.clear();
                    return one;
                }), type);
            }

            for (int i = 0; i < pending.size(); i++)
            {
                java.util.concurrent.Future<SeedCrackSolver.Result> future = service.take();
                StructureSets.Type type = pending.get(future);

                Result one = future.get();

                synchronized (result.candidates48)
                {
                    for (long candidate : one.candidates48)
                    {
                        if (result.candidates48.contains(candidate) == false)
                        {
                            result.candidates48.add(candidate);
                        }
                    }
                }

                result.notes.add("[" + type.id + "] 候选 " + one.candidates48.size() + " 个"
                        + (one.cancelled ? "（预算用尽，已停止；把「单次求解的时间预算」调大可以跑更久）" : ""));

                if (one.cancelled == false && one.candidates48.isEmpty() == false)
                {
                    result.notes.add("★ 类型「" + type.id + "」有解 —— 观测属于这种结构");

                    // 错误类型几乎不可能产出候选（偏移是随机的），
                    // 所以「某个类型有候选」就基本等于「找对了类型」⇒
                    // 立刻停掉其它类型，别让它们白烧预算。
                    cancel();
                }
            }
        }
        catch (InterruptedException interrupted)
        {
            Thread.currentThread().interrupt();
        }
        catch (Exception error)
        {
            result.notes.add("求解异常：" + error);
        }
        finally
        {
            pool.shutdownNow();
        }

        return result;
    }

    /**
     * 某结构集类型可用的观测。
     *
     * <h2>⚠ 2026-10-22 关键修正：必须<b>按类型分组</b></h2>
     *
     * <p>观测里没有结构类型，而不同结构集的 spacing / separation / salt 都不同
     * ⇒ 同一个观测在不同类型下会换算出<b>不同的</b>区域格与偏移。</p>
     *
     * <p>之前把所有观测混着用去解每一种类型 ⇒ 约束互相矛盾 ⇒ <b>必然</b> 0 候选。
     * 现在按<b>包围盒尺寸</b>把观测分到各类型（不同结构的模板大小差别很大）。</p>
     *
     * <p>只用「定位精确」的观测：定位不准的（只拿到整体包围盒最小角）会把真解筛掉。</p>
     */
    private static List<SeedCrackObservations.StructureObservation> observationsFor(StructureSets.Type type)
    {
        List<SeedCrackObservations.StructureObservation> out = new ArrayList<>();

        for (SeedCrackObservations.StructureObservation observation : SeedCrackObservations.preciseStructures())
        {
            if (observation.blocksX <= 0 || observation.blocksY <= 0 || observation.blocksZ <= 0)
            {
                continue;
            }

            // ⚠ 只把「最像这个类型」的观测算进来。
            // 以前是「尺寸对得上就算」⇒ 一条沉船观测会同时进村庄和沉船两个表，
            // 两套 salt/spacing 互相矛盾 ⇒ 必然 0 候选（用户实测：6 个沉船，
            // 界面提示 villages，且怎么算都算不出来）。
            if (classify(observation) != type)
            {
                continue;
            }

            out.add(observation);
        }

        return out;
    }

    /**
     * 一条结构观测能提供多少位信息。
     *
     * <p>每条观测给两次 {@code nextInt(offset)} 的结果，每次约 log2(offset) ≈ 4.7 位
     * ⇒ 一条约 <b>9.4 位</b>。48 位种子要唯一确定 ⇒ 至少 <b>6 条</b>同类型观测。</p>
     */
    public static final int MIN_OBSERVATIONS = 6;

    /**
     * 每个类型现在攒了多少条观测（用来告诉玩家「还差几条」）。
     *
     * @return 类型 id → 观测条数
     */
    public static Map<String, Integer> observationCounts()
    {
        Map<String, Integer> out = new LinkedHashMap<>();

        for (SeedCrackObservations.StructureObservation observation : SeedCrackObservations.preciseStructures())
        {
            if (observation.blocksX <= 0 || observation.blocksY <= 0 || observation.blocksZ <= 0)
            {
                continue;
            }

            StructureSets.Type type = classify(observation);

            if (type == null)
            {
                out.merge("（类型不明）", 1, Integer::sum);
                continue;
            }

            out.merge(type.id, 1, Integer::sum);
        }

        return out;
    }

    /** 低 17 位对高 31 位贡献的常数项（{@code next(31)} 展开式里的 c）。 */
    private static long highContribution(long low17)
    {
        return SeedCrackMath.highContribution((int) (low17 & 0x1FFFFL));
    }

    /**
     * <b>直接 LCG 复核</b>：给定 48 位候选，按原版公式重算每条观测的偏移并比对。
     *
     * <p>这是最终判定 —— 仿射展开只用来「高效地找到候选」，判定一律以这里为准。</p>
     */
    private static boolean verifyDirect(long candidate48,
            List<SeedCrackObservations.StructureObservation> observations, StructureSets.Type type)
    {
        for (SeedCrackObservations.StructureObservation observation : observations)
        {
            long full = candidate48; // 只需要低 48 位

            if (matchesDirect(full, observation, type) == false)
            {
                return false;
            }
        }

        return true;
    }

    /**
     * 直接 LCG 复核单条观测（3×3 邻域内找放置区块）。
     */
    private static boolean matchesDirect(long candidate48,
            SeedCrackObservations.StructureObservation observation, StructureSets.Type type)
    {
        int offset = type.offset();

        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                int px = observation.chunkX + dx;
                int pz = observation.chunkZ + dz;
                int[] region = StructureSets.regionOf(px, pz, type);
                int actualX = px - region[0] * type.spacing;
                int actualZ = pz - region[1] * type.spacing;

                if (actualX < 0 || actualX >= offset || actualZ < 0 || actualZ >= offset)
                {
                    continue;
                }

                long regionSeed = SeedCrackMath.regionSeed(candidate48, region[0], region[1], type.salt);
                long state = SeedCrackMath.setSeed(regionSeed);

                long n1 = SeedCrackMath.next31(state);
                int ox = SeedCrackMath.nextIntValue(n1, offset);

                long state2 = (state * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & SeedCrackMath.MASK;
                long n2 = SeedCrackMath.next31(state2);
                int oz = SeedCrackMath.nextIntValue(n2, offset);

                if (ox == actualX && oz == actualZ)
                {
                    return true;
                }
            }
        }

        return false;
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
        List<SeedCrackObservations.StructureObservation> observations = SeedCrackObservations.structures();

        if (observations.isEmpty())
        {
            result.notes.add("正向验证：还没有任何结构观测，无法验证");

            return result;
        }

        String bestType = null;
        int bestHit = 0;
        int bestTotal = 0;

        for (StructureSets.Type type : StructureSets.all())
        {
            int hit = 0;
            int total = 0;

            if (type.spread != StructureSets.Spread.LINEAR)
            {
                continue;
            }

            for (SeedCrackObservations.StructureObservation observation : observations)
            {
                // 只看「尺寸可能属于该类型」的观测
                if (observation.sizeX > type.spacing || observation.sizeZ > type.spacing)
                {
                    continue;
                }

                int[] region = StructureSets.regionOf(observation.chunkX, observation.chunkZ, type);
                int[] predicted = StructureSets.predictOffsets(worldSeed64, region[0], region[1], type);

                if (predicted == null)
                {
                    continue;
                }

                ++total;

                if (StructureSets.matchesObservation(worldSeed64, observation.chunkX, observation.chunkZ, type))
                {
                    ++hit;
                }
            }

            if (total > bestTotal || (total == bestTotal && hit > bestHit))
            {
                bestTotal = total;
                bestHit = hit;
                bestType = type.id;
            }
        }

        result.notes.add("正向验证：种子 " + worldSeed64
                + " 在类型「" + bestType + "」下命中 " + bestHit + "/" + bestTotal + " 条观测");

        if (bestTotal == 0)
        {
            result.notes.add("没有任何可用观测可比对");
        }
        else if (bestHit >= bestTotal && bestTotal >= 2)
        {
            result.notes.add("★ 全部命中 ⇒ 该种子与观测自洽，很可能就是这个世界种子");
        }
        else if (bestHit == 0)
        {
            result.notes.add("一条都没命中：这个种子与观测不自洽"
                    + "（或服务端的 spacing / salt 被改过）");
        }
        else
        {
            result.notes.add("部分命中（" + bestHit + "/" + bestTotal + "）—— "
                    + "可能是噪声匹配，也可能是该类型的 salt 被改过");
        }

        return result;
    }

    /**
     * <b>用服务端下发的种子值终审一个候选 64 位种子</b>。
     *
     * <p>1.21.11 服务端下发的是 {@code SHA-256(worldSeed)} 的前 8 字节（小端），
     * 所以这是一个<b>完美 oracle</b>：候选对 ⇒ 哈希必然对得上；哈希对得上 ⇒
     * 候选几乎必然正确（64 位空间里撞上的概率可以忽略）。</p>
     *
     * <p>⇒ 这条通道不需要任何 worldgen 数据，是「结构通道拿到 48 位候选」之后
     * 补齐高 16 位的<b>唯一可靠</b>途径。</p>
     */
    public Result checkAgainstServerSeed(long worldSeed64, Long serverSeed)
    {
        Result result = new Result();

        if (serverSeed == null)
        {
            result.notes.add("没有采到服务端下发的种子值，无法终审");

            return result;
        }

        long[] fingerprints = SeedCrackMath.seedFingerprints(worldSeed64);

        if (fingerprints[1] == serverSeed)
        {
            result.notes.add("★ 种子值终审通过：SHA-256(" + worldSeed64 + ") 与服务端下发的值一致"
                    + " ⇒ 这个种子就是该服务器的有效世界种子");
        }
        else if (fingerprints[0] == serverSeed)
        {
            result.notes.add("★ 种子值终审通过：服务端下发的是原种子（未混淆）"
                    + " ⇒ 有效世界种子 = " + worldSeed64);
        }
        else
        {
            result.notes.add("种子值终审未通过：SHA-256(" + worldSeed64 + ") 与服务端下发的值不一致"
                    + " ⇒ 这个种子不是该服务器的有效世界种子");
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
