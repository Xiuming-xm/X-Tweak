package ink.xiuming.xtweak.feature.seedmap;

import java.util.ArrayList;
import java.util.List;

public final class SeedMapStructures
{
    private static final int MIN_CELL_BUDGET = 8192;

    private static final int MAX_CELL_BUDGET = 40_000;

    private static final int CELLS_PER_ICON = 8;

    private static final int MIN_CELLS_PER_TYPE = 64;

    private static final int MAX_STRIDE = 4096;

    private static final int MAX_RARE_CELLS = 8192;

    public record Found(SeedMapStructure type, int x, int z)
    {
    }

    private record Plan(SeedMapStructure type,
                        int fromX, int toX, int fromZ, int toZ, int stride, boolean rare)
    {
        long cols()
        {
            return (long) this.toX - this.fromX + 1;
        }

        long rows()
        {
            return (long) this.toZ - this.fromZ + 1;
        }
    }

    private SeedMapStructures()
    {
    }

    static List<Found> scan(long handle, int mc, long seed, int dimension,
            int minX, int minZ, int maxX, int maxZ, SeedMapFilter filter, int maxIcons)
    {
        if (handle == 0)
        {
            return List.of();
        }

        List<Plan> plans = new ArrayList<>();
        int normalTypes = 0;

        for (SeedMapStructure type : SeedMapStructure.forDimension(dimension))
        {
            if (filter != null && filter.showsStructure(type) == false)
            {
                continue;
            }

            int[] config = SeedMapEngine.structureConfig(type, mc);

            if (config == null || config[0] <= 0)
            {
                continue;
            }

            int regionBlocks = config[0] * 16;

            int fromX = Math.floorDiv(minX, regionBlocks);
            int toX = Math.floorDiv(maxX, regionBlocks);
            int fromZ = Math.floorDiv(minZ, regionBlocks);
            int toZ = Math.floorDiv(maxZ, regionBlocks);

            if (toX < fromX || toZ < fromZ)
            {
                continue;
            }

            plans.add(new Plan(type, fromX, toX, fromZ, toZ, 1, type.rare()));

            if (type.rare() == false)
            {
                normalTypes++;
            }
        }

        if (plans.isEmpty())
        {
            return List.of();
        }

        int perType = Math.max(MIN_CELLS_PER_TYPE,
                cellBudget(maxIcons) / Math.max(1, normalTypes));

        List<Plan> sized = new ArrayList<>(plans.size());

        for (Plan plan : plans)
        {
            int stride = plan.rare()
                    ? strideFor(plan.cols(), plan.rows(), MAX_RARE_CELLS)
                    : strideFor(plan.cols(), plan.rows(), perType);

            sized.add(new Plan(plan.type(), plan.fromX(), plan.toX(),
                    plan.fromZ(), plan.toZ(), stride, plan.rare()));
        }

        List<Found> found = new ArrayList<>();
        int[] pos = new int[2];

        for (Plan plan : sized)
        {
            SeedMapStructure type = plan.type();
            int stride = plan.stride();

            int startX = alignUp(plan.fromX(), stride);
            int startZ = alignUp(plan.fromZ(), stride);

            for (int regX = startX; regX <= plan.toX(); regX += stride)
            {
                for (int regZ = startZ; regZ <= plan.toZ(); regZ += stride)
                {
                    if (NativeSeedMap.structurePos(type.nativeOrdinal(), mc, seed, regX, regZ, pos) != 0)
                    {
                        continue;
                    }

                    int x = pos[0];
                    int z = pos[1];

                    if (x < minX || x > maxX || z < minZ || z > maxZ)
                    {
                        continue;
                    }

                    if (NativeSeedMap.structureViable(handle, type.nativeOrdinal(), x, z) <= 0)
                    {
                        continue;
                    }

                    found.add(new Found(type, x, z));
                }
            }
        }

        return found;
    }

    private static int cellBudget(int maxIcons)
    {
        long wanted = (long) Math.max(1, maxIcons) * CELLS_PER_ICON;

        if (wanted < MIN_CELL_BUDGET)
        {
            return MIN_CELL_BUDGET;
        }

        return (int) Math.min(wanted, MAX_CELL_BUDGET);
    }

    private static int strideFor(long cols, long rows, int maxCells)
    {
        int stride = 1;

        while (stride < MAX_STRIDE && (cols / stride) * (rows / stride) > maxCells)
        {
            stride *= 2;
        }

        return stride;
    }

    private static int alignUp(int value, int stride)
    {
        if (stride <= 1)
        {
            return value;
        }

        int remainder = Math.floorMod(value, stride);

        return remainder == 0 ? value : value + (stride - remainder);
    }

    static List<Found> strongholds(long handle, int mc, long seed)
    {
        int[] buffer = new int[512];

        int count = NativeSeedMap.strongholds(handle, mc, seed, buffer, buffer.length / 2);

        if (count <= 0)
        {
            return List.of();
        }

        List<Found> found = new ArrayList<>(count);

        for (int i = 0; i < count; i++)
        {
            found.add(new Found(SeedMapStructure.STRONGHOLD, buffer[i * 2], buffer[i * 2 + 1]));
        }

        return found;
    }

    static List<Found> spawn(long handle)
    {
        if (handle == 0)
        {
            return List.of();
        }

        int[] pos = new int[2];

        if (NativeSeedMap.spawn(handle, pos) != 0)
        {
            return List.of();
        }

        return List.of(new Found(SeedMapStructure.WORLD_SPAWN, pos[0], pos[1]));
    }
}
