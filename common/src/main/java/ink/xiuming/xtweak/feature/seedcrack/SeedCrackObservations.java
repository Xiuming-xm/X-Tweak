package ink.xiuming.xtweak.feature.seedcrack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * <b>种子破解的观测仓库</b> —— 采集到的东西都放这里。
 *
 * <h2>观测源</h2>
 *
 * <ol>
 *   <li><b>结构位置</b>：通过 {@code DebugSubscription} 的 {@code STRUCTURES} 订阅拿到
 *       每个区块的结构包围盒（{@code DebugStructureInfo.boundingBox()}），
 *       换算成「起始区块坐标 + 尺寸」。</li>
 *   <li><b>服务端下发的种子值</b>：登录 / 重生包里的
 *       {@code CommonPlayerSpawnInfo.seed()}。</li>
 * </ol>
 *
 * <p>两者都只在客户端内存里，不发包、不写盘。</p>
 */
public final class SeedCrackObservations
{
    /** 一条结构观测。 */
    public static final class StructureObservation
    {
        /** 结构起始片所在区块 X（= 放置区块）。 */
        public final int chunkX;

        /** 结构起始片所在区块 Z（= 放置区块）。 */
        public final int chunkZ;

        /** 包围盒在 X 方向的区块跨度（1 = 单区块结构）。 */
        public final int sizeX;

        /** 包围盒在 Z 方向的区块跨度。 */
        public final int sizeZ;

        /** 包围盒在 X 方向的方块跨度。 */
        public final int blocksX;

        /** 包围盒在 Y 方向的方块跨度。 */
        public final int blocksY;

        /** 包围盒在 Z 方向的方块跨度。 */
        public final int blocksZ;

        /**
         * 结构所在位置的<b>群系</b> id（如 {@code minecraft:desert}）；取不到时为 null。
         *
         * <p>用途：判定结构类型。不同结构的地形要求差别极大（冰屋只在 snowy_taiga、
         * 沼泽小屋只在 swamp、沙漠金字塔只在 desert、海底废墟只在海洋群系），
         * 所以「观测位置的群系」是比尺寸更可靠的结构类型判据。</p>
         */
        public String biome;

        /**
         * 结构<b>整体包围盒</b>（{@code minX,minY,minZ,maxX,maxY,maxZ}），
         * 用来扫描方块认结构；没有就为 {@code null}。
         */
        public int[] bbox;

        /** 扫方块认出来的结构集 id（{@code null} = 还没认）。 */
        public String identifiedType;

        /** 认结构的置信度（0~1）。 */
        public double confidence;

        /** 记下整体包围盒（扫方块认结构要用）。 */
        public void setBBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ)
        {
            this.bbox = new int[] { minX, minY, minZ, maxX, maxY, maxZ };
        }

        /** 记下识别结果。 */
        public void setIdentified(String typeId, double confidence)
        {
            this.identifiedType = typeId;
            this.confidence = confidence;
        }

        /**
         * 群系已知、并且<b>已经认出结构类型</b>的观测（可以放心用来求解）。
         */
        public boolean identified()
        {
            return identifiedType != null && confidence > 0.0D;
        }

        /**
         * <b>补填群系</b>（2026-10-22 新增）。
         *
         * <p>调试包到达时，结构所在区块<b>往往还没加载</b> ⇒ 那时取群系拿不到
         * （{@code null}）⇒ 只能靠尺寸猜类型 ⇒ 沉船会被判成村庄（用户实测）。
         * 等到玩家真的走近了、区块加载了，再补一次群系就准了。</p>
         */
        public void setBiome(String value)
        {
            if (this.biome == null || this.biome.isEmpty())
            {
                this.biome = value;
            }
        }

        /**
         * 定位是否<b>精确</b>。
         *
         * <p>true = 区块坐标取自<b>起始片</b>（{@code DebugStructureInfo.Piece.isStart()}），
         * 也就是服务器真正放置这个结构的那一格 ⇒ 可以直接当求解约束用。</p>
         *
         * <p>false = 只能拿到整体包围盒的最小角。对单区块结构（冰屋、沙漠金字塔…）
         * 它仍落在放置区块附近（±1），但对村庄 / 古代城市这种会往四周长的结构，
         * 最小角可能偏出好几格 ⇒ 这样的观测<b>不能</b>当约束用，只能当线索。</p>
         */
        public final boolean precise;

