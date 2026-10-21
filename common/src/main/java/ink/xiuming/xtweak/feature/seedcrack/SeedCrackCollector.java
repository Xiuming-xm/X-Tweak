package ink.xiuming.xtweak.feature.seedcrack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ink.xiuming.xtweak.config.PersonalConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * <b>客户端区块采集</b> —— 基岩 / 群系 / 地物 / 末地柱。
 *
 * <h2>为什么客户端能采到这些</h2>
 *
 * <p>1.21 多人服客户端只接收服务端算好的区块（没有生成路径），但收到的区块里
 * <b>带着方块状态、群系调色板</b>，这些正是种子破解的观测面：</p>
 * <ul>
 *   <li><b>基岩</b>：下界 y=0 的「地板基岩」与 y=123 的「天花板基岩」图案依赖世界种子
 *       （overworld 的基岩也依赖完整 64 位种子）；</li>
 *   <li><b>群系</b>：群系噪声由完整 64 位种子驱动 ⇒ 极廉价的前向过滤器；</li>
 *   <li><b>地物</b>：地表方块种类分布（前向比对的辅助信号）；</li>
 *   <li><b>末地柱</b>：末地基岩帽的排列由 {@code nextLong(worldSeed) & 0xFFFF} 决定
 *       ⇒ 16 位信息量，且 SeedGuard 之类不防它。</li>
 * </ul>
 *
 * <h2>采样策略（不卡顿）</h2>
 *
 * <p>每 20 tick 只采<b>一个</b>区块（轮转式），每个区块只扫若干层
 * （基岩层 + 地表层），不整块遍历 384 层。</p>
 *
 * <p>只采<b>已经加载</b>的区块（{@code hasChunk}），绝不因为采样去请求新区块。</p>
 */
public final class SeedCrackCollector
{
    /** 每隔多少 tick 采一个区块。 */
    private static final int SAMPLE_INTERVAL = 20;

    /** 采样半径（区块）。 */
    private static final int SAMPLE_RADIUS = 6;

    /** 维度 → (基岩方块位置 → 出现次数)。 */
    private static final Map<String, Map<Long, Integer>> BEDROCK = new LinkedHashMap<>();

    /** 维度 → (位置 → 群系 id)。 */
    private static final Map<String, Map<Long, String>> BIOME = new LinkedHashMap<>();

    /** 维度 → (区块 → 地表方块种类直方图摘要)。 */
    private static final Map<String, Map<Long, String>> TERRAIN = new LinkedHashMap<>();

    /** 末地柱：基岩帽的 (x, y, z)。 */
    private static final List<int[]> END_SPIKES = new ArrayList<>();

    /** 采样轮转游标。 */
    private static int cursor;

    /**
     * 每个维度最多记多少条基岩观测。
     *
     * <p>2026-10-22 加：原先没有上限，跑一会儿就是几万条（内存一直涨）。
     * 超过上限后<b>停止记基岩</b>（其它通道继续采）—— 宁可少一点也不要把内存吃光。</p>
     */
    private static final int BEDROCK_LIMIT_PER_DIMENSION = 8000;

    /** tick 计数。 */
    private static int ticks;

    private SeedCrackCollector()
    {
    }

    // ------------------------------------------------------------------
    // 采集
    // ------------------------------------------------------------------

    /** 每 tick 调用（由主循环驱动）。 */
    public static void onClientTick()
    {
        if (PersonalConfig.SeedCrack.COLLECT_BEDROCK.getBooleanValue() == false
                && PersonalConfig.SeedCrack.COLLECT_BIOME.getBooleanValue() == false
                && PersonalConfig.SeedCrack.COLLECT_TERRAIN.getBooleanValue() == false
                && PersonalConfig.SeedCrack.COLLECT_END_SPIKES.getBooleanValue() == false)
        {
            return;
        }

        if (++ticks % SAMPLE_INTERVAL != 0)
        {
            return;
        }

        try
        {
            sampleOnce();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 采集失败不影响游戏
        }
    }

    private static void sampleOnce()
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft == null ? null : minecraft.level;
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (level == null || player == null)
        {
            return;
        }

        String dimension = level.dimension().identifier().toString();
        int centerX = player.getBlockX() >> 4;
        int centerZ = player.getBlockZ() >> 4;

        // 轮转地挑一个区块采
        int span = SAMPLE_RADIUS * 2 + 1;
        int index = (cursor++ % (span * span));
        int dx = index % span - SAMPLE_RADIUS;
        int dz = index / span - SAMPLE_RADIUS;
        int chunkX = centerX + dx;
        int chunkZ = centerZ + dz;

        if (level.getChunkSource().hasChunk(chunkX, chunkZ) == false)
        {
            return;
        }

        boolean end = "minecraft:the_end".equals(dimension);
        int minY = level.getMinY();
        int maxY = level.getMaxY();

        // 基岩层（世界底部）+ 世界顶部
        if (PersonalConfig.SeedCrack.COLLECT_BEDROCK.getBooleanValue())
        {
            for (int y = minY; y < Math.min(minY + 4, maxY); y++)
            {
                scanLayer(level, dimension, chunkX, chunkZ, y, true);
            }

            for (int y = Math.max(maxY - 4, minY); y < maxY; y++)
            {
                scanLayer(level, dimension, chunkX, chunkZ, y, true);
            }
        }

        // 地表层（地物）
        if (PersonalConfig.SeedCrack.COLLECT_TERRAIN.getBooleanValue())
        {
            int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, chunkX << 4, chunkZ << 4);

