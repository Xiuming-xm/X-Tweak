package ink.xiuming.xtweak.feature.seedmap;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.ClickEvent;

import ink.xiuming.xtweak.feature.XtweakLog;

public final class SeedMapLocate
{
    private static final String LOG_TAG = SeedMapFeature.LOG_TAG;

    public record Hit(boolean biome, String id, String name, int x, int z, int distance)
    {
    }

    private static final int[] RING_RADII = {512, 2048, 6400, 16384, 32768, 131072};

    private static final int[] RING_SCALES = {16, 32, 64, 128, 128, 256};

    private static final int FINE_SCALE = 4;

    private static final int FINE_RADIUS = 96;

    private static final int MAX_REFINE = 48;

    private static final int MAX_RESULTS = 5;

    private static final int STRUCTURE_MAX_DISTANCE = 1_000_000;
    private static final int STRUCTURE_MAX_CELLS = 40_000;


    private static final List<Hit> results = new ArrayList<>();

    private static int index = -1;

    private static String lastQuery = "";

    private static int lastBiomeId = -1;

    private static SeedMapStructure lastStructure;

    private static final int SAME_SPOT = 64;

    private static SeedMapEngine.Snapshot historySnapshot;

    private static Object lastLevel;

    private static volatile boolean busy;

    private static long handle;
    private static SeedMapEngine.Snapshot handleKey;

