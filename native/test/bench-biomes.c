
#include <stdio.h>
#include <stdlib.h>
#include <time.h>

#include "generator.h"
#include "biomes.h"

static double nowMs(void)
{
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);

    return ts.tv_sec * 1000.0 + ts.tv_nsec / 1.0e6;
}

static double runOnce(Generator *g, int scale, int x, int z, int w, int h)
{
    Range r;
    r.scale = scale;
    r.x = x;
    r.z = z;
    r.sx = w;
    r.sz = h;
    r.y = 63;
    r.sy = 1;

    size_t len = getMinCacheSize(g, scale, w, 1, h);

    if (len == 0)
    {
        return -1.0;
    }

    int *cache = (int *) malloc(len * sizeof(int));

    if (cache == NULL)
    {
        return -1.0;
    }

    double t0 = nowMs();
    int rc = genBiomes(g, cache, r);
    double t1 = nowMs();

    free(cache);

    return rc == 0 ? t1 - t0 : -1.0;
}

int main(void)
{
    Generator g;

    setupGenerator(&g, MC_1_21_11, 0);
    applySeed(&g, DIM_OVERWORLD, 0x1234567890ABCDEFULL);

    struct
    {
        const char *name;
        int w, h;
    } sizes[] = {
        { "1080p / 格 4px（step 4, scale 1）", 480, 270 },
        { "1080p / 格 8px", 240, 135 },
        { "1080p / 格 16px", 120, 68 },
        { "1080p / 格 32px", 60, 34 },
        { "4K    / 格 4px", 960, 540 },
        { "4K    / 格 8px", 480, 270 },
        { "4K    / 格 16px", 240, 135 },
        { "4K    / 格 32px", 120, 68 },
    };

    printf("%-36s %8s %10s %10s\n", "场景", "格子数", "首次 ms", "稳态 ms");
    printf("---------------------------------------------------------------"
           "-------\n");

    for (size_t i = 0; i < sizeof(sizes) / sizeof(sizes[0]); i++)
    {
        int w = sizes[i].w;
        int h = sizes[i].h;

        double cold = runOnce(&g, 4, 1000, 1000, w, h);

        double hot = runOnce(&g, 4, 1000, 1000, w, h);

        double warm = runOnce(&g, 4, 1000 + w, 1000, w, h);

        printf("%-36s %8d %10.1f %10.1f  (平移 %.1f)\n",
                sizes[i].name, w * h, cold, hot, warm);
    }

    return 0;
}
