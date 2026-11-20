package ink.xiuming.xtweak.feature.seedmap;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

import ink.xiuming.xtweak.compat.MinecraftVersion;
import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.feature.XtweakLog;

public final class SeedMapEngine
{
    private static final String LOG_TAG = SeedMapFeature.LOG_TAG;

    private static final int[] STEPS = {4, 16, 64, 256};

    private static final double MIN_CELL_PIXELS = 4.0D;

    private static final int BIOME_CELL_BUDGET = 40_000;

    private static final int VIEW_ALIGN = 8;

    private static final int MARGIN_CELLS = 8;

    private static final int ORIGIN_ALIGN = 8;

    private static final int MAX_CELLS = 400_000;

    private static final int MAX_VIEWS = 4;

    private static final int MAX_STRUCTURE_CACHE = 24;

    private static final int STRUCTURE_QUANTUM = 256;

    private static final SeedMapEngine INSTANCE = new SeedMapEngine();

    public static SeedMapEngine get()
    {
        return INSTANCE;
    }

    public Snapshot snapshot()
    {
        return this.snapshot;
    }


    public record Snapshot(String worldId, long seed, int mc, int dimension)
    {
    }

    private record ViewKey(Snapshot snapshot, int step, int originX, int originZ, int cols, int rows)
    {
    }

    public static final class BiomeView
    {
        private final int step;
        private final int originX;
        private final int originZ;
        private final int cols;
        private final int rows;
        private final int[] biomes;

        private BiomeView(ViewKey key, int[] biomes)
        {
            this.step = key.step();
            this.originX = key.originX();
            this.originZ = key.originZ();
            this.cols = key.cols();
            this.rows = key.rows();
            this.biomes = biomes;
        }

        public int step()
        {
            return this.step;
        }

        public int originX()
        {
            return this.originX;
        }

        public int originZ()
        {
            return this.originZ;
        }

        public int cols()
        {
            return this.cols;
        }

        public int rows()
        {
            return this.rows;
        }

        public int at(int col, int row)
        {
            if (col < 0 || col >= this.cols || row < 0 || row >= this.rows)
            {
                return -1;
            }

            return this.biomes[row * this.cols + col];
        }
    }

    private volatile Snapshot snapshot;

    private boolean seedDataRequested;

