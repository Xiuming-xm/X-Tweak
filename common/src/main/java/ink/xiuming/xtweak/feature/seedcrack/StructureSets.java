package ink.xiuming.xtweak.feature.seedcrack;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * <b>1.21.11 原版结构集参数表</b> —— spacing / separation / salt / 分布类型。
 *
 * <h2>数据来源</h2>
 *
 * <p>直接取自游戏 jar 里的 {@code data/minecraft/worldgen/structure_set/*.json}
 * （20 个文件，2026-10-21 从 {@code minecraft-merged-1.21.11} 里读出并抄录）。
 * 这是一份<b>快照</b>：服务端若用数据包改了 spacing / separation / salt，
 * 本表就不准了 —— 这正是「结构常数在线学习」要解决的问题（见 {@link SeedCrack}）。</p>
 *
 * <h2>「offset」= spacing - separation</h2>
 *
 * <p>javap 实测 {@code RandomSpreadStructurePlacement.getPotentialStructureChunk}：</p>
 * <pre>
 * regionX = Math.floorDiv(chunkX, spacing);
 * regionZ = Math.floorDiv(chunkZ, spacing);
 * random.setLargeFeatureWithSalt(seed, regionX, regionZ, salt);
 * int offset = spacing - separation;
 * int ox = spreadType.evaluate(random, offset);
 * int oz = spreadType.evaluate(random, offset);
 * chunk  = (regionX * spacing + ox, regionZ * spacing + oz);
 * </pre>
 *
 * <p>所以结构在它的「区域格」里的偏移取值范围是 {@code [0, offset)}，
 * 而区域格边长是 {@code spacing}（<b>不是</b> 16）。</p>
 *
 * <h2>分布类型</h2>
 *
 * <ul>
 *   <li>{@code LINEAR}（无 spread_type 字段）：{@code nextInt(offset)} 一次 → 偏移 ∈ [0, offset)；</li>
 *   <li>{@code TRIANGULAR}（{@code "spread_type": "triangular"}）：
 *       {@code nextInt(offset) - nextInt(offset)} → 偏移 ∈ (-offset, offset)，
 *       <b>两次 nextInt 的中间值不可观测</b>，所以这类结构不能直接用来做
 *       {@code nextInt} 约束求解，只能做正向验证。</li>
 * </ul>
 */
public final class StructureSets
{
    /** 一个结构集的类型。 */
    public enum Spread
    {
        /** 线性：一次 {@code nextInt(offset)}。 */
        LINEAR,
        /** 三角：两次 {@code nextInt(offset)} 相减。 */
        TRIANGULAR
    }

    /** 一个结构集的参数。 */
    public static final class Type
    {
        /** 结构集 id（如 {@code villages}）。 */
        public final String id;

        /** 所属结构（同一结构集里的结构共用参数）。 */
        public final String structure;

        /** 区域格边长（区块数）。 */
        public final int spacing;

        /** 分隔距离。 */
        public final int separation;

        /** 区域种子里的 salt。 */
        public final int salt;

        /** 分布类型。 */
        public final Spread spread;

        /**
         * 该结构允许出现的<b>群系</b>（原版 {@code has_structure} 标签展开后的全集）。
         *
         * <p>用途：观测里没有结构类型，而不同结构的<b>地形要求</b>差别极大 ——
         * 冰屋只在 snowy_taiga、沼泽小屋只在 swamp、沙漠金字塔只在 desert、
         * 海底废墟只在海洋群系。而观测位置的群系客户端是知道的（区块数据里带）。
         * ⇒ 于是「群系匹配」就是最可靠的结构类型判据，比尺寸准得多。</p>
         *
         * <p>为空表示「原版没限制群系」（例如废弃传送门）⇒ 不作限制。</p>
         */
        public final java.util.Set<String> biomes;

        /**
         * 该结构模板的<b>近似</b>方块尺寸（X, Y, Z）。
         *
         * <p>用途：把观测到的包围盒尺寸归类到结构类型。
         * 观测里<b>没有</b>结构类型，而不同结构的模板大小差别很大
         * （冰屋 7×8×7、沙漠金字塔 21×21×21、沼泽小屋 9×8×9…），
         * 所以尺寸是最容易分辨的线索。</p>
         *
         * <p>注意这是<b>近似值</b>：实际包围盒是「模板里真正放下来的方块」的并集，
         * 会比模板小一点、也会因为朝向不同而差几个方块。
         * 所以匹配用<b>容差</b>（见 {@link #matchesSize}），宁可多收也不漏。</p>
         */
        public final int[] templateSize;

        Type(String id, String structure, int spacing, int separation, int salt, Spread spread,
                int[] templateSize, java.util.Set<String> biomes)
        {
            this.id = id;
            this.structure = structure;
            this.spacing = spacing;
            this.separation = separation;
            this.salt = salt;
            this.spread = spread;
            this.templateSize = templateSize;
            this.biomes = biomes == null ? java.util.Set.of() : biomes;
        }

        /**
         * 这个结构是否可能出现在该群系。
         *
         * @param biomeId 群系 id（如 {@code minecraft:desert}）
         * @return true = 可能（该结构没限制群系，或该群系在允许列表里）
         */
        public boolean allowsBiome(String biomeId)
        {
            if (this.biomes.isEmpty())
            {
                return true;
            }

            return biomeId != null && this.biomes.contains(biomeId);
        }

        /** 偏移范围 {@code [0, offset)}。 */
        public int offset()
        {
            return spacing - separation;
        }

        /** 该类型是否可用于 {@code nextInt} 约束求解（需要 LINEAR 且 offset > 1）。 */
        public boolean usableForSolving()
        {
            return spread == Spread.LINEAR && offset() > 1;
        }

        /**
         * 观测到的包围盒尺寸是否<b>可能</b>是这个结构。
         *
         * <p>用相对容差：允许实际尺寸与模板尺寸相差 35%（向下）与 15%（向上）。
         * 之所以放宽，是因为 jigsaw 类结构（古代城市、试炼室、沉船、废弃传送门、
         * 海底废墟…）的模板尺寸都接近 7×7×7，光靠尺寸分不开它们 ——
         * 这类结构需要靠群系（已采集）再细分。</p>
         */
        public boolean matchesSize(int blocksX, int blocksY, int blocksZ)
        {
            if (templateSize == null)
            {
                return false;
            }

            return fits(blocksX, templateSize[0])
                    && fits(blocksY, templateSize[1])
                    && fits(blocksZ, templateSize[2]);
        }

        private static boolean fits(int actual, int expected)
        {
            if (expected <= 0)
            {
                return false;
            }

            // ⚠ 2026-10-22 放宽：观测记的是**包围盒**（所有 piece 的并集），
            // 而模板尺寸只是「名义大小」。jigsaw 结构（村庄/古代城市…）的包围盒
            // 远大于名义大小 —— 原来 1.25 倍的上限会把**正确类型**排除掉，
            // 沉船（名义 7×7×7、实测 9×9×9）就是这么被判成村庄的。
            // 现在放宽到 0.45~2.2 倍，多出来的歧义由「析取」和群系来兜。
            return actual >= expected * 0.45D && actual <= expected * 2.2D;
        }

        @Override
        public String toString()
        {
            return id + "(spacing=" + spacing + ", separation=" + separation
                    + ", offset=" + offset() + ", salt=" + salt
                    + ", " + (spread == Spread.LINEAR ? "linear" : "triangular") + ")";
        }
    }

    private static final Map<String, Type> BY_ID = new LinkedHashMap<>();

    private static void add(String id, String structure, int spacing, int separation, int salt, Spread spread,
            int[] templateSize)
    {
        BY_ID.put(id, new Type(id, structure, spacing, separation, salt, spread, templateSize, null));
    }

    /**
     * 从打包的 {@code assets/xtweak/seedcrack/structure_sets.json} 读入各结构集的允许群系。
     *
     * <p>那份 JSON 是从游戏 jar 的 {@code worldgen/structure_set/*.json} +
     * {@code worldgen/structure/*.json} + {@code tags/worldgen/biome/has_structure/*.json}
     * 抽出来并<b>递归展开标签</b>得到的（生成工具见工程文档）。</p>
     *
     * <p><b>懒加载</b>：不在静态块里读资源，避免类初始化时机问题。</p>
     */
    private static volatile boolean biomesLoaded;

    private static void ensureBiomesLoaded()
    {
        if (biomesLoaded)
        {
            return;
        }

        synchronized (StructureSets.class)
        {
            if (biomesLoaded)
            {
                return;
            }

            biomesLoaded = true;

            try (java.io.InputStream in = StructureSets.class.getResourceAsStream(
                    "/assets/xtweak/seedcrack/structure_sets.json"))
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
                    Type type = BY_ID.get(entry.getKey());

                    if (type == null)
                    {
                        continue;
                    }

                    com.google.gson.JsonArray list = entry.getValue().getAsJsonObject()
                            .getAsJsonArray("biomes");

                    if (list == null)
                    {
                        continue;
                    }

                    java.util.Set<String> biomes = new java.util.LinkedHashSet<>();

                    for (com.google.gson.JsonElement biome : list)
                    {
                        biomes.add(biome.getAsString());
                    }

                    BY_ID.put(type.id, new Type(type.id, type.structure, type.spacing, type.separation,
                            type.salt, type.spread, type.templateSize, biomes));
                }
            }
            catch (Exception | LinkageError ignored)
            {
                // 读不到就用空列表（= 不限制群系）
            }
        }
    }

    static
    {
        // ---- 1.21.11 原版 20 个 structure_set（从 jar 的 JSON 抄录）----
        // 模板尺寸是近似值（实际包围盒 = 模板里真正放下来的方块的并集）。
        add("villages", "village", 34, 8, 10387312, Spread.LINEAR, new int[] { 13, 12, 13 });
        add("trial_chambers", "trial_chambers", 34, 12, 94251327, Spread.LINEAR, new int[] { 7, 7, 7 });
        add("ancient_cities", "ancient_city", 24, 8, 20083232, Spread.LINEAR, new int[] { 7, 7, 7 });
        add("desert_pyramids", "desert_pyramid", 32, 8, 14357617, Spread.LINEAR, new int[] { 21, 21, 21 });
        add("igloos", "igloo", 32, 8, 14357618, Spread.LINEAR, new int[] { 7, 8, 7 });
        add("swamp_huts", "swamp_hut", 32, 8, 14357620, Spread.LINEAR, new int[] { 9, 8, 9 });
        add("jungle_temples", "jungle_pyramid", 32, 8, 14357619, Spread.LINEAR, new int[] { 12, 14, 15 });
        add("ruined_portals", "ruined_portal", 40, 15, 34222645, Spread.LINEAR, new int[] { 7, 7, 7 });
        add("shipwrecks", "shipwreck", 24, 4, 165745295, Spread.LINEAR, new int[] { 7, 7, 7 });
        add("ocean_ruins", "ocean_ruin", 20, 8, 14357621, Spread.LINEAR, new int[] { 12, 8, 8 });
        add("pillager_outposts", "pillager_outpost", 32, 8, 165745296, Spread.LINEAR, new int[] { 7, 7, 7 });
        add("trail_ruins", "trail_ruins", 34, 8, 83469867, Spread.LINEAR, new int[] { 7, 7, 7 });
        add("nether_complexes", "fortress", 27, 4, 30084232, Spread.LINEAR, new int[] { 7, 7, 7 });
        add("nether_fossils", "nether_fossil", 2, 1, 14357921, Spread.LINEAR, new int[] { 8, 8, 8 });
        add("end_cities", "end_city", 20, 11, 10387313, Spread.TRIANGULAR, new int[] { 7, 7, 7 });
        add("ocean_monuments", "monument", 32, 5, 10387313, Spread.TRIANGULAR, new int[] { 7, 7, 7 });
        add("woodland_mansions", "mansion", 80, 20, 10387319, Spread.TRIANGULAR, new int[] { 7, 7, 7 });
        // spacing=1 的两个（buried_treasures / mineshafts）：offset=0，偏移恒为 0，无信息量
        add("buried_treasures", "buried_treasure", 1, 0, 0, Spread.LINEAR, new int[] { 1, 1, 1 });
        add("mineshafts", "mineshaft", 1, 0, 0, Spread.LINEAR, new int[] { 1, 1, 1 });
        // strongholds 是 concentric_rings 放置，完全不同的算法，不在本表
    }

    private StructureSets()
    {
    }

    /** 按结构集 id 取参数。 */
    public static Type byId(String id)
    {
        ensureBiomesLoaded();

        return BY_ID.get(id);
    }

    /** 全部结构集（按声明顺序）。 */
    public static Iterable<Type> all()
    {
        ensureBiomesLoaded();

        return BY_ID.values();
    }

    /**
     * 用户在配置里指定的结构类型（{@code null} = 自动判断）。
     *
     * <p>见 {@code ConfigEnums.SeedCrackStructureType}：客户端拿不到结构的真实类型，
     * 选定类型是唯一没有歧义的做法（SeedCrackerX 也这么做）。</p>
     */
    public static Type forcedType()
    {
        try
        {
            String value = ink.xiuming.xtweak.config.PersonalConfig.SeedCrack.STRUCTURE_TYPE
                    .getStringValue();

            if (value == null || value.isEmpty() || "auto".equals(value))
            {
                return null;
            }

            return byId(value);
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return null;
        }
    }

    /**
     * 某个群系允许出现的结构集 id 列表（<b>原版权威判据</b>：
     * 结构 JSON 的 {@code biomes} 字段指向 {@code has_structure/xxx} 标签）。
     *
     * @param biome 群系 id（{@code null} = 未知 ⇒ 返回空列表 = 不做限制）
     */
    public static java.util.List<String> typeIdsForBiome(String biome)
    {
        java.util.List<String> out = new java.util.ArrayList<>();

        if (biome == null || biome.isEmpty())
        {
            return out;
        }

        for (Type type : solvable())
        {
            if (type.allowsBiome(biome))
            {
                out.add(type.id);
            }
        }

        return out;
    }

    /**
     * 「扫描结构方式」限定的类型 id 列表。
     *
     * <p>模式「全种类」⇒ 空列表（= 不限制）；模式「限制结构」⇒ 用户在配置里填的那些。</p>
     */
    public static java.util.List<String> scanAllowedTypeIds()
    {
        java.util.List<String> out = new java.util.ArrayList<>();

        try
        {
            if (ink.xiuming.xtweak.config.ConfigEnums.ScanStructureMode.LIMITED
                    .getStringValue().equals(ink.xiuming.xtweak.config.PersonalConfig.SeedCrack
                            .SCAN_MODE.getStringValue()) == false)
            {
                return out;
            }

            String raw = ink.xiuming.xtweak.config.PersonalConfig.SeedCrack.SCAN_TYPES.getStringValue();

            if (raw == null || raw.isEmpty())
            {
                return out;
            }

            for (String part : raw.split("[,;，；\\s]+"))
            {
                String id = part.trim();

                if (id.isEmpty())
                {
                    continue;
                }

                if (byId(id) != null)
                {
                    out.add(id);
                }
            }
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 配置读不到就当不限制
        }

        return out;
    }

    /** 可用于 {@code nextInt} 约束求解的类型。 */
    public static Iterable<Type> solvable()
    {
        ensureBiomesLoaded();

        java.util.List<Type> out = new java.util.ArrayList<>();

        for (Type type : BY_ID.values())
        {
            if (type.usableForSolving())
            {
                out.add(type);
            }
        }

        return out;
    }

    /**
     * 把「结构所在区块」换算成「区域格坐标 + 格内偏移」。
     *
     * @param chunkX 结构的起始区块 X
     * @param chunkZ 结构的起始区块 Z
     * @param type   结构集参数
     * @return {@code long[2]} = { regionX, regionZ }；偏移另行由 {@link #offsetsOf} 给出
     */
    /**
     * <b>一条结构观测可能是哪些结构集类型</b>。
     *
     * <h2>判据顺序</h2>
     * <ol>
     *   <li><b>群系</b>（最可靠）：沉船只可能在海洋/河流，村庄在平原/沙漠/针叶林…
     *       客户端知道区块的群系 ⇒ 这是最硬的判据；</li>
     *   <li><b>尺寸</b>（次要）：包围盒大小只能当参考，因为 jigsaw 结构的包围盒
     *       远大于名义大小。</li>
     * </ol>
     *
     * <p>⚠ 2026-10-22：调试包里<b>没有</b>结构 id（{@code DebugStructureInfo}
     * 只有包围盒和 piece 列表）⇒ 类型只能这样推断。
     * 而且<b>一条观测可能同时匹配多个类型</b> —— 这是正常的，
     * 求解时按「析取」处理即可（见 {@code SeedCrackLift}）。</p>
     */
    public static java.util.List<Type> candidateTypes(
            SeedCrackObservations.StructureObservation observation)
    {
        java.util.List<Type> out = new java.util.ArrayList<>();

        // ① 用户在配置里选定了类型（像 SeedCrackerX 那样）⇒ 直接用它的，
        //    不猜、不用群系、没有任何歧义。
        Type forced = forcedType();

        if (forced != null)
        {
            out.add(forced);
            return out;
        }

        // ② 扫方块已经认出来了（置信度<b>非常高</b>）⇒ 就用它。
        //
        // ⚠ 为什么门槛这么高（0.85）：方块识别**有本质歧义** ——
        // 雪原村庄里真的有雪块/雪砖（会被认成冰屋）、村庄里真的有船板/箱子/梯子
        // （跟沉船重叠）⇒ 置信度不够高时，宁可回到「群系 + 尺寸」这条老路，
        // 也不要用一个错的类型（错的类型 = 错的 salt = 必然解不出种子）。
        if (observation.identified() && observation.confidence >= 0.85D)
        {
            Type identified = byId(observation.identifiedType);

            if (identified != null)
            {
                out.add(identified);
                return out;
            }
        }

        boolean biomeKnown = observation.biome != null && observation.biome.isEmpty() == false;

        for (Type type : solvable())
        {
            // ⚠ 群系**不再**当硬门槛：原版的群系→结构映射是白名单，而白名单并不完整
            // （海洋里除了沉船/海底废墟/海底神殿，还可能有废弃传送门…）
            // ⇒ 拿它过滤会把合法类型直接排除掉。群系只用来显示和同分时排序。
            if (type.matchesSize(observation.blocksX, observation.blocksY, observation.blocksZ) == false)
            {
                continue;
            }

            out.add(type);
        }

        if (out.isEmpty())
        {
            return out;
        }

        if (out.size() > MAX_CANDIDATE_TYPES)
        {
            // 候选太多会让求解变慢（每条观测的每个候选都要试）⇒ 只留最像的几个
            out = bestFewBySize(observation, out, MAX_CANDIDATE_TYPES);
        }

        return out;
    }

    /** 一条观测最多保留多少个候选类型。 */
    public static final int MAX_CANDIDATE_TYPES = 6;

    /** 按尺寸接近度排序，取前 {@code limit} 个。 */
    public static java.util.List<Type> bestFewBySize(SeedCrackObservations.StructureObservation observation,
            java.util.List<Type> candidates, int limit)
    {
        java.util.List<Type> sorted = new java.util.ArrayList<>(candidates);
        int[] actual = { observation.blocksX, observation.blocksY, observation.blocksZ };

        sorted.sort((a, b) -> Double.compare(deviation(actual, a), deviation(actual, b)));

        return sorted.size() <= limit ? sorted : sorted.subList(0, limit);
    }

    /** 尺寸偏差（越小越像）。 */
    private static double deviation(int[] actual, Type type)
    {
        int[] expected = type.templateSize;

        if (expected == null || expected.length < 3)
        {
            return Double.MAX_VALUE;
        }

        double worst = 0.0D;

        for (int i = 0; i < 3; i++)
        {
            if (expected[i] <= 0)
            {
                return Double.MAX_VALUE;
            }

            worst = Math.max(worst, Math.abs(actual[i] - expected[i]) / (double) expected[i]);
        }

        return worst;
    }

    /** 按「尺寸最接近模板」挑一个类型（群系允许的优先）。 */
    public static Type bestBySize(SeedCrackObservations.StructureObservation observation,
            java.util.List<Type> candidates)
    {
        java.util.List<Type> pool = candidates;

        // 群系已知 ⇒ 先在「群系允许的类型」里挑（只是排序偏好，不排除其它）
        if (observation.biome != null && observation.biome.isEmpty() == false)
        {
            java.util.List<Type> allowed = new java.util.ArrayList<>();

            for (Type type : candidates)
            {
                if (type.allowsBiome(observation.biome))
                {
                    allowed.add(type);
                }
            }

            if (allowed.isEmpty() == false)
            {
                pool = allowed;
            }
        }

        Type best = null;
        double bestDeviation = Double.MAX_VALUE;
        int[] actual = { observation.blocksX, observation.blocksY, observation.blocksZ };

        for (Type type : pool)
        {
            int[] expected = type.templateSize;

            if (expected == null || expected.length < 3)
            {
                continue;
            }

            double worst = 0.0D;

            for (int i = 0; i < 3; i++)
            {
                if (expected[i] <= 0)
                {
                    worst = Double.MAX_VALUE;
                    break;
                }

                worst = Math.max(worst, Math.abs(actual[i] - expected[i]) / (double) expected[i]);
            }

            if (worst < bestDeviation)
            {
                bestDeviation = worst;
                best = type;
            }
        }

        return best == null ? (candidates.isEmpty() ? null : candidates.get(0)) : best;
    }

    public static int[] regionOf(int chunkX, int chunkZ, Type type)
    {
        return new int[] {
                Math.floorDiv(chunkX, type.spacing),
                Math.floorDiv(chunkZ, type.spacing) };
    }

    /**
     * 结构在区域格里的偏移（{@code [0, offset)}）。
     *
     * <p>注意：只有当结构确实位于该区域格时这个换算才成立。
     * 由于偏移范围 {@code [0, offset)} 且 {@code offset <= spacing}，
     * 区域格必然是 {@code floorDiv(chunk, spacing)}。</p>
     */
    public static int[] offsetsOf(int chunkX, int chunkZ, Type type)
    {
        int[] region = regionOf(chunkX, chunkZ, type);

        return new int[] {
                chunkX - region[0] * type.spacing,
                chunkZ - region[1] * type.spacing };
    }

    /**
     * <b>这条观测与给定种子是否自洽</b>。
     *
     * <p><b>为什么要在 3×3 邻域里找</b>：调试订阅给的是<b>模板包围盒</b>的最小角，
     * 而结构是放在「区域格 × spacing + 格内偏移」那个区块上的。模板原点不一定落在
     * 放置区块的起点上（模板自身可能带偏移），所以「包围盒最小角所在区块」与
     * 「放置区块」可能差 1。</p>
     *
     * <p>于是这里在包围盒区块的 3×3 邻域里找那个「能让预测偏移与实际偏移一致」的
     * 放置区块。邻域放大了命中机会（9 倍），但判据本身仍然很严：
     * 实际偏移必须落在 {@code [0, offset)} 内，且必须与预测<b>完全相等</b>。</p>
     *
     * @param worldSeed64 完整 64 位世界种子
     * @param chunkX      观测到的区块 X（包围盒最小角所在区块）
     * @param chunkZ      观测到的区块 Z
     * @param type        结构集参数
     * @return 是否自洽
     */
    public static boolean matchesObservation(long worldSeed64, int chunkX, int chunkZ, Type type)
    {
        if (type.spread != Spread.LINEAR)
        {
            return false;
        }

        int offset = type.offset();

        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                int px = chunkX + dx;
                int pz = chunkZ + dz;
                int[] region = regionOf(px, pz, type);
                int actualX = px - region[0] * type.spacing;
                int actualZ = pz - region[1] * type.spacing;

                if (actualX < 0 || actualX >= offset || actualZ < 0 || actualZ >= offset)
                {
                    continue;
                }

                int[] predicted = predictOffsets(worldSeed64, region[0], region[1], type);

                if (predicted != null && predicted[0] == actualX && predicted[1] == actualZ)
                {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * 正向验证：给定世界种子与结构集参数，算出该区域格里的结构所在区块。
     *
     * @param worldSeed64 完整 64 位世界种子
     * @param regionX     区域格 X
     * @param regionZ     区域格 Z
     * @param type        结构集参数
     * @return {@code long[2]} = { chunkX, chunkZ }；{@code TRIANGULAR} 类型第二个取不到，返回 0
     */
    public static long[] predictChunk(long worldSeed64, int regionX, int regionZ, Type type)
    {
        long seed48 = worldSeed64 & SeedCrackMath.MASK;
        long regionSeed = SeedCrackMath.regionSeed(seed48, regionX, regionZ, type.salt);
        long state = SeedCrackMath.setSeed(regionSeed);
        int offset = type.offset();

        if (type.spread == Spread.TRIANGULAR)
        {
            // 两次 nextInt 相减 ⇒ 中间值不可观测，只能给出区域格范围
            return new long[] { (long) regionX * type.spacing, (long) regionZ * type.spacing };
        }

        long n1 = SeedCrackMath.next31(state);
        long state2 = (state * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & SeedCrackMath.MASK;
        long n2 = SeedCrackMath.next31(state2);

        int ox = SeedCrackMath.nextIntValue(n1, offset);
        int oz = SeedCrackMath.nextIntValue(n2, offset);

        return new long[] {
                (long) regionX * type.spacing + ox,
                (long) regionZ * type.spacing + oz };
    }

    /**
     * 正向验证：给定世界种子与结构集参数，算出该区域格里的<b>格内偏移</b>。
     *
     * @return {@code int[2]} = { ox, oz }；{@code TRIANGULAR} 类型返回 null
     */
    public static int[] predictOffsets(long worldSeed64, int regionX, int regionZ, Type type)
    {
        if (type.spread != Spread.LINEAR)
        {
            return null;
        }

        long seed48 = worldSeed64 & SeedCrackMath.MASK;
        long regionSeed = SeedCrackMath.regionSeed(seed48, regionX, regionZ, type.salt);
        long state = SeedCrackMath.setSeed(regionSeed);
        int offset = type.offset();

        long n1 = SeedCrackMath.next31(state);
        long state2 = (state * SeedCrackMath.MULTIPLIER + SeedCrackMath.INCREMENT) & SeedCrackMath.MASK;
        long n2 = SeedCrackMath.next31(state2);

        return new int[] {
                SeedCrackMath.nextIntValue(n1, offset),
                SeedCrackMath.nextIntValue(n2, offset) };
    }
}