        public StructureObservation(int chunkX, int chunkZ, int sizeX, int sizeZ, boolean precise)
        {
            this(chunkX, chunkZ, sizeX, sizeZ, 0, 0, 0, precise, null);
        }

        public StructureObservation(int chunkX, int chunkZ, int sizeX, int sizeZ,
                int blocksX, int blocksY, int blocksZ, boolean precise, String biome)
        {
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.sizeX = sizeX;
            this.sizeZ = sizeZ;
            this.blocksX = blocksX;
            this.blocksY = blocksY;
            this.blocksZ = blocksZ;
            this.precise = precise;
            this.biome = biome;
        }

        public StructureObservation(int chunkX, int chunkZ, int sizeX, int sizeZ)
        {
            this(chunkX, chunkZ, sizeX, sizeZ, false);
        }

        @Override
        public String toString()
        {
            return "(" + chunkX + ", " + chunkZ + ") " + sizeX + "x" + sizeZ
                    + (precise ? "" : " [定位不精确]");
        }
    }

    /** 全部结构观测（按采集顺序）。 */
    private static final List<StructureObservation> STRUCTURES = new ArrayList<>();

    /** 服务端下发的种子值（登录 / 重生包），没采到时为 {@code null}。 */
    private static volatile Long serverSeed;

    /** 采到种子值时的服务器标识（换服时才知道该不该清）。 */
    private static volatile String serverSeedKey;

    /** 采到种子值时的维度名（仅用于显示）。 */
    private static volatile String serverSeedSource;

    private SeedCrackObservations()
    {
    }

    /** 记录一条结构观测。 */
    public static void addStructure(int chunkX, int chunkZ, int sizeX, int sizeZ, boolean precise)
    {
        addStructure(chunkX, chunkZ, sizeX, sizeZ, 0, 0, 0, precise);
    }

    /** 记录一条结构观测（含方块级包围盒尺寸）。 */
    public static void addStructure(int chunkX, int chunkZ, int sizeX, int sizeZ,
            int blocksX, int blocksY, int blocksZ, boolean precise)
    {
        addStructure(chunkX, chunkZ, sizeX, sizeZ, blocksX, blocksY, blocksZ, precise, null);
    }

    /** 记录一条结构观测（含方块级包围盒尺寸与所在群系）。 */
    public static StructureObservation addStructure(int chunkX, int chunkZ, int sizeX, int sizeZ,
            int blocksX, int blocksY, int blocksZ, boolean precise, String biome)
    {
        StructureObservation observation = new StructureObservation(chunkX, chunkZ, sizeX, sizeZ,
                blocksX, blocksY, blocksZ, precise, biome);

        synchronized (STRUCTURES)
        {
            STRUCTURES.add(observation);
        }

        return observation;
    }

    /** 记录一条结构观测（定位不精确）。 */
    public static void addStructure(int chunkX, int chunkZ, int sizeX, int sizeZ)
    {
        addStructure(chunkX, chunkZ, sizeX, sizeZ, false);
    }

    /** <b>可以当求解约束用</b>的观测（定位精确的）。 */
    /** 已记录观测里，<b>群系已知</b>的条数（群系是判定结构类型最硬的判据）。 */
    public static int biomeKnownCount()
    {
        int count = 0;

        synchronized (STRUCTURES)
        {
            for (StructureObservation observation : STRUCTURES)
            {
                if (observation.biome != null && observation.biome.isEmpty() == false)
                {
                    count++;
                }
            }
        }

        return count;
    }

    /** 已记录观测里，<b>群系未知</b>的条数。 */
    public static int biomeUnknownCount()
    {
        return structureCount() - biomeKnownCount();
    }

    /**
     * <b>可以只靠群系来用的观测</b>（群系已知才用）。
     */
    public static List<StructureObservation> preciseStructures()
    {
        List<StructureObservation> out = new ArrayList<>();

        synchronized (STRUCTURES)
        {
            for (StructureObservation observation : STRUCTURES)
            {
                if (observation.precise)
                {
                    out.add(observation);
                }
            }
        }

        return out;
    }

    /** 定位不精确的观测条数（只能当线索，不能当约束）。 */
    public static int impreciseCount()
    {
        int count = 0;

        synchronized (STRUCTURES)
        {
            for (StructureObservation observation : STRUCTURES)
            {
                if (observation.precise == false)
                {
                    ++count;
                }
            }
        }

        return count;
    }

    /** 全部结构观测的快照。 */
    public static List<StructureObservation> structures()
    {
        synchronized (STRUCTURES)
        {
            return new ArrayList<>(STRUCTURES);
        }
    }

    /** 结构观测条数。 */
    public static int structureCount()
    {
        synchronized (STRUCTURES)
        {
            return STRUCTURES.size();
        }
    }

    /** 记录服务端下发的种子值。 */
    public static void setServerSeed(long seed, String source, String serverKey)
    {
        serverSeed = seed;
        serverSeedSource = source;
        serverSeedKey = serverKey;
    }

    /**
     * 把已采集的种子指纹绑定到当前服务器。
     *
     * <p>登录包到达时连接可能还没建好，{@code currentKey()} 往往是 {@code unknown}；
     * 等地址稳定后再补一次绑定，这样换服时才能正确判断「这个指纹是不是别的服的」。</p>
     */
    public static void bindServerKey(String serverKey)
    {
        serverSeedKey = serverKey;
    }

    /** 服务端下发的种子值（没采到时为 {@code null}）。 */
    public static Long serverSeed()
    {
        return serverSeed;
    }

    /** 种子值所属的服务器标识。 */
    public static String serverSeedKey()
    {
        return serverSeedKey;
    }

    /** 种子值的来源描述。 */
    public static String serverSeedSource()
    {
        return serverSeedSource == null ? "未知" : serverSeedSource;
    }

    /**
     * 按「尺寸」把结构观测分组。
     *
     * <p>调试订阅只给包围盒，<b>不告诉你是哪种结构</b>。但不同结构的包围盒尺寸差别很大
     * （单区块 / 3x3 / 5x5…），可以先用尺寸把观测分堆，再对每一堆尝试所有
     * 「尺寸可能匹配」的结构集参数 —— 求解出的解会自己说明是哪种结构。</p>
     *
     * @return 尺寸键（{@code sizeX x sizeZ}）→ 观测列表
     */
    public static Map<String, List<StructureObservation>> bySize()
    {
        Map<String, List<StructureObservation>> out = new LinkedHashMap<>();

        for (StructureObservation observation : structures())
        {
            String key = observation.sizeX + "x" + observation.sizeZ;

            out.computeIfAbsent(key, k -> new ArrayList<>()).add(observation);
        }

        return out;
    }

    /**
     * 按「包围盒方块级尺寸」把观测分组。
     *
     * <p>不同结构的模板大小差别很大（冰屋 7×8×7、沙漠金字塔 21×21×21、丛林神庙 12×14×15…），
     * 所以尺寸是最容易看出来的「这是哪种结构」的线索。
     * <b>同尺寸的仍可能是多种结构</b>（沉船 / 废弃传送门 / 海底废墟都常在 13×13×13 附近），
     * 最终还得靠类型表。</p>
     *
     * @return 尺寸键 → 观测条数
     */
    public static Map<String, Integer> byBlockSize()
    {
        Map<String, Integer> out = new LinkedHashMap<>();

        synchronized (STRUCTURES)
        {
            for (StructureObservation observation : STRUCTURES)
            {
                String key = observation.sizeX + "x" + observation.sizeZ + " (区块)"
                        + " / " + observation.blocksX + "x" + observation.blocksY + "x" + observation.blocksZ
                        + " (方块)";

                out.merge(key, 1, Integer::sum);
            }
        }

        return out;
    }

    /**
     * 清空结构观测（<b>保留</b>服务端下发的种子值）。
     *
     * <p>2026-10-22 修：原来换服时调 {@link #clear()}，把登录包里抓到的
     * 「服务端种子值」一起清了 —— 而那个值很可能<b>就是答案本身</b>。
     * 现在分两个：{@link #clear()} 只清结构观测，{@link #clearAll()} 才全清。</p>
     */
    public static void clear()
    {
        synchronized (STRUCTURES)
        {
            STRUCTURES.clear();
        }
    }

    /** 全清（结构观测 + 服务端种子值）。 */
    public static void clearAll()
    {
        clear();
        serverSeed = null;
        serverSeedKey = null;
        serverSeedSource = null;
    }
}
