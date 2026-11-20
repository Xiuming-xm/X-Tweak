
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#include "generator.h"
#include "finders.h"
#include "biomes.h"


static Generator *asGen(jlong handle)
{
    return (Generator *) (intptr_t) handle;
}

JNIEXPORT jlong JNICALL
Java_ink_xiuming_xtweak_feature_seedmap_NativeSeedMap_create(JNIEnv *env, jclass cls)
{
    (void) env;
    (void) cls;

    Generator *g = (Generator *) calloc(1, sizeof(Generator));

    return (jlong) (intptr_t) g;
}

JNIEXPORT void JNICALL
Java_ink_xiuming_xtweak_feature_seedmap_NativeSeedMap_destroy(JNIEnv *env, jclass cls, jlong handle)
{
    (void) env;
    (void) cls;

    free(asGen(handle));
}


JNIEXPORT jint JNICALL
Java_ink_xiuming_xtweak_feature_seedmap_NativeSeedMap_init(JNIEnv *env, jclass cls,
        jlong handle, jint mc, jint dim, jlong seed, jint flags)
{
    (void) env;
    (void) cls;

    Generator *g = asGen(handle);

    if (g == NULL)
    {
        return 1;
    }

    if (mc <= MC_UNDEF || mc >= MC_NEWEST + 1)
    {
        return 2;
    }

    setupGenerator(g, (int) mc, (uint32_t) flags);
    applySeed(g, (int) dim, (uint64_t) seed);

    return 0;
}


JNIEXPORT jint JNICALL
Java_ink_xiuming_xtweak_feature_seedmap_NativeSeedMap_biomes(JNIEnv *env, jclass cls,
        jlong handle, jint scale, jint x, jint z, jint w, jint h, jintArray out)
{
    (void) cls;

    Generator *g = asGen(handle);

    if (g == NULL)
    {
        return 1;
    }

    if (w <= 0 || h <= 0 || w > 8192 || h > 8192)
    {
        return 2;
    }

    Range r;

    r.scale = (int) scale;
    r.x = (int) x;
    r.z = (int) z;
    r.sx = (int) w;
    r.sz = (int) h;
    r.y = 63;
    r.sy = 1;

    size_t len = getMinCacheSize(g, r.scale, r.sx, r.sy, r.sz);

    if (len == 0)
    {
        return 3;
    }

    int *cache = (int *) malloc(len * sizeof(int));

    if (cache == NULL)
    {
        return 4;
    }

    int rc = genBiomes(g, cache, r);

    if (rc == 0)
    {
        if ((*env)->GetArrayLength(env, out) < (jsize) ((size_t) w * h))
        {
            rc = 5;
        }
        else
        {
            jint *buf = (*env)->GetPrimitiveArrayCritical(env, out, NULL);

            if (buf == NULL)
            {
                rc = 6;
            }
            else
            {
                memcpy(buf, cache, (size_t) w * h * sizeof(int));
                (*env)->ReleasePrimitiveArrayCritical(env, out, buf, 0);
            }
        }
    }

    free(cache);

    return rc;
}


JNIEXPORT jint JNICALL
Java_ink_xiuming_xtweak_feature_seedmap_NativeSeedMap_structureConfig(JNIEnv *env, jclass cls,
        jint type, jint mc, jintArray out)
{
    (void) cls;

    StructureConfig sc;

    memset(&sc, 0, sizeof(sc));

    if (getStructureConfig((int) type, (int) mc, &sc) == 0)
    {
        return 1;
    }

    jint tmp[3];

    tmp[0] = (jint) sc.regionSize;
    tmp[1] = (jint) sc.chunkRange;
    tmp[2] = (jint) sc.dim;

    (*env)->SetIntArrayRegion(env, out, 0, 3, tmp);

    return 0;
}

JNIEXPORT jint JNICALL
Java_ink_xiuming_xtweak_feature_seedmap_NativeSeedMap_structurePos(JNIEnv *env, jclass cls,
        jint type, jint mc, jlong seed, jint regX, jint regZ, jintArray out)
{
    (void) cls;

    Pos pos;

    memset(&pos, 0, sizeof(pos));

    if (getStructurePos((int) type, (int) mc, (uint64_t) seed,
            (int) regX, (int) regZ, &pos) == 0)
    {
        return 1;
    }

    jint tmp[2];

    tmp[0] = (jint) pos.x;
    tmp[1] = (jint) pos.z;

    (*env)->SetIntArrayRegion(env, out, 0, 2, tmp);

    return 0;
}

JNIEXPORT jint JNICALL
Java_ink_xiuming_xtweak_feature_seedmap_NativeSeedMap_structureViable(JNIEnv *env, jclass cls,
        jlong handle, jint type, jint blockX, jint blockZ)
{
    (void) env;
    (void) cls;

    Generator *g = asGen(handle);

    if (g == NULL)
    {
        return -1;
    }

    return isViableStructurePos((int) type, g, (int) blockX, (int) blockZ, 0) != 0 ? 1 : 0;
}

JNIEXPORT jint JNICALL
Java_ink_xiuming_xtweak_feature_seedmap_NativeSeedMap_strongholds(JNIEnv *env, jclass cls,
        jlong handle, jint mc, jlong seed, jintArray out, jint max)
{
    (void) cls;

    Generator *g = asGen(handle);
    StrongholdIter sh;
    int count = 0;

    memset(&sh, 0, sizeof(sh));

    if (g == NULL && (int) mc < MC_1_19_2)
    {
        return -1;
    }

    Pos pos = initFirstStronghold(&sh, (int) mc, (uint64_t) seed);
    int remaining;

    (void) pos;

    do
    {
        remaining = nextStronghold(&sh, g);

        if (remaining < 0 || count >= (int) max)
        {
            break;
        }

        jint tmp[2];

        tmp[0] = (jint) sh.pos.x;
        tmp[1] = (jint) sh.pos.z;

        (*env)->SetIntArrayRegion(env, out, count * 2, 2, tmp);
        count++;
    }
    while (remaining > 0);

    return (jint) count;
}


JNIEXPORT jint JNICALL
Java_ink_xiuming_xtweak_feature_seedmap_NativeSeedMap_spawn(JNIEnv *env, jclass cls,
        jlong handle, jintArray out)
{
    (void) cls;

    Generator *g = asGen(handle);

    if (g == NULL || out == NULL)
    {
        return -1;
    }

    Pos p = getSpawn(g);
    jint tmp[2];

    tmp[0] = (jint) p.x;
    tmp[1] = (jint) p.z;

    (*env)->SetIntArrayRegion(env, out, 0, 2, tmp);

    return 0;
}


JNIEXPORT jint JNICALL
Java_ink_xiuming_xtweak_feature_seedmap_NativeSeedMap_versions(JNIEnv *env, jclass cls,
        jintArray out)
{
    (void) cls;

    static const int all[] = {
        MC_1_21_5,
        MC_1_21_6,
        MC_1_21_9,
        MC_1_21_11,
    };

    const jsize n = (jsize) (sizeof(all) / sizeof(all[0]));

    (*env)->SetIntArrayRegion(env, out, 0, n, (const jint *) all);

    return n;
}

JNIEXPORT jint JNICALL
Java_ink_xiuming_xtweak_feature_seedmap_NativeSeedMap_structureTypeCount(JNIEnv *env, jclass cls)
{
    (void) env;
    (void) cls;

    return (jint) FEATURE_NUM;
}