    private static final ExecutorService worker = Executors.newSingleThreadExecutor(new ThreadFactory()
    {
        private final AtomicInteger counter = new AtomicInteger();

        @Override
        public Thread newThread(Runnable runnable)
        {
            Thread thread = new Thread(runnable, "X-Tweak 种子地图定位 #" + this.counter.incrementAndGet());
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY + 1);

            return thread;
        }
    });

    private SeedMapLocate()
    {
    }


    public static boolean hasHistory()
    {
        return results.isEmpty() == false;
    }

    public static void reset()
    {
        synchronized (results)
        {
            results.clear();
        }

        index = -1;
        lastQuery = "";
        lastBiomeId = -1;
        lastStructure = null;
        historySnapshot = null;
        lastLevel = null;
    }

    public static void onWorldUnavailable()
    {
        if (historySnapshot != null || results.isEmpty() == false || lastLevel != null)
        {
            reset();
        }
    }

    public static void onTick()
    {
        Minecraft client = Minecraft.getInstance();

        if (client.level == null || client.player == null)
        {
            onWorldUnavailable();

            return;
        }

        if (client.level != lastLevel)
        {
            reset();
            lastLevel = client.level;
        }

        SeedMapEngine.Snapshot now = SeedMapEngine.get().snapshot();

        if (now == null)
        {
            return;
        }

        if (historySnapshot == null)
        {
            historySnapshot = now;

            return;
        }

        if (now.equals(historySnapshot) == false)
        {
            reset();
        }
    }

    public static boolean isBusy()
    {
        return busy;
    }

    public static void next(Minecraft client)
    {
        if (SeedMapPlugin.isActive() == false)
        {
            return;
        }

        if (busy)
        {
            chat(client, SeedMapLocateTexts.busy());

            return;
        }

        List<Hit> snapshot;

        synchronized (results)
        {
            snapshot = List.copyOf(results);
        }

        if (snapshot.isEmpty())
        {
            chat(client, SeedMapLocateTexts.noHistory());

            return;
        }

        if (index + 1 < snapshot.size())
        {
            index++;
            print(client, snapshot.get(index), true);

            return;
        }

        SeedMapEngine.Snapshot snap = SeedMapEngine.get().snapshot();

        if (snap == null)
        {
            chat(client, SeedMapLocateTexts.notReady());

            return;
        }

        Hit last = snapshot.get(snapshot.size() - 1);
        int biomeId = lastBiomeId;
        SeedMapStructure structure = lastStructure;

        if (biomeId < 0 && structure == null)
        {
            chat(client, SeedMapLocateTexts.noHistory());

            return;
        }

        String subject = last.name();
        busy = true;

        worker.execute(() ->
        {
            try
            {
                List<Hit> found = structure != null
                        ? searchStructure(snap, structure, last.x(), last.z())
                        : searchBiome(snap, biomeId, last.x(), last.z());

                append(client, unvisited(found), subject);
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(LOG_TAG, "定位", "继续搜索失败：{}", throwable.toString());
                fail(client, throwable);
            }
        });
    }

    private static void append(Minecraft client, List<Hit> found, String subject)
    {
        busy = false;

        if (found.isEmpty())
        {
            client.execute(() -> chat(client, SeedMapLocateTexts.noMore(subject)));

            return;
        }

        int start;

        synchronized (results)
        {
            start = results.size();
            results.addAll(found);
        }

        index = start;

        Hit first = found.get(0);

        client.execute(() -> print(client, first, true));
    }

    private static List<Hit> unvisited(List<Hit> found)
    {
        if (found.isEmpty())
        {
            return found;
        }

        List<Hit> snapshot;

        synchronized (results)
        {
            snapshot = List.copyOf(results);
        }

        List<Hit> kept = new ArrayList<>(found.size());

        for (Hit hit : found)
        {
            boolean seen = false;

            for (Hit old : snapshot)
            {
                if (distanceSq(hit.x(), hit.z(), old.x(), old.z()) < (long) SAME_SPOT * SAME_SPOT)
                {
                    seen = true;

                    break;
                }
            }

            if (seen == false)
            {
                kept.add(hit);
            }
        }

        return kept;
    }

    public static void locateBiome(Minecraft client, int biome, String query)
    {
        if (begin(client) == false)
        {
            return;
        }

        SeedMapEngine engine = SeedMapEngine.get();
        SeedMapEngine.Snapshot snap = engine.snapshot();

        if (snap == null)
        {
            busy = false;
            chat(client, SeedMapLocateTexts.notReady());

            return;
        }

        chat(client, SeedMapLocateTexts.searching(SeedMapPalette.nameOf(biome)));

        worker.execute(() ->
        {
            try
            {
                List<Hit> found = searchBiome(snap, biome, originX(client), originZ(client));

                finish(client, found, query, SeedMapPalette.nameOf(biome), biome, null);
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(LOG_TAG, "定位", "群系搜索失败：{}", throwable.toString());
                fail(client, throwable);
            }
        });
    }

    public static void locateStructure(Minecraft client, SeedMapStructure type, String query)
    {
        if (begin(client) == false)
        {
            return;
        }

        SeedMapEngine engine = SeedMapEngine.get();
        SeedMapEngine.Snapshot snap = engine.snapshot();

        if (snap == null)
        {
            busy = false;
            chat(client, SeedMapLocateTexts.notReady());

            return;
        }

        if (type.dimension() != snap.dimension())
        {
            busy = false;
            chat(client, SeedMapLocateTexts.wrongDimension(type.displayName()));

            return;
        }

        chat(client, SeedMapLocateTexts.searching(type.displayName()));

        worker.execute(() ->
        {
            try
            {
                List<Hit> found = searchStructure(snap, type, originX(client), originZ(client));

                finish(client, found, query, type.displayName(), -1, type);
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(LOG_TAG, "定位", "结构搜索失败：{}", throwable.toString());
                fail(client, throwable);
            }
        });
    }


    private static boolean begin(Minecraft client)
    {
        if (SeedMapPlugin.isActive() == false)
        {
            return false;
        }

        if (NativeSeedMap.available() == false)
        {
            chat(client, SeedMapLocateTexts.noNative());

            return false;
        }

        if (SeedMapEngine.get().ensureSnapshot() == null)
        {
            chat(client, SeedMapLocateTexts.notReady());

            return false;
        }

        if (busy)
        {
            chat(client, SeedMapLocateTexts.busy());

            return false;
        }

        busy = true;

        return true;
    }

    private static void finish(Minecraft client, List<Hit> found, String query, String subject,
            int biomeId, SeedMapStructure structure)
    {
        busy = false;

        if (found.isEmpty())
        {
            client.execute(() -> chat(client, SeedMapLocateTexts.notFound(subject)));

            return;
        }

        synchronized (results)
        {
            results.clear();
            results.addAll(found);
        }

        index = 0;
        lastQuery = subject;
        lastBiomeId = biomeId;
        lastStructure = structure;

        client.execute(() -> print(client, found.get(0), false));
    }

    private static void fail(Minecraft client, Throwable throwable)
    {
        busy = false;

        client.execute(() -> chat(client, SeedMapLocateTexts.failed(throwable.toString())));
    }


    private static List<Hit> searchBiome(SeedMapEngine.Snapshot snap, int biome, int originX, int originZ)
    {
        // 后台线程可能在下一次 tick 前才跑到这里：停用后不要再碰原生库
        if (SeedMapPlugin.isActive() == false)
        {
            return List.of();
        }

        long gen = handleFor(snap);

        if (gen == 0)
        {
            return List.of();
        }

        String id = SeedMapPalette.keyOf(biome);
        String name = SeedMapPalette.nameOf(biome);

        int inner = 0;

        for (int stage = 0; stage < RING_RADII.length; stage++)
        {
            int outer = RING_RADII[stage];
            int scale = RING_SCALES[stage];

            List<int[]> coarse = scanRing(gen, originX, originZ, inner, outer, scale, biome);

            if (coarse.isEmpty() == false)
            {
                List<Hit> hits = refine(gen, originX, originZ, coarse, biome, id, name);

                if (hits.isEmpty() == false)
                {
                    return hits;
                }
            }

            inner = outer;
        }

        return List.of();
    }

    private static List<int[]> scanRing(long gen, int originX, int originZ,
            int inner, int outer, int scale, int biome)
    {
        List<int[]> hits = new ArrayList<>();

        collectBand(gen, originX, originZ, -outer, -inner - 1, -outer, outer, scale, biome, hits);
        collectBand(gen, originX, originZ, inner + 1, outer, -outer, outer, scale, biome, hits);
        collectBand(gen, originX, originZ, -inner, inner, -outer, -inner - 1, scale, biome, hits);
        collectBand(gen, originX, originZ, -inner, inner, inner + 1, outer, scale, biome, hits);

        if (hits.isEmpty())
        {
            return hits;
        }

        hits.sort(Comparator.comparingLong(hit -> distanceSq(hit[0], hit[1], originX, originZ)));

        return hits.size() > MAX_REFINE ? new ArrayList<>(hits.subList(0, MAX_REFINE)) : hits;
    }

    private static void collectBand(long gen, int originX, int originZ,
            int relX0, int relX1, int relZ0, int relZ1, int scale, int biome, List<int[]> hits)
    {
        if (relX1 < relX0 || relZ1 < relZ0)
        {
            return;
        }

        int x0 = Math.floorDiv(originX + relX0, scale);
        int x1 = Math.floorDiv(originX + relX1, scale);
        int z0 = Math.floorDiv(originZ + relZ0, scale);
        int z1 = Math.floorDiv(originZ + relZ1, scale);

        int w = x1 - x0 + 1;
        int h = z1 - z0 + 1;

        if (w <= 0 || h <= 0 || (long) w * h > 4_000_000L)
        {
            return;
        }

        int[] data = new int[w * h];

        if (NativeSeedMap.biomes(gen, scale, x0, z0, w, h, data) != 0)
        {
            return;
        }

        for (int row = 0; row < h; row++)
        {
            for (int col = 0; col < w; col++)
            {
                if (data[row * w + col] == biome)
                {
                    hits.add(new int[]{(x0 + col) * scale, (z0 + row) * scale});
                }
            }
        }
    }

    private static List<Hit> refine(long gen, int originX, int originZ, List<int[]> coarse,
            int biome, String id, String name)
    {
        List<Hit> hits = new ArrayList<>();
        Set<Long> seen = new HashSet<>();

        for (int[] point : coarse)
        {
            int[] fine = findNearestFine(gen, point[0], point[1], biome);

            if (fine == null)
            {
                continue;
            }

            if (seen.add(((long) fine[0] << 32) ^ (fine[1] & 0xFFFFFFFFL)) == false)
            {
                continue;
            }

            int distance = (int) Math.round(Math.sqrt(distanceSq(fine[0], fine[1], originX, originZ)));
            hits.add(new Hit(true, id, name, fine[0], fine[1], distance));

            if (hits.size() >= MAX_RESULTS)
            {
                break;
            }
        }

        hits.sort(Comparator.comparingInt(Hit::distance));

        return hits;
    }

    private static int[] findNearestFine(long gen, int x, int z, int biome)
    {
        int scale = FINE_SCALE;
        int x0 = Math.floorDiv(x - FINE_RADIUS, scale);
        int x1 = Math.floorDiv(x + FINE_RADIUS, scale);
        int z0 = Math.floorDiv(z - FINE_RADIUS, scale);
        int z1 = Math.floorDiv(z + FINE_RADIUS, scale);

        int w = x1 - x0 + 1;
        int h = z1 - z0 + 1;
        int[] data = new int[w * h];

        if (NativeSeedMap.biomes(gen, scale, x0, z0, w, h, data) != 0)
        {
            return null;
        }

        int bestX = 0;
        int bestZ = 0;
        long best = Long.MAX_VALUE;

        for (int row = 0; row < h; row++)
        {
            for (int col = 0; col < w; col++)
            {
                if (data[row * w + col] != biome)
                {
                    continue;
                }

                int bx = (x0 + col) * scale;
                int bz = (z0 + row) * scale;
                long d = distanceSq(bx, bz, x, z);

                if (d < best)
                {
                    best = d;
                    bestX = bx;
                    bestZ = bz;
                }
            }
        }

        return best == Long.MAX_VALUE ? null : new int[]{bestX, bestZ};
    }


    private static List<Hit> searchStructure(SeedMapEngine.Snapshot snap, SeedMapStructure type,
            int originX, int originZ)
    {
        // 同 searchBiome：停用后（含还在跑的后台任务）不要再碰原生库
        if (SeedMapPlugin.isActive() == false)
        {
            return List.of();
        }

        long gen = handleFor(snap);

        if (gen == 0)
        {
            return List.of();
        }

        if (type == SeedMapStructure.STRONGHOLD)
        {
            return nearestStrongholds(gen, snap, originX, originZ);
        }

        if (type == SeedMapStructure.WORLD_SPAWN)
        {
            int[] pos = new int[2];

            if (NativeSeedMap.spawn(gen, pos) != 0)
            {
                return List.of();
            }

            int distance = (int) Math.round(Math.sqrt(distanceSq(pos[0], pos[1], originX, originZ)));

            return List.of(new Hit(false, type.id(), type.displayName(), pos[0], pos[1], distance));
        }

        if (type.nativeOrdinal() < 0)
        {
            return List.of();
        }

        int[] config = SeedMapEngine.get().structureConfig(type, snap.mc());

        if (config == null || config[0] <= 0)
        {
            return List.of();
        }

        int regionBlocks = config[0] * 16;
        int cellX = Math.floorDiv(originX, regionBlocks);
        int cellZ = Math.floorDiv(originZ, regionBlocks);

        int[] pos = new int[2];
        long scanned = 0;

        for (int radius = 1; ; radius *= 2)
        {
            if ((long) radius * regionBlocks > STRUCTURE_MAX_DISTANCE)
            {
                break;
            }

            List<Hit> hits = new ArrayList<>();

            for (int dx = -radius; dx <= radius; dx++)
            {
                for (int dz = -radius; dz <= radius; dz++)
                {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius)
                    {
                        continue;
                    }

                    scanned++;

                    if (scanned > STRUCTURE_MAX_CELLS)
                    {
                        break;
                    }

                    if (NativeSeedMap.structurePos(type.nativeOrdinal(), snap.mc(), snap.seed(),
                            cellX + dx, cellZ + dz, pos) != 0)
                    {
                        continue;
                    }

                    if (NativeSeedMap.structureViable(gen, type.nativeOrdinal(), pos[0], pos[1]) <= 0)
                    {
                        continue;
                    }

                    int distance = (int) Math.round(Math.sqrt(distanceSq(pos[0], pos[1], originX, originZ)));
                    hits.add(new Hit(false, type.id(), type.displayName(), pos[0], pos[1], distance));

                    if (hits.size() >= MAX_RESULTS)
                    {
                        break;
                    }
                }

                if (scanned > STRUCTURE_MAX_CELLS)
                {
                    break;
                }
            }

            if (hits.isEmpty() == false)
            {
                hits.sort(Comparator.comparingInt(Hit::distance));

                return hits;
            }

            if (scanned > STRUCTURE_MAX_CELLS)
            {
                break;
            }
        }

        return List.of();
    }

    private static List<Hit> nearestStrongholds(long gen, SeedMapEngine.Snapshot snap,
            int originX, int originZ)
    {
        int[] buffer = new int[512];
        int count = NativeSeedMap.strongholds(gen, snap.mc(), snap.seed(), buffer, buffer.length / 2);

        if (count <= 0)
        {
            return List.of();
        }

        List<Hit> hits = new ArrayList<>(count);

        for (int i = 0; i < count; i++)
        {
            int x = buffer[i * 2];
            int z = buffer[i * 2 + 1];
            int distance = (int) Math.round(Math.sqrt(distanceSq(x, z, originX, originZ)));
            hits.add(new Hit(false, SeedMapStructure.STRONGHOLD.id(),
                    SeedMapStructure.STRONGHOLD.displayName(), x, z, distance));
        }

        hits.sort(Comparator.comparingInt(Hit::distance));

        return hits.size() > MAX_RESULTS ? new ArrayList<>(hits.subList(0, MAX_RESULTS)) : hits;
    }


    private static long handleFor(SeedMapEngine.Snapshot snap)
    {
        if (handle != 0 && snap.equals(handleKey))
        {
            return handle;
        }

        if (handle != 0)
        {
            try
            {
                NativeSeedMap.destroy(handle);
            }
            catch (Throwable ignored)
            {
            }

            handle = 0;
        }

        long created = NativeSeedMap.create();

        if (created == 0)
        {
            return 0;
        }

        if (NativeSeedMap.init(created, snap.mc(), snap.dimension(), snap.seed(), 0) != 0)
        {
            NativeSeedMap.destroy(created);

            return 0;
        }

        handle = created;
        handleKey = snap;

        return handle;
    }

    private static int originX(Minecraft client)
    {
        return client.player == null ? 0 : client.player.getBlockX();
    }

    private static int originZ(Minecraft client)
    {
        return client.player == null ? 0 : client.player.getBlockZ();
    }

    private static long distanceSq(int x, int z, int originX, int originZ)
    {
        long dx = x - originX;
        long dz = z - originZ;

        return dx * dx + dz * dz;
    }

    private static void chat(Minecraft client, Component message)
    {
        if (SeedMapPlugin.isActive() == false)
        {
            return;
        }

        try
        {
            client.gui.getChat().addMessage(message);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void print(Minecraft client, Hit hit, boolean viaNext)
    {
        if (SeedMapPlugin.isActive() == false)
        {
            return;
        }

        Component head = SeedMapLocateTexts.header(hit.name(), viaNext);

        Style style = Style.EMPTY
                .withColor(0x55FFFF)
                .withClickEvent(new ClickEvent.SuggestCommand(
                        "/tp @s " + hit.x() + " ~ " + hit.z()));

        Component coords = Component.literal("[" + hit.x() + ", " + hit.z() + "]").setStyle(style);

        client.gui.getChat().addMessage(
                Component.empty().append(head).append(coords)
                        .append(SeedMapLocateTexts.distance(hit.distance())));
    }
}
