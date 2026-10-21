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

        Type(String id, String structure, int spacing, int separation, int salt, Spread spread)
        {
            this.id = id;
            this.structure = structure;
            this.spacing = spacing;
            this.separation = separation;
            this.salt = salt;
            this.spread = spread;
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

        @Override
        public String toString()
        {
            return id + "(spacing=" + spacing + ", separation=" + separation
                    + ", offset=" + offset() + ", salt=" + salt
                    + ", " + (spread == Spread.LINEAR ? "linear" : "triangular") + ")";
        }
    }

    private static final Map<String, Type> BY_ID = new LinkedHashMap<>();

    private static void add(String id, String structure, int spacing, int separation, int salt, Spread spread)
    {
        BY_ID.put(id, new Type(id, structure, spacing, separation, salt, spread));
    }

    static
    {
        // ---- 1.21.11 原版 20 个 structure_set（从 jar 的 JSON 抄录）----
        add("villages", "village", 34, 8, 10387312, Spread.LINEAR);
        add("trial_chambers", "trial_chambers", 34, 12, 94251327, Spread.LINEAR);
        add("ancient_cities", "ancient_city", 24, 8, 20083232, Spread.LINEAR);
        add("desert_pyramids", "desert_pyramid", 32, 8, 14357617, Spread.LINEAR);
        add("igloos", "igloo", 32, 8, 14357618, Spread.LINEAR);
        add("swamp_huts", "swamp_hut", 32, 8, 14357620, Spread.LINEAR);
        add("jungle_temples", "jungle_pyramid", 32, 8, 14357619, Spread.LINEAR);
        add("ruined_portals", "ruined_portal", 40, 15, 34222645, Spread.LINEAR);
        add("shipwrecks", "shipwreck", 24, 4, 165745295, Spread.LINEAR);
        add("ocean_ruins", "ocean_ruin", 20, 8, 14357621, Spread.LINEAR);
        add("pillager_outposts", "pillager_outpost", 32, 8, 165745296, Spread.LINEAR);
        add("trail_ruins", "trail_ruins", 34, 8, 83469867, Spread.LINEAR);
        add("nether_complexes", "fortress", 27, 4, 30084232, Spread.LINEAR);
        add("nether_fossils", "nether_fossil", 2, 1, 14357921, Spread.LINEAR);
        add("end_cities", "end_city", 20, 11, 10387313, Spread.TRIANGULAR);
        add("ocean_monuments", "monument", 32, 5, 10387313, Spread.TRIANGULAR);
        add("woodland_mansions", "mansion", 80, 20, 10387319, Spread.TRIANGULAR);
        // spacing=1 的两个（buried_treasures / mineshafts）：offset=0，偏移恒为 0，无信息量
        add("buried_treasures", "buried_treasure", 1, 0, 0, Spread.LINEAR);
        add("mineshafts", "mineshaft", 1, 0, 0, Spread.LINEAR);
        // strongholds 是 concentric_rings 放置，完全不同的算法，不在本表
    }

    private StructureSets()
    {
    }

    /** 按结构集 id 取参数。 */
    public static Type byId(String id)
    {
        return BY_ID.get(id);
    }

    /** 全部结构集（按声明顺序）。 */
    public static Iterable<Type> all()
    {
        return BY_ID.values();
    }

    /** 可用于 {@code nextInt} 约束求解的类型。 */
    public static Iterable<Type> solvable()
    {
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
