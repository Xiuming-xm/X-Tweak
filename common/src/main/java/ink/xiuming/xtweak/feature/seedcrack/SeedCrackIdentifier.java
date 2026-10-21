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

    /** 指纹表：结构集 id → 方块 id → 权重。 */
    private static volatile Map<String, Map<String, Double>> tables;

    private SeedCrackIdentifier()
    {
    }

    /**
     * 载入指纹表（懒加载，一次）。
     */
    public static Map<String, Map<String, Double>> tables()
    {
        Map<String, Map<String, Double>> local = tables;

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

    private static void loadInto(Map<String, Map<String, Double>> target, String resource)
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
                // 跳过注释键（以 _ 开头）和非对象值
                if (entry.getKey().startsWith("_") || entry.getValue().isJsonObject() == false)
                {
                    continue;
                }

                Map<String, Double> map = target.computeIfAbsent(entry.getKey(), k -> new LinkedHashMap<>());

                for (Map.Entry<String, com.google.gson.JsonElement> block : entry.getValue()
                        .getAsJsonObject().entrySet())
                {
                    if (block.getKey().startsWith("_") || block.getValue().isJsonPrimitive() == false)
                    {
                        continue;
                    }

                    map.put(block.getKey(), block.getValue().getAsDouble());
                }
            }
        }
        catch (Exception | LinkageError ignored)
        {
            // 读不到就少一类指纹（不致命）
        }
    }

    /**
     * 用观测到的方块直方图判定结构类型。
     *
     * @param histogram 方块 id → 出现次数
     * @return 识别结果
     */
    public static Result identify(Map<String, Integer> histogram)
    {
        Map<String, Map<String, Double>> local = tables();

        if (local.isEmpty() || histogram == null || histogram.isEmpty())
        {
            return new Result(null, 0.0D, 0, 0);
        }

        List<String> ranked = new ArrayList<>();
        List<Double> scores = new ArrayList<>();

        for (Map.Entry<String, Map<String, Double>> entry : local.entrySet())
        {
            double score = 0.0D;

            for (Map.Entry<String, Double> block : entry.getValue().entrySet())
            {
                Integer count = histogram.get(block.getKey());

                if (count != null && count > 0)
                {
                    // 同一种方块出现多次不重复加分（只看「有没有」）
                    score += block.getValue();
                }
            }

            ranked.add(entry.getKey());
            scores.add(score);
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
            return new Result(null, 0.0D, histogram.size(), countAll(histogram));
        }

        double confidence = bestScore / (bestScore + secondScore);

        return new Result(ranked.get(best), confidence, histogram.size(), countAll(histogram));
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
        Map<String, Double> map = tables().get(typeId);

        if (map == null)
        {
            return out;
        }

        List<Map.Entry<String, Double>> list = new ArrayList<>(map.entrySet());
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

    /** 指纹表里有哪些类型。 */
    public static Map<String, Integer> summary()
    {
        Map<String, Integer> out = new HashMap<>();

        for (Map.Entry<String, Map<String, Double>> entry : tables().entrySet())
        {
            out.put(entry.getKey(), entry.getValue().size());
        }

        return out;
    }
}
