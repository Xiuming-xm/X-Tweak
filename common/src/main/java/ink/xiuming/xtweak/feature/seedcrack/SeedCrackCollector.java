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

    /** 维度 → (矿种 → 数量)。 */
    private static final Map<String, Map<String, Integer>> ORES = new LinkedHashMap<>();

    /** 维度 → (矿种 → 数量，只统计裸露的)。 */
    private static final Map<String, Map<String, Integer>> EXPOSED_ORES = new LinkedHashMap<>();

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

    /** 深层矿物扫描的层游标（每轮扫 32 层，轮转覆盖整列）。 */
    private static int oreLayerCursor;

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

                    trim(BIOME.get(dimension));
                }
            }
        }

        // 矿物：深层扫描（每轮只扫 32 层，轮转覆盖整列）
        if (PersonalConfig.SeedCrack.COLLECT_ORES.getBooleanValue())
        {
            int layerStart = oreLayerCursor;
            oreLayerCursor = (oreLayerCursor + 32) % Math.max(32, maxY - minY);
            int layerEnd = Math.min(maxY, layerStart + 32);

            for (int y = layerStart; y < layerEnd; y++)
            {
                scanLayer(level, dimension, chunkX, chunkZ, y, false);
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
                else if (isOre(id))
                {
                    // 矿物：分「全部」与「只算裸露」两份。
                    //
                    // 为什么要分开：有些服务器用**假矿插件**（反 X 射线）把地里的真矿换成
                    // 假的 —— 统计全量会被污染。而**裸露**的矿（旁边就是空气）
                    // 几乎不会被假矿插件动（玩家本来就看得见），所以只统计裸露的更可信。
                    ORES.computeIfAbsent(dimension, d -> new LinkedHashMap<>())
                            .merge(id, 1, Integer::sum);

                    if (PersonalConfig.SeedCrack.ONLY_EXPOSED_ORES.getBooleanValue() == false
                            || isExposed(level, pos))
                    {
                        EXPOSED_ORES.computeIfAbsent(dimension, d -> new LinkedHashMap<>())
                                .merge(id, 1, Integer::sum);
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
        trim(histogram);
    }

    /**
     * <b>每个维度最多保留多少条采集记录</b>。
     *
     * <p>⚠ 2026-10-22 加：采集是「每秒 21 条、只增不减」的，跑图几小时会攒到
     * 几十 MB（每条一个 LinkedHashMap 节点 + 一个新建的 String）。
     * 这些数据只是「粗比对」用的统计量，不是要长期保存的观测 ⇒ 超出就丢最旧的。</p>
     */
    private static final int MAX_ENTRIES_PER_DIMENSION = 20000;

    /**
     * 超出上限时丢最旧的（{@code LinkedHashMap} 保持插入顺序 ⇒ 第一个键就是最旧的）。
     */
    private static <V> void trim(Map<Long, V> map)
    {
        while (map.size() > MAX_ENTRIES_PER_DIMENSION)
        {
            java.util.Iterator<Long> iterator = map.keySet().iterator();

            if (iterator.hasNext() == false)
            {
                return;
            }

            iterator.next();
            iterator.remove();
        }
    }

    /**
     * <b>给已记录的结构观测补填群系</b>（主线程调用）。
     *
     * <p>⚠ 2026-10-22 新增：调试包到达时结构所在区块通常还没加载 ⇒ 那时取群系
     * 拿不到 ⇒ 只能靠尺寸猜类型（用户实测：6 个沉船被判成村庄，永远解不出来）。
     * 等玩家走近、区块加载之后再补一次，就准了。</p>
     */
    public static int resolveObservationBiomes(ClientLevel level)
    {
        if (level == null)
        {
            return 0;
        }

        int filled = 0;

        for (SeedCrackObservations.StructureObservation observation : SeedCrackObservations.structures())
        {
            if (observation.biome != null && observation.biome.isEmpty() == false)
            {
                continue;
            }

            int chunkX = observation.chunkX;
            int chunkZ = observation.chunkZ;

            if (level.getChunkSource().hasChunk(chunkX, chunkZ) == false)
            {
                continue;
            }

            try
            {
                BlockPos pos = new BlockPos(chunkX << 4, midHeight(level), chunkZ << 4);
                Holder<Biome> holder = level.getBiome(pos);

                if (holder == null)
                {
                    continue;
                }

                String biome = holder.unwrapKey().map(key -> key.identifier().toString()).orElse(null);

                if (biome != null)
                {
                    observation.setBiome(biome);
                    filled++;
                }
            }
            catch (RuntimeException | LinkageError ignored)
            {
                // 补不上就继续用尺寸判
            }
        }

        return filled;
    }

    /**
     * <b>扫描结构里的方块，认出它是哪种结构</b>（主线程调用）。
     *
     * <h2>为什么本地读就够了，不用发包</h2>
     *
     * <p>服务端只对「玩家够得着的方块」回应交互包（服务端会校验距离）⇒
     * 发包能问到的范围，客户端本地本来就能读（区块加载了就能读）⇒
     * 发包只会多一份「被反作弊踢」的风险，没有任何额外信息。
     * 所以这里走本地读：<b>零发包、零风险、还更快</b>。</p>
     *
     * @return 认出的观测条数（>0 说明有新的识别结果）
     */
    public static int scanStructures(ClientLevel level)
    {
        if (level == null)
        {
            return 0;
        }

        int identified = 0;

        for (SeedCrackObservations.StructureObservation observation : SeedCrackObservations.structures())
        {
            if (observation.bbox == null || observation.identified())
            {
                continue;
            }

            int[] box = observation.bbox;
            int minX = box[0];
            int minY = box[1];
            int minZ = box[2];
            int maxX = box[3];
            int maxY = box[4];
            int maxZ = box[5];

            // 体积上限：古代城市那种超大结构别把客户端卡住
            long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);

            if (volume <= 0L || volume > 400_000L)
            {
                continue;
            }

            // 整个包围盒的区块都得加载
            boolean loaded = true;

            for (int cx = minX >> 4; cx <= (maxX >> 4) && loaded; cx++)
            {
                for (int cz = minZ >> 4; cz <= (maxZ >> 4) && loaded; cz++)
                {
                    if (level.getChunkSource().hasChunk(cx, cz) == false)
                    {
                        loaded = false;
                    }
                }
            }

            if (loaded == false)
            {
                continue;
            }

            Map<String, Integer> histogram = new LinkedHashMap<>();
            net.minecraft.core.BlockPos.MutableBlockPos cursor = new net.minecraft.core.BlockPos.MutableBlockPos();

            for (int x = minX; x <= maxX; x++)
            {
                for (int y = minY; y <= maxY; y++)
                {
                    for (int z = minZ; z <= maxZ; z++)
                    {
                        cursor.set(x, y, z);
                        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                                .getKey(level.getBlockState(cursor).getBlock()).toString();

                        histogram.merge(id, 1, Integer::sum);
                    }
                }
            }

            SeedCrackIdentifier.Result result = SeedCrackIdentifier.identify(histogram, allowedTypes(observation));

            if (result.typeId != null)
            {
                observation.setIdentified(result.typeId, result.confidence);
                identified++;
            }
        }

        return identified;
    }

    /**
     * 这条观测允许参与识别的类型 id 列表。
     *
     * <p>三个限制取交集：①「扫描结构方式」限定的类型；② 群系允许的类型；
     * ③ 群系未知时不限（交给方块指纹自己判）。</p>
     */
    private static java.util.List<String> allowedTypes(
            SeedCrackObservations.StructureObservation observation)
    {
        java.util.List<String> scan = StructureSets.scanAllowedTypeIds();
        java.util.List<String> biome = StructureSets.typeIdsForBiome(observation.biome);

        if (scan.isEmpty() && biome.isEmpty())
        {
            return null;
        }

        java.util.List<String> out = new java.util.ArrayList<>();

        for (StructureSets.Type type : StructureSets.solvable())
        {
            if (scan.isEmpty() == false && scan.contains(type.id) == false)
            {
                continue;
            }

            if (biome.isEmpty() == false && biome.contains(type.id) == false)
            {
                continue;
            }

            out.add(type.id);
        }

        return out;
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

    /** 是否是「矿」方块（按 id 判定，覆盖原版与数据包加的矿）。 */
    private static boolean isOre(String id)
    {
        return id.endsWith("_ore") || id.contains("_ore_") || id.endsWith("ore");
    }

    /**
     * 这个方块<b>裸露</b>吗（六个面里至少有一个是空气/能透光的方块）。
     *
     * <p>用于过滤假矿插件：它们替换的是埋在地里、玩家看不见的矿，
     * 而裸露的矿几乎不会被动。</p>
     *
     * <p>邻块所在区块没加载时一律当作「不裸露」（宁可少算，不要把看不见的算进来）。</p>
     */
    private static boolean isExposed(ClientLevel level, BlockPos pos)
    {
        int[] dx = { 1, -1, 0, 0, 0, 0 };
        int[] dy = { 0, 0, 1, -1, 0, 0 };
        int[] dz = { 0, 0, 0, 0, 1, -1 };

        for (int i = 0; i < 6; i++)
        {
            BlockPos near = pos.offset(dx[i], dy[i], dz[i]);

            if (level.getChunkSource().hasChunk(near.getX() >> 4, near.getZ() >> 4) == false)
            {
                continue;
            }

            BlockState state = level.getBlockState(near);

            if (state != null && state.isAir())
            {
                return true;
            }
        }

        return false;
    }

    /** 某维度的矿物统计（全部）。 */
    public static Map<String, Integer> oresOf(String dimension)
    {
        return ORES.getOrDefault(dimension, Map.of());
    }

    /** 某维度的矿物统计（只算裸露的）。 */
    public static Map<String, Integer> exposedOresOf(String dimension)
    {
        return EXPOSED_ORES.getOrDefault(dimension, Map.of());
    }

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
        int ores = 0;
        int exposed = 0;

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

        for (Map<String, Integer> map : ORES.values())
        {
            ores += map.values().stream().mapToInt(Integer::intValue).sum();
        }

        for (Map<String, Integer> map : EXPOSED_ORES.values())
        {
            exposed += map.values().stream().mapToInt(Integer::intValue).sum();
        }

        return "基岩 " + bedrock + " / 群系 " + biome + " / 地表 " + terrain
                + " / 矿物 " + ores + "（裸露 " + exposed + "） / 末地柱 " + END_SPIKES.size();
    }

    /** 清空全部采集数据（换服务器 / 玩家手动清空时调用）。 */
    public static void clear()
    {
        BEDROCK.clear();
        BIOME.clear();
        TERRAIN.clear();
        ORES.clear();
        EXPOSED_ORES.clear();
        END_SPIKES.clear();
        oreLayerCursor = 0;
    }
}