            for (int y = Math.max(minY, surface - 3); y < Math.min(surface + 2, maxY); y++)
            {
                scanLayer(level, dimension, chunkX, chunkZ, y, false);
            }
        }

        // 群系（每 4 格采一个点）
        if (PersonalConfig.SeedCrack.COLLECT_BIOME.getBooleanValue())
        {
            for (int lx = 0; lx < 16; lx += 4)
            {
                for (int lz = 0; lz < 16; lz += 4)
                {
                    BlockPos pos = new BlockPos((chunkX << 4) + lx, midHeight(level), (chunkZ << 4) + lz);
                    Holder<Biome> holder = level.getBiome(pos);

                    if (holder == null)
                    {
                        continue;
                    }

                    String id = holder.unwrapKey()
                            .map(key -> key.identifier().toString())
                            .orElse("unknown");

                    BIOME.computeIfAbsent(dimension, d -> new LinkedHashMap<>())
                            .put(pos.asLong(), id);
                }
            }
        }

        // 末地柱：末地维度里 y>60 的基岩
        if (end && PersonalConfig.SeedCrack.COLLECT_END_SPIKES.getBooleanValue())
        {
            for (int y = 60; y < Math.min(maxY, 110); y++)
            {
                scanEndSpikes(level, chunkX, chunkZ, y);
            }
        }
    }

    /** 世界的中间高度（群系采样用）。 */
    private static int midHeight(ClientLevel level)
    {
        int min = level.getMinY();
        int max = level.getMaxY();

        return min + (max - min) / 2;
    }

    /** 扫一层 16x16 的方块。 */
    private static void scanLayer(ClientLevel level, String dimension, int chunkX, int chunkZ, int y,
            boolean bedrockOnly)
    {
        Map<Long, String> histogram = TERRAIN.computeIfAbsent(dimension, d -> new LinkedHashMap<>());
        long chunkKey = (((long) chunkX) << 32) | (chunkZ & 0xFFFFFFFFL);
        StringBuilder summary = new StringBuilder(histogram.getOrDefault(chunkKey, ""));

        for (int lx = 0; lx < 16; lx++)
        {
            for (int lz = 0; lz < 16; lz++)
            {
                BlockPos pos = new BlockPos((chunkX << 4) + lx, y, (chunkZ << 4) + lz);
                BlockState state = level.getBlockState(pos);

                if (state == null || state.isAir())
                {
                    continue;
                }

                String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();

                if (id.endsWith("bedrock"))
                {
                    Map<Long, Integer> bedrock = BEDROCK.computeIfAbsent(dimension,
                            d -> new LinkedHashMap<>());

                    if (bedrock.size() < BEDROCK_LIMIT_PER_DIMENSION)
                    {
                        bedrock.merge(pos.asLong(), 1, Integer::sum);
                    }
                }
                else if (bedrockOnly == false)
                {
                    // 地表直方图：只记前 6 个种类，够做粗比对
                    if (summary.length() < 120)
                    {
                        summary.append(id).append(',');
                    }
                }
            }
        }

        histogram.put(chunkKey, summary.toString());
    }

    /** 末地柱基岩帽。 */
    private static void scanEndSpikes(ClientLevel level, int chunkX, int chunkZ, int y)
    {
        for (int lx = 0; lx < 16; lx++)
        {
            for (int lz = 0; lz < 16; lz++)
            {
                BlockPos pos = new BlockPos((chunkX << 4) + lx, y, (chunkZ << 4) + lz);
                BlockState state = level.getBlockState(pos);

                if (state == null)
                {
                    continue;
                }

                String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();

                if (id.endsWith("bedrock") == false)
                {
                    continue;
                }

                for (int[] spike : END_SPIKES)
                {
                    if (spike[0] == pos.getX() && spike[1] == pos.getY() && spike[2] == pos.getZ())
                    {
                        return;
                    }
                }

                END_SPIKES.add(new int[] { pos.getX(), pos.getY(), pos.getZ() });
            }
        }
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    /** 某维度的基岩观测（位置 → 次数）。 */
    public static Map<Long, Integer> bedrockOf(String dimension)
    {
        return BEDROCK.getOrDefault(dimension, Map.of());
    }

    /** 某维度的群系观测。 */
    public static Map<Long, String> biomeOf(String dimension)
    {
        return BIOME.getOrDefault(dimension, Map.of());
    }

    /** 某维度的地表直方图。 */
    public static Map<Long, String> terrainOf(String dimension)
    {
        return TERRAIN.getOrDefault(dimension, Map.of());
    }

    /** 末地柱基岩帽的观测。 */
    public static List<int[]> endSpikes()
    {
        return END_SPIKES;
    }

    /** 各类观测的条数（状态显示用）。 */
    public static String summary()
    {
        int bedrock = 0;
        int biome = 0;
        int terrain = 0;

        for (Map<Long, Integer> map : BEDROCK.values())
        {
            bedrock += map.size();
        }

        for (Map<Long, String> map : BIOME.values())
        {
            biome += map.size();
        }

        for (Map<Long, String> map : TERRAIN.values())
        {
            terrain += map.size();
        }

        return "基岩 " + bedrock + " / 群系 " + biome + " / 地表 " + terrain
                + " / 末地柱 " + END_SPIKES.size();
    }

    /** 清空全部采集数据（换服务器 / 玩家手动清空时调用）。 */
    public static void clear()
    {
        BEDROCK.clear();
        BIOME.clear();
        TERRAIN.clear();
        END_SPIKES.clear();
    }
}
