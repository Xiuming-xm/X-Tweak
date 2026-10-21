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
        /** 结构起始区块 X。 */
        public final int chunkX;

        /** 结构起始区块 Z。 */
        public final int chunkZ;

        /** 包围盒在 X 方向的区块跨度（1 = 单区块结构）。 */
        public final int sizeX;

        /** 包围盒在 Z 方向的区块跨度。 */
        public final int sizeZ;

        public StructureObservation(int chunkX, int chunkZ, int sizeX, int sizeZ)
        {
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.sizeX = sizeX;
            this.sizeZ = sizeZ;
        }

        @Override
        public String toString()
        {
            return "(" + chunkX + ", " + chunkZ + ") " + sizeX + "x" + sizeZ;
        }
    }

    /** 全部结构观测（按采集顺序）。 */
    private static final List<StructureObservation> STRUCTURES = new ArrayList<>();

    /** 服务端下发的种子值（登录 / 重生包），没采到时为 {@code null}。 */
    private static volatile Long serverSeed;

    /** 采到种子值时的维度名（仅用于显示）。 */
    private static volatile String serverSeedSource;

    private SeedCrackObservations()
    {
    }

    /** 记录一条结构观测。 */
    public static void addStructure(int chunkX, int chunkZ, int sizeX, int sizeZ)
    {
        synchronized (STRUCTURES)
        {
            STRUCTURES.add(new StructureObservation(chunkX, chunkZ, sizeX, sizeZ));
        }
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
    public static void setServerSeed(long seed, String source)
    {
        serverSeed = seed;
        serverSeedSource = source;
    }

    /** 服务端下发的种子值（没采到时为 {@code null}）。 */
    public static Long serverSeed()
    {
        return serverSeed;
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

    /** 清空全部观测（换世界 / 换服务器时调用）。 */
    public static void clear()
    {
        synchronized (STRUCTURES)
        {
            STRUCTURES.clear();
        }

        serverSeed = null;
        serverSeedSource = null;
    }
}