    private final Map<ViewKey, BiomeView> views = new LinkedHashMap<>(8, 0.75f, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ViewKey, BiomeView> eldest)
        {
            return size() > MAX_VIEWS;
        }
    };

    private final Object viewLock = new Object();

    private ViewKey pendingView;

    private boolean workerBusy;

    private long workerHandle;

    private volatile Snapshot workerSnapshot;

    private long mainHandle;

    private Snapshot mainSnapshot;

    private int[] versionTable;

    private static final Map<Integer, int[]> STRUCTURE_CONFIGS = new java.util.concurrent.ConcurrentHashMap<>();

    private final Map<Long, List<SeedMapStructures.Found>> structureCache =
            new LinkedHashMap<>(8, 0.75f, true)
            {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, List<SeedMapStructures.Found>> eldest)
                {
                    if (size() > MAX_STRUCTURE_CACHE)
                    {
                        SeedMapEngine.this.structureKeys.remove(eldest.getKey());

                        return true;
                    }

                    return false;
                }
            };

    private final Map<Long, Density> structureKeys = new java.util.HashMap<>();

    /** 递增计数：每扫描完一批结构 +1，覆盖层用它决定是否要重算结构绘制缓存。 */
    private final AtomicInteger structureStamp = new AtomicInteger();

    private final Object structureLock = new Object();

    private StructureRequest pendingStructures;

    private boolean structureBusy;

    private long structureHandle;

    private volatile Snapshot structureSnapshot;

    private final ExecutorService structureWorker = Executors.newSingleThreadExecutor(new ThreadFactory()
    {
        private final AtomicInteger counter = new AtomicInteger();

        @Override
        public Thread newThread(Runnable runnable)
        {
            Thread thread = new Thread(runnable, "X-Tweak 种子地图结构 #" + this.counter.incrementAndGet());
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY + 1);

            return thread;
        }
    });

    /** 主线程要用的“附加结构”（要塞 / 出生点）结果。改到附属线程算，避免打开地图第一帧卡一下。 */
    private volatile List<SeedMapStructures.Found> strongholds = List.of();

    private volatile List<SeedMapStructures.Found> spawn = List.of();

    /** 上面两份结果对应的快照；为 null 表示还没算完（此时覆盖层先不画这两类图标）。 */
    private volatile Snapshot extrasLoadedSnapshot;

    private final Object extrasLock = new Object();

    private boolean extrasPending;

    /** 递增计数：每补算完一批附加结构 +1，覆盖层用它决定是否要失效结构绘制缓存。 */
    private final AtomicInteger extrasStamp = new AtomicInteger();

    /** 附属结构（要塞 / 出生点）专用线程：只做一次性的重活，不和群系采样、结构扫描抢线程。 */
    private final ExecutorService extrasWorker = Executors.newSingleThreadExecutor(new ThreadFactory()
    {
        @Override
        public Thread newThread(Runnable runnable)
        {
            Thread thread = new Thread(runnable, "X-Tweak 种子地图附属 #1");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY + 1);

            return thread;
        }
    });

    private final ExecutorService worker = Executors.newSingleThreadExecutor(new ThreadFactory()
    {
        private final AtomicInteger counter = new AtomicInteger();

        @Override
        public Thread newThread(Runnable runnable)
        {
            Thread thread = new Thread(runnable, "X-Tweak 种子地图采样 #" + this.counter.incrementAndGet());
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY + 1);

            return thread;
        }
    });

    private SeedMapEngine()
    {
    }


    public void refresh()
    {
        rebuildSnapshot();
    }

    public void refreshIfRequested()
    {
        if (this.seedDataRequested)
        {
            rebuildSnapshot();
        }
    }

    public Snapshot ensureSnapshot()
    {
        this.seedDataRequested = true;
        rebuildSnapshot();

        return this.snapshot;
    }

    private void rebuildSnapshot()
    {
        if (isSeedDataWanted() == false)
        {
            clear();

            return;
        }

        Long seed = SeedMapFeature.currentSeed();

        if (seed == null)
        {
            clear();

            return;
        }

        SeedMapWorldKey key = SeedMapWorldKey.current();

        if (key == null)
        {
            clear();

            return;
        }

        Snapshot next = new Snapshot(key.id(), seed.longValue(), resolveMcVersion(), dimensionOf(key));

        if (next.equals(this.snapshot) == false)
        {
            clear();
            this.snapshot = next;

            XtweakLog.onStateChange(LOG_TAG + ".snapshot", LOG_TAG, "参数",
                    next, "{} 开始推算：种子 {} / 版本 {} / 维度 {}",
                    key.id(), seed, next.mc(), next.dimension());
        }
    }

    private boolean isSeedDataWanted()
    {
        return NativeSeedMap.available() && (this.seedDataRequested || SeedMapFeature.isEnabled());
    }

    private void clear()
    {
        // 不再因 snapshot 为空提前返回：停用时要能把结构 / 群系缓存和句柄一并清掉
        this.snapshot = null;

        synchronized (this.views)
        {
            this.views.clear();
        }

        synchronized (this.viewLock)
        {
            this.pendingView = null;
        }

        synchronized (this.structureCache)
        {
            this.structureCache.clear();
            this.structureKeys.clear();
        }

        synchronized (this.structureLock)
        {
            this.pendingStructures = null;
        }

        this.extrasLoadedSnapshot = null;
        this.strongholds = List.of();
        this.spawn = List.of();

        synchronized (this.extrasLock)
        {
            this.extrasPending = false;
        }
        this.workerSnapshot = null;
        this.structureSnapshot = null;

        if (this.mainHandle != 0)
        {
            try
            {
                NativeSeedMap.destroy(this.mainHandle);
            }
            catch (Throwable ignored)
            {
            }

            this.mainHandle = 0;
            this.mainSnapshot = null;
        }
    }

    /** 插件停用 / 卸载：丢掉快照、采样 / 结构缓存，并释放主线程用的原生句柄。 */
    public void release()
    {
        this.seedDataRequested = false;
        clear();
    }


    public BiomeView view(double cameraX, double cameraZ, double scale, int width, int height)
    {
        Snapshot snap = this.snapshot;

        if (snap == null || scale <= 0 || Double.isFinite(scale) == false || width <= 0 || height <= 0)
        {
            return null;
        }

        int step = chooseStep(scale, width, height);

        double halfWidth = width / 2.0D / scale;
        double halfHeight = height / 2.0D / scale;

        int minX = (int) Math.floor(cameraX - halfWidth);
        int maxX = (int) Math.ceil(cameraX + halfWidth);
        int minZ = (int) Math.floor(cameraZ - halfHeight);
        int maxZ = (int) Math.ceil(cameraZ + halfHeight);

        int align = step * ORIGIN_ALIGN;
        int originX = Math.floorDiv(minX, align) * align - MARGIN_CELLS * step;
        int originZ = Math.floorDiv(minZ, align) * align - MARGIN_CELLS * step;

        int cols = alignUp(ceilDiv(maxX - originX, step) + MARGIN_CELLS, VIEW_ALIGN);
        int rows = alignUp(ceilDiv(maxZ - originZ, step) + MARGIN_CELLS, VIEW_ALIGN);

        if (cols <= 0 || rows <= 0 || (long) cols * rows > MAX_CELLS)
        {
            return null;
        }

        ViewKey key = new ViewKey(snap, step, originX, originZ, cols, rows);

        synchronized (this.views)
        {
            BiomeView cached = this.views.get(key);

            if (cached != null)
            {
                return cached;
            }
        }

        request(key);

        synchronized (this.views)
        {
            for (BiomeView candidate : this.views.values())
            {
                if (candidate.step == step)
                {
                    return candidate;
                }
            }
        }

        return null;
    }

    private static int chooseStep(double scale, int width, int height)
    {
        for (int step : STEPS)
        {
            double cellPixels = step * scale;

            if (cellPixels < MIN_CELL_PIXELS)
            {
                continue;
            }

            if (cellsFor(width, height, cellPixels) > BIOME_CELL_BUDGET)
            {
                continue;
            }

            return step;
        }

        return STEPS[STEPS.length - 1];
    }

    private static long cellsFor(int width, int height, double cellPixels)
    {
        return (long) (width / cellPixels + 1.0D) * (long) (height / cellPixels + 1.0D);
    }

    private static int alignUp(int value, int stride)
    {
        int remainder = value % stride;

        return remainder == 0 ? value : value + stride - remainder;
    }

    private static int ceilDiv(int value, int divisor)
    {
        return -Math.floorDiv(-value, divisor);
    }


    private void request(ViewKey key)
    {
        synchronized (this.viewLock)
        {
            this.pendingView = key;

            if (this.workerBusy)
            {
                return;
            }

            this.workerBusy = true;
        }

        this.worker.execute(this::drainRequests);
    }

    private void drainRequests()
    {
        while (true)
        {
            ViewKey key;

            synchronized (this.viewLock)
            {
                key = this.pendingView;
                this.pendingView = null;

                if (key == null)
                {
                    this.workerBusy = false;

                    return;
                }
            }

            try
            {
                build(key);
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(LOG_TAG, "采样", "视野 ({}, {}) 采样失败：{}",
                        key.originX(), key.originZ(), throwable.toString());
            }
        }
    }

    private void build(ViewKey key)
    {
        if (key.snapshot().equals(this.snapshot) == false)
        {
            return;
        }

        long handle = workerHandleFor(key.snapshot());

        if (handle == 0)
        {
            return;
        }

        int[] data = new int[key.cols() * key.rows()];

        int rc = NativeSeedMap.biomes(handle, key.step(),
                key.originX() / key.step(), key.originZ() / key.step(),
                key.cols(), key.rows(), data);

        if (rc != 0 || key.snapshot().equals(this.snapshot) == false)
        {
            return;
        }

        synchronized (this.views)
        {
            this.views.put(key, new BiomeView(key, data));
        }
    }

    private long workerHandleFor(Snapshot snap)
    {
        if (this.workerHandle != 0 && snap.equals(this.workerSnapshot))
        {
            return this.workerHandle;
        }

        if (this.workerHandle != 0)
        {
            try
            {
                NativeSeedMap.destroy(this.workerHandle);
            }
            catch (Throwable ignored)
            {
            }

            this.workerHandle = 0;
        }

        long handle = NativeSeedMap.create();

        if (handle == 0)
        {
            return 0;
        }

        if (NativeSeedMap.init(handle, snap.mc(), snap.dimension(), snap.seed(), 0) != 0)
        {
            NativeSeedMap.destroy(handle);

            return 0;
        }

        this.workerHandle = handle;
        this.workerSnapshot = snap;

        return handle;
    }

    private long mainHandleFor(Snapshot snap)
    {
        if (this.mainHandle != 0 && snap.equals(this.mainSnapshot))
        {
            return this.mainHandle;
        }

        if (this.mainHandle != 0)
        {
            try
            {
                NativeSeedMap.destroy(this.mainHandle);
            }
            catch (Throwable ignored)
            {
            }

            this.mainHandle = 0;
        }

        long handle = NativeSeedMap.create();

        if (handle == 0)
        {
            return 0;
        }

        if (NativeSeedMap.init(handle, snap.mc(), snap.dimension(), snap.seed(), 0) != 0)
        {
            NativeSeedMap.destroy(handle);

            return 0;
        }

        this.mainHandle = handle;
        this.mainSnapshot = snap;

        return handle;
    }


    public List<SeedMapStructures.Found> structures(int minX, int minZ, int maxX, int maxZ,
            SeedMapFilter filter, int maxIcons)
    {
        Snapshot snap = this.snapshot;

        if (snap == null || SeedMapFeature.showStructures() == false)
        {
            return List.of();
        }

        int qx0 = Math.floorDiv(minX, STRUCTURE_QUANTUM);
        int qz0 = Math.floorDiv(minZ, STRUCTURE_QUANTUM);
        int qx1 = Math.floorDiv(maxX, STRUCTURE_QUANTUM);
        int qz1 = Math.floorDiv(maxZ, STRUCTURE_QUANTUM);
        long key = structureKey(snap, qx0, qz0, qx1, qz1, filter, maxIcons);

        synchronized (this.structureCache)
        {
            List<SeedMapStructures.Found> cached = this.structureCache.get(key);

            if (cached != null)
            {
                return cached;
            }
        }

        requestStructures(new StructureRequest(key, snap, qx0, qz0, qx1, qz1, filter, maxIcons));

        synchronized (this.structureCache)
        {
            List<SeedMapStructures.Found> fallback = null;

            for (Map.Entry<Long, List<SeedMapStructures.Found>> entry : this.structureCache.entrySet())
            {
                if (this.structureKeys.get(entry.getKey()) == null
                        || this.structureKeys.get(entry.getKey()).sameDensity(snap, maxIcons) == false)
                {
                    continue;
                }

                fallback = entry.getValue();
            }

            return fallback == null ? List.of() : fallback;
        }
    }

    private record Density(Snapshot snapshot, int maxIcons)
    {
        boolean sameDensity(Snapshot other, int otherMaxIcons)
        {
            return this.snapshot.equals(other) && this.maxIcons == otherMaxIcons;
        }
    }

    private static long structureKey(Snapshot snap, int qx0, int qz0, int qx1, int qz1,
            SeedMapFilter filter, int maxIcons)
    {
        long key = ((long) qx0 & 0xFFFFF) << 44 | ((long) qz0 & 0xFFFFF) << 24
                | ((long) qx1 & 0xFFF) << 12 | ((long) qz1 & 0xFFF);
        key = key * 31 + (filter == null ? 0 : filter.stamp());
        key = key * 31 + maxIcons;
        key = key * 31 + snap.seed();

        return key;
    }


    private record StructureRequest(long key, Snapshot snapshot, int qx0, int qz0, int qx1, int qz1,
                                     SeedMapFilter filter, int maxIcons)
    {
    }

    private void requestStructures(StructureRequest request)
    {
        synchronized (this.structureLock)
        {
            this.pendingStructures = request;

            if (this.structureBusy)
            {
                return;
            }

            this.structureBusy = true;
        }

        this.structureWorker.execute(this::drainStructureRequests);
    }

    private void drainStructureRequests()
    {
        while (true)
        {
            StructureRequest request;

            synchronized (this.structureLock)
            {
                request = this.pendingStructures;
                this.pendingStructures = null;

                if (request == null)
                {
                    this.structureBusy = false;

                    return;
                }
            }

            try
            {
                buildStructures(request);
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(LOG_TAG, "结构扫描", "视野 ({}, {}) 扫描失败：{}",
                        request.qx0(), request.qz0(), throwable.toString());
            }
        }
    }

    private void buildStructures(StructureRequest request)
    {
        Snapshot snap = request.snapshot();

        if (snap.equals(this.snapshot) == false)
        {
            return;
        }

        long handle = structureHandleFor(snap);

        if (handle == 0)
        {
            return;
        }

        List<SeedMapStructures.Found> found = SeedMapStructures.scan(handle, snap.mc(), snap.seed(),
                snap.dimension(), request.qx0() * STRUCTURE_QUANTUM, request.qz0() * STRUCTURE_QUANTUM,
                (request.qx1() + 1) * STRUCTURE_QUANTUM, (request.qz1() + 1) * STRUCTURE_QUANTUM,
                request.filter(), request.maxIcons());

        if (snap.equals(this.snapshot) == false)
        {
            return;
        }

        synchronized (this.structureCache)
        {
            this.structureCache.put(request.key(), found);
            this.structureKeys.put(request.key(),
                    new Density(snap, request.maxIcons()));
        }

        this.structureStamp.incrementAndGet();
    }

    private long structureHandleFor(Snapshot snap)
    {
        if (this.structureHandle != 0 && snap.equals(this.structureSnapshot))
        {
            return this.structureHandle;
        }

        if (this.structureHandle != 0)
        {
            try
            {
                NativeSeedMap.destroy(this.structureHandle);
            }
            catch (Throwable ignored)
            {
            }

            this.structureHandle = 0;
        }

        long handle = NativeSeedMap.create();

        if (handle == 0)
        {
            return 0;
        }

        if (NativeSeedMap.init(handle, snap.mc(), snap.dimension(), snap.seed(), 0) != 0)
        {
            NativeSeedMap.destroy(handle);

            return 0;
        }

        this.structureHandle = handle;
        this.structureSnapshot = snap;

        return handle;
    }

    public List<SeedMapStructures.Found> strongholds()
    {
        Snapshot snap = this.snapshot;

        if (snap == null || snap.dimension() != 0 || SeedMapFeature.showStructures() == false)
        {
            return List.of();
        }

        requestExtras(snap);

        // 还没算完就先返回空：宁可在打开地图的头几帧少画两个图标，也不要把同步重活压在渲染线程上。
        return snap.equals(this.extrasLoadedSnapshot) ? this.strongholds : List.of();
    }

    public List<SeedMapStructures.Found> spawn()
    {
        Snapshot snap = this.snapshot;

        if (snap == null || snap.dimension() != 0 || SeedMapFeature.showStructures() == false)
        {
            return List.of();
        }

        requestExtras(snap);

        return snap.equals(this.extrasLoadedSnapshot) ? this.spawn : List.of();
    }

    /** 覆盖层用它判断“要塞 / 出生点”是否又补算完一批，从而失效自己的结构绘制缓存。 */
    public int extrasStamp()
    {
        return this.extrasStamp.get();
    }

    /**
     * 要塞枚举（要迭代上百个）和出生点定位（要做世界范围群系搜索）都是同步重活。
     * 以前它们在渲染线程第一次画结构图标就地算完，打开地图会明显卡一下；
     * 现在丢到附属线程算，算完前先不画这两类图标，算完后的下一帧自动出现。
     */
    private void requestExtras(Snapshot snap)
    {
        synchronized (this.extrasLock)
        {
            if (this.extrasPending || snap.equals(this.extrasLoadedSnapshot))
            {
                return;
            }

            this.extrasPending = true;
        }

        try
        {
            this.extrasWorker.execute(() -> buildExtras(snap));
        }
        catch (Throwable throwable)
        {
            synchronized (this.extrasLock)
            {
                this.extrasPending = false;
            }

            XtweakLog.warn(LOG_TAG, "附加结构", "提交后台计算失败：{}", throwable.toString());
        }
    }

    private void buildExtras(Snapshot snap)
    {
        long handle = 0;

        try
        {
            // 用独立句柄：主线程的 viable() 还在用 mainHandle，不能让两个线程共用同一个原生 Generator。
            handle = NativeSeedMap.create();

            if (handle == 0)
            {
                return;
            }

            if (NativeSeedMap.init(handle, snap.mc(), snap.dimension(), snap.seed(), 0) != 0)
            {
                return;
            }

            List<SeedMapStructures.Found> strongholdList = snap.dimension() == 0
                    ? SeedMapStructures.strongholds(handle, snap.mc(), snap.seed())
                    : List.of();
            List<SeedMapStructures.Found> spawnList = SeedMapStructures.spawn(handle);

            if (snap.equals(this.snapshot) == false)
            {
                // 算的过程中换世界 / 换种子了：这条结果直接丢掉，等新快照再排一次。
                return;
            }

            this.strongholds = strongholdList;
            this.spawn = spawnList;
            this.extrasLoadedSnapshot = snap;
            this.extrasStamp.incrementAndGet();
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_TAG, "附加结构", "后台计算要塞 / 出生点失败：{}", throwable.toString());
        }
        finally
        {
            if (handle != 0)
            {
                try
                {
                    NativeSeedMap.destroy(handle);
                }
                catch (Throwable ignored)
                {
                }
            }

            synchronized (this.extrasLock)
            {
                this.extrasPending = false;
            }
        }
    }

    /** 覆盖层用它判断“后台结构扫描”是否又完成了一批，从而失效自己的结构绘制缓存。 */
    public int structureStamp()
    {
        return this.structureStamp.get();
    }

    public boolean viable(SeedMapStructure type, int blockX, int blockZ)
    {
        Snapshot snap = this.snapshot;

        if (snap == null)
        {
            return false;
        }

        long handle = mainHandleFor(snap);

        if (handle == 0)
        {
            return false;
        }

        return NativeSeedMap.structureViable(handle, type.nativeOrdinal(), blockX, blockZ) > 0;
    }

    static int[] structureConfig(SeedMapStructure type, int mc)
    {
        int cacheKey = (type.ordinal() << 8) | (mc & 0xFF);
        int[] cached = STRUCTURE_CONFIGS.get(Integer.valueOf(cacheKey));

        if (cached != null)
        {
            return cached;
        }

        int[] out = new int[3];

        if (NativeSeedMap.structureConfig(type.nativeOrdinal(), mc, out) != 0)
        {
            return null;
        }

        STRUCTURE_CONFIGS.put(Integer.valueOf(cacheKey), out);

        return out;
    }


    private int[] versionTable()
    {
        int[] table = this.versionTable;

        if (table == null)
        {
            int[] buffer = new int[32];
            int count = NativeSeedMap.versions(buffer);

            if (count <= 0)
            {
                table = new int[0];
            }
            else
            {
                table = new int[count];
                System.arraycopy(buffer, 0, table, 0, count);
            }

            this.versionTable = table;
        }

        return table;
    }

    private int resolveMcVersion()
    {
        int[] table = versionTable();

        if (table.length == 0)
        {
            return 0;
        }

        Object value = SeedMapConfigs.VERSION.getOptionListValue();
        SeedMapVersion selected = value instanceof SeedMapVersion version
                ? version
                : SeedMapVersion.AUTO;

        if (selected.isAuto() == false)
        {
            int index = selected.index();

            return index >= 0 && index < table.length ? table[index] : table[table.length - 1];
        }

        MinecraftVersion current = MinecraftVersion.current();

        for (int index = table.length - 1; index >= 0; index--)
        {
            String name = versionNameOf(index);

            if (name != null && current.isAtLeast(name))
            {
                return table[index];
            }
        }

        return table[0];
    }

    private static String versionNameOf(int index)
    {
        return switch (index)
        {
            case 0 -> "1.21.5";
            case 1 -> "1.21.6";
            case 2 -> "1.21.9";
            case 3 -> "1.21.11";
            default -> null;
        };
    }

    private static int dimensionOf(SeedMapWorldKey key)
    {
        String dimension = key.dimension();

        if (dimension.endsWith("the_nether"))
        {
            return -1;
        }

        if (dimension.endsWith("the_end"))
        {
            return 1;
        }

        return 0;
    }


    public void checkStructureTable()
    {
        try
        {
            if (NativeSeedMap.available() == false)
            {
                return;
            }

            int nativeCount = NativeSeedMap.structureTypeCount();

            int javaCount = 0;

            for (SeedMapStructure type : SeedMapStructure.values())
            {
                if (type.nativeOrdinal() >= 0)
                {
                    javaCount++;
                }
            }

            if (nativeCount != javaCount)
            {
                XtweakLog.error(LOG_TAG, "自检",
                        "结构类型数量不一致：原生库 {} 项，Java 枚举 {} 项 —— "
                                + "结构图标会画在错误的位置上，请检查 SeedMapStructure 的顺序",
                        nativeCount, javaCount);
            }
        }
        catch (Throwable ignored)
        {
        }
    }
}
