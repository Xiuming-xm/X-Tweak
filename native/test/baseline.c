
#include <stdio.h>

#include "generator.h"
#include "finders.h"
#include "biomes.h"

int main(void)
{
    Generator g;

    setupGenerator(&g, MC_1_21_11, 0);
    applySeed(&g, DIM_OVERWORLD, 0);

    printf("mcVersion            = %d\n", (int) MC_1_21_11);
    printf("structureTypeCount   = %d\n", (int) FEATURE_NUM);

    printf("biome(0,0)           = %d\n", getBiomeAt(&g, 4, 0, 63, 0));
    printf("biome(32,32)         = %d\n", getBiomeAt(&g, 4, 32, 63, 32));
    printf("biome(-64,-64)       = %d\n", getBiomeAt(&g, 4, -64, 63, -64));

    StructureConfig sc;

    if (getStructureConfig(Village, MC_1_21_11, &sc))
    {
        printf("village regionSize   = %d (chunkRange %d, dim %d)\n",
                (int) sc.regionSize, (int) sc.chunkRange, (int) sc.dim);
    }

    for (int rx = -1; rx <= 1; rx++)
    {
        for (int rz = -1; rz <= 1; rz++)
        {
            Pos pos = {0, 0};

            int ok = getStructurePos(Village, MC_1_21_11, 0, rx, rz, &pos);

            printf("village(%2d,%2d)       = %d -> %d,%d\n", rx, rz, ok, pos.x, pos.z);
        }
    }

    StrongholdIter sh;
    int remaining = 0;

    initFirstStronghold(&sh, MC_1_21_11, 0);

    for (int i = 0; i < 3; i++)
    {
        remaining = nextStronghold(&sh, &g);

        if (remaining < 0)
        {
            break;
        }

        printf("stronghold[%d]        = %d,%d\n", i, sh.pos.x, sh.pos.z);
    }

    return 0;
}
