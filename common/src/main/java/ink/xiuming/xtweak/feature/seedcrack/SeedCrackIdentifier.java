package ink.xiuming.xtweak.feature.seedcrack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * <b>「扫方块认结构」</b> —— 用结构里的<b>方块指纹</b>判定它到底是哪种结构，并给出置信度。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>1.21.11 的调试包里<b>没有</b>结构类型（{@code DebugStructureInfo} 只有包围盒和
 * piece 列表），结构 JSON 里也<b>没有</b> size 字段 ⇒ 客户端只能靠
 * 「包围盒尺寸 + 群系」去猜类型，而尺寸容差很宽 ⇒ 容易猜错
 * （用户实测：6 个沉船被判成村庄，怎么算都算不出来）。</p>
 *
 * <p>但结构的<b>方块</b>是能看见的，而且不同结构的方块组合差别很大
 * （沉船有船板/木桶/蛛网/梯子，沙漠金字塔有雕纹砂岩/陶瓦/装饰陶罐…）⇒
 * 扫一遍方块就能认出来。</p>
 *
 * <h2>指纹表从哪来</h2>
 *
 * <ul>
 *   <li><b>自动提取</b>（{@code tools/structure-palette}）：从客户端 jar 的
 *       {@code data/minecraft/structure/**.nbt} 里读出模板的方块调色板
 *       ⇒ 原版权威数据。当前覆盖 14 种（村庄/古代城市/试炼室/冰屋/前哨站…）。</li>
 *   <li><b>手写补充</b>（{@code structure_palettes_extra.json}）：单块结构的模板
 *       （沉船/沙漠金字塔/丛林神庙/沼泽小屋/海底废墟/海底神殿）用的是
 *       <b>全局方块状态索引</b>，调色板不在文件里 ⇒ 离线提取不到，
 *       先按原版模板内容手写一份，权重标低（识别时更容易让位给群系判定）。</li>
 * </ul>
 *
 * <h2>置信度怎么算</h2>
 *
 * <p>每个方块的权重 = 「出现在多少种结构里」的倒数（越少见越有辨识度）。
 * 某个类型的得分 = 它调色板里、且本次观测到的方块的权重之和；
 * 置信度 = 最高分 ÷（最高分 + 第二高分）⇒ 差距越大越可信。</p>
 */
public final class SeedCrackIdentifier
{
    /** 一次识别的结果。 */
    public static final class Result
    {
        /** 认出的结构集 id（{@code null} = 没认出来）。 */
        public final String typeId;

        /** 置信度 0~1。 */
        public final double confidence;

        /** 观测到的方块种类数。 */
        public final int blockKinds;

        /** 观测到的方块总数。 */
        public final int blockCount;

        Result(String typeId, double confidence, int blockKinds, int blockCount)
        {
            this.typeId = typeId;
            this.confidence = confidence;
            this.blockKinds = blockKinds;
            this.blockCount = blockCount;
        }
    }

    /**
     * 指纹表：结构集 id → <b>模板列表</b>（每个模板一份方块集合）。
     *
     * <p>⚠ 2026-10-22 关键：<b>不能</b>把一个结构集的所有模板合并成一份调色板。
     * 村庄有 5 个变体、几十个 piece 模板，合并后有 164 种方块 ——
     * 连沉船才有的「木桶/去皮原木」都被算进去 ⇒ 任何场景它都能解释掉一大半
     * （实测：纯海洋都被认成村庄 56%）。</p>
     *
     * <p>⇒ 改成<b>按单个模板打分，取最匹配的那个</b>：村庄的某个具体 piece
     * 不可能包含沉船的方块 ⇒ 沉船只会被沉船自己的模板命中。</p>
     */
    private static volatile Map<String, List<Map<String, Double>>> tables;

    private SeedCrackIdentifier()
    {
    }

    /**
     * 载入指纹表（懒加载，一次）。
     */
    public static Map<String, List<Map<String, Double>>> tables()
    {
        Map<String, List<Map<String, Double>>> local = tables;

        if (local != null)
        {
            return local;
        }

        synchronized (SeedCrackIdentifier.class)
        {
            if (tables != null)
            {
                return tables;
            }

            local = new LinkedHashMap<>();

            loadInto(local, "/assets/xtweak/seedcrack/structure_palettes.json");
            loadInto(local, "/assets/xtweak/seedcrack/structure_palettes_extra.json");

            tables = local;

            return local;
        }
    }

    private static void loadInto(Map<String, List<Map<String, Double>>> target, String resource)
    {
        try (java.io.InputStream in = SeedCrackIdentifier.class.getResourceAsStream(resource))
        {
            if (in == null)
            {
                return;
            }

            com.google.gson.JsonObject root = com.google.gson.JsonParser
                    .parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();

            for (Map.Entry<String, com.google.gson.JsonElement> entry : root.entrySet())
            {
                // 跳过注释键（以 _ 开头）和非对象/数组值
                if (entry.getKey().startsWith("_")
                        || (entry.getValue().isJsonObject() == false
                        && entry.getValue().isJsonArray() == false))
                {
                    continue;
                }

                List<Map<String, Double>> palettes = new java.util.ArrayList<>();

                if (entry.getValue().isJsonArray())
                {
                    // 模板列表（自动提取的表）
                    for (com.google.gson.JsonElement paletteElement : entry.getValue().getAsJsonArray())
                    {
                        if (paletteElement.isJsonObject() == false)
                        {
                            continue;
                        }

                        Map<String, Double> palette = readPalette(paletteElement.getAsJsonObject());

                        if (palette.isEmpty() == false)
                        {
                            palettes.add(palette);
                        }
                    }
                }
                else
                {
                    // 单份调色板（手写补充的表）
                    Map<String, Double> palette = readPalette(entry.getValue().getAsJsonObject());

                    if (palette.isEmpty() == false)
                    {
                        palettes.add(palette);
                    }
                }

                if (palettes.isEmpty() == false)
                {
                    target.put(entry.getKey(), palettes);
                }
            }
        }
        catch (Exception | LinkageError ignored)
        {
            // 读不到就少一类指纹（不致命）
        }
    }

    private static Map<String, Double> readPalette(com.google.gson.JsonObject object)
    {
        Map<String, Double> palette = new LinkedHashMap<>();

        for (Map.Entry<String, com.google.gson.JsonElement> block : object.entrySet())
        {
            if (block.getKey().startsWith("_") || block.getValue().isJsonPrimitive() == false)
            {
                continue;
            }

            palette.put(block.getKey(), block.getValue().getAsDouble());
        }

        return palette;
    }

    /** 每个方块出现在多少种结构里（辨识度判据）。 */
    private static volatile Map<String, Integer> seen;

    /** 统计每个方块出现在多少种结构里。 */
    private static Map<String, Integer> seenCounts()
    {
        Map<String, Integer> local = seen;

        if (local != null)
        {
            return local;
        }

        synchronized (SeedCrackIdentifier.class)
        {
            if (seen != null)
            {
                return seen;
            }

            local = new HashMap<>();

            // ⚠ 数的是「**多少种结构**」而不是「多少个模板」：
            // 同一个方块在村庄的几十个 piece 模板里都出现 ⇒ 按模板数会把它算成「很常见」，
            // 于是最有辨识度的方块反而被过滤掉了。
            for (List<Map<String, Double>> palettes : tables().values())
            {
                java.util.Set<String> union = new java.util.HashSet<>();

                for (Map<String, Double> palette : palettes)
                {
                    union.addAll(palette.keySet());
                }

                for (String block : union)
                {
                    local.merge(block, 1, Integer::sum);
                }
            }

            seen = local;

            return local;
        }
    }

    /** 某个方块出现在多少种结构里。 */
    private static int seenCount(String block)
    {
        return seenCounts().getOrDefault(block, 1);
    }

    /**
     * 用观测到的方块直方图判定结构类型（不限候选类型）。
     */
    public static Result identify(Map<String, Integer> histogram)
    {
        return identify(histogram, null);
    }

    /**
     * 用观测到的方块直方图判定结构类型。
     *
     * <h2>打分口径（2026-10-22 按用户意见重写）</h2>
     *
     * <p><b>看的是「占比」，不是「命中了几种方块」。</b></p>
     *
     * <pre>
     * precision(T) = 这个地方有多少比例的方块是 T 该有的
     *              = Σ_{b ∈ 观测 ∩ P_T} count(b) / Σ_b count(b)
     * weighted(T)  = 同上，但按「辨识度」加权（terrain 类方块几乎不贡献）
     * score(T)     = 0.75·precision + 0.25·weighted
     * </pre>
     *
     * <p>为什么必须用占比：不同结构的调色板大小差一个数量级
     * （村庄 164 种、沉船十几种）⇒ 用「命中了多少种/多少权重」去比，
     * 调色板大的类型天然占便宜 ⇒ 海洋里也认成村庄。
     * 用占比之后，判据变成「<b>我看到的这一片，有多少是它该有的</b>」。</p>
     *
     * <p><b>群系不再当硬门槛</b>：原版的群系→结构映射是白名单，而白名单并不完整
     * （海洋里除了沉船/海底废墟/海底神殿，还可能有废弃传送门…）⇒
     * 拿它做过滤会把合法类型排除掉。群系只用来<b>显示</b>和同分时排序。</p>
     *
     * @param histogram    方块 id → 出现次数
     * @param allowedTypes 允许的类型（用户「扫描结构方式」里自己列的那些）；{@code null} = 不限
     * @return 识别结果
     */
    public static Result identify(Map<String, Integer> histogram, java.util.Collection<String> allowedTypes)
    {
        Map<String, List<Map<String, Double>>> local = tables();

        if (local.isEmpty() || histogram == null || histogram.isEmpty())
        {
            return new Result(null, 0.0D, 0, 0);
        }

        int totalCount = countAll(histogram);

        if (totalCount <= 0)
        {
            return new Result(null, 0.0D, 0, 0);
        }

        // ── 判据（2026-10-22 定稿）────────────────────────────────────
        //
        // ① 只看「有辨识度」的方块：出现在太多结构里的（terrain 类：水/沙/泥土/石头）
        //    不参与 —— 它们既不能证明是谁，又会稀释占比。
        // ② 占比 = 「这个类型能解释的有辨识度方块」 ÷「现场所有有辨识度方块」。
        //    分子分母都是同一批方块 ⇒ 不会因为谁的调色板大就通吃。
        // ③ 群系不参与（白名单不完整，会把合法类型排除掉）。
        int distinctLimit = Math.max(2, local.size() / 4);

        // 「有辨识度质量」：每个方块按**稀有度**（出现在多少种结构里）加权。
        //
        // 为什么必须加权：村庄和沉船**真的**共享很多方块（船板/箱子/梯子/圆石/玻璃）
        // ⇒ 光数「命中几个方块」根本分不开 ⇒ 但「木桶/蛛网/小船/活板门」这种
        // 只有沉船才有的方块，权重必须占大头（IDF 思想）。
        double massTotal = 0.0D;

        for (Map.Entry<String, Integer> entry : histogram.entrySet())
        {
            if (seenCount(entry.getKey()) > distinctLimit)
            {
                continue;
            }

            massTotal += entry.getValue() * idf(entry.getKey());
        }

        if (massTotal <= 0.0D)
        {
            // 这一片全是地形方块 ⇒ 没有可用证据 ⇒ 不认
            return new Result(null, 0.0D, histogram.size(), totalCount);
        }

        List<String> ranked = new ArrayList<>();
        List<Double> scores = new ArrayList<>();
        List<Integer> evidence = new ArrayList<>();

        for (Map.Entry<String, List<Map<String, Double>>> entry : local.entrySet())
        {
            if (allowedTypes != null && allowedTypes.isEmpty() == false
                    && allowedTypes.contains(entry.getKey()) == false)
            {
                continue;
            }

            // ★ 按**单个模板**打分，取最匹配的那个（不能把整个结构集的模板合并）
            double bestMass = 0.0D;
            int bestHits = 0;

            for (Map<String, Double> palette : entry.getValue())
            {
                double mass = 0.0D;
                int hits = 0;

                for (Map.Entry<String, Double> block : palette.entrySet())
                {
                    Integer count = histogram.get(block.getKey());

                    if (count == null || count <= 0)
                    {
                        continue;
                    }

                    if (seenCount(block.getKey()) > distinctLimit)
                    {
                        // 太常见 ⇒ 不算「有辨识度的方块」
                        continue;
                    }

                    mass += count * idf(block.getKey());
                    hits++;
                }

                if (mass > bestMass)
                {
                    bestMass = mass;
                    bestHits = hits;
                }
            }

            if (bestMass <= 0.0D)
            {
                continue;
            }

            ranked.add(entry.getKey());
            scores.add(bestMass / massTotal);
            evidence.add(bestHits);
        }

        if (ranked.isEmpty())
        {
            return new Result(null, 0.0D, histogram.size(), totalCount);
        }

        int best = 0;

        for (int i = 1; i < scores.size(); i++)
        {
            if (scores.get(i) > scores.get(best))
            {
                best = i;
            }
        }

        double bestScore = scores.get(best);
        double secondScore = 0.0D;

        for (int i = 0; i < scores.size(); i++)
        {
            if (i != best && scores.get(i) > secondScore)
            {
                secondScore = scores.get(i);
            }
        }

        if (bestScore <= 0.0D)
        {
            return new Result(null, 0.0D, histogram.size(), totalCount);
        }

        // 证据门槛：占比要够高、跟第二名要拉得开、还得命中若干种「有辨识度」的方块，
        // 否则宁可不认（错认比不认更糟：错的类型 = 错的 salt = 必然解不出来）。
        double margin = bestScore <= 0.0D ? 0.0D : (bestScore - secondScore) / bestScore;

        if (bestScore < MIN_SCORE || margin < MIN_MARGIN || evidence.get(best) < MIN_DISTINCT_HITS)
        {
            return new Result(null, 0.0D, histogram.size(), totalCount);
        }

        // 置信度 = 占比 × 与第二名的相对差距（差距越小越不放心）
        double confidence = 0.6D * bestScore + 0.4D * margin;

        return new Result(ranked.get(best), confidence, histogram.size(), totalCount);
    }

    /** 认结构至少要解释掉这么多比例的「有辨识度方块」。 */
    public static final double MIN_SCORE = 0.6D;

    /** 与第二名至少要拉开这么多差距（否则说明分不清）。 */
    public static final double MIN_MARGIN = 0.25D;

    /** 至少要命中几种「有辨识度」的方块。 */
    public static final int MIN_DISTINCT_HITS = 2;

    /** 某个类型的调色板大小（并集里的方块种数）。 */
    private static int paletteSize(String typeId)
    {
        return paletteOf(typeId).size();
    }

    /** 某个类型的调色板（所有模板的并集，诊断用）。 */
    public static java.util.Set<String> paletteOf(String typeId)
    {
        List<Map<String, Double>> palettes = tables().get(typeId);

        if (palettes == null)
        {
            return java.util.Set.of();
        }

        java.util.Set<String> union = new java.util.LinkedHashSet<>();

        for (Map<String, Double> palette : palettes)
        {
            union.addAll(palette.keySet());
        }

        return union;
    }

    /**
     * 某个方块的「稀有度权重」（IDF）：出现在越少的结构里 ⇒ 权重越高。
     */
    private static double idf(String block)
    {
        int seen = seenCount(block);
        int total = Math.max(1, tables().size());

        return Math.log(total + 1.0D) / Math.log(seen + 1.0D);
    }

    /**
     * 某个方块的「辨识度权重」：出现在越少的结构里 ⇒ 权重越高。
     */
    private static double distinctiveness(String block)
    {
        return idf(block);
    }

    private static int countAll(Map<String, Integer> histogram)
    {
        int total = 0;

        for (Integer count : histogram.values())
        {
            total += count;
        }

        return total;
    }

    /**
     * 把方块直方图打印成人话（聊天栏用）。
     */
    public static String describeBlocks(Map<String, Integer> histogram, int limit)
    {
        if (histogram == null || histogram.isEmpty())
        {
            return "（没扫到方块）";
        }

        List<Map.Entry<String, Integer>> list = new ArrayList<>(histogram.entrySet());
        list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));

        StringBuilder out = new StringBuilder();
        int shown = 0;

        for (Map.Entry<String, Integer> entry : list)
        {
            if (shown >= limit)
            {
                out.append(" 等").append(list.size() - shown).append(" 种");
                break;
            }

            if (shown > 0)
            {
                out.append('、');
            }

            out.append(entry.getKey().replace("minecraft:", "")).append('×').append(entry.getValue());
            shown++;
        }

        return out.toString();
    }

    /** 供诊断用：某个类型的前几个特征方块。 */
    public static List<String> signatureOf(String typeId, int limit)
    {
        List<String> out = new ArrayList<>();
        List<Map<String, Double>> map = tables().get(typeId);

        if (map == null)
        {
            return out;
        }

        // 所有模板的方块合并，按权重排序（取最有辨识度的）
        Map<String, Double> merged = new java.util.LinkedHashMap<>();

        for (Map<String, Double> palette : map)
        {
            for (Map.Entry<String, Double> block : palette.entrySet())
            {
                merged.merge(block.getKey(), block.getValue(), Math::max);
            }
        }

        List<Map.Entry<String, Double>> list = new ArrayList<>(merged.entrySet());
        list.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));

        for (Map.Entry<String, Double> entry : list)
        {
            if (out.size() >= limit)
            {
                break;
            }

            out.add(entry.getKey().replace("minecraft:", ""));
        }

        return out;
    }

    /** 指纹表里有哪些类型（类型 → 模板数）。 */
    public static Map<String, Integer> summary()
    {
        Map<String, Integer> out = new HashMap<>();

        for (Map.Entry<String, List<Map<String, Double>>> entry : tables().entrySet())
        {
            out.put(entry.getKey(), entry.getValue().size());
        }

        return out;
    }
}
