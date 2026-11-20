package ink.xiuming.xtweak.feature.seedmap;

import java.util.HashSet;
import java.util.Set;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.gui.list.ListConfigBase;

public final class SeedMapFilter
{
    private static final int BIOME_SPACE = 256;

    /** current() 的结果缓存时长：覆盖层每帧都会问一次，别每帧都去解析配置字符串。 */
    private static final long CACHE_NANOS = 250_000_000L;

    private static volatile SeedMapFilter cached;

    private static volatile long cachedAt;

    private final boolean biomeWhitelist;
    private final boolean[] biomeListed = new boolean[BIOME_SPACE];

    private final boolean structureWhitelist;
    private final Set<SeedMapStructure> structureListed = new HashSet<>();

    private int stamp;

    private SeedMapFilter(boolean biomeWhitelist, boolean structureWhitelist)
    {
        this.biomeWhitelist = biomeWhitelist;
        this.structureWhitelist = structureWhitelist;
        this.stamp = (biomeWhitelist ? 1 : 0) | (structureWhitelist ? 2 : 0);
    }

    public static SeedMapFilter current()
    {
        // 覆盖层每帧都会问一次：原来每次都新建对象、把群系 / 结构配置字符串重新解析一遍
        // （还有一次 boolean[256] + HashSet 分配）。这里缓存 250ms，GUI 里改了筛选项最多四分之一秒后生效。
        SeedMapFilter result = cached;
        long now = System.nanoTime();

        if (result != null && now - cachedAt < CACHE_NANOS)
        {
            return result;
        }

        result = build();

        cachedAt = now;
        cached = result;

        return result;
    }

    /** 缓存作废（插件停用 / 热重载时用，避免旧实例的筛选结果被继续用）。 */
    public static void invalidate()
    {
        cached = null;
    }

    private static SeedMapFilter build()
    {
        boolean biomeWhitelist = mode(SeedMapConfigs.BIOME_FILTER_MODE).isWhitelist();
        boolean structureWhitelist = mode(SeedMapConfigs.STRUCTURE_FILTER_MODE).isWhitelist();

        SeedMapFilter filter = new SeedMapFilter(biomeWhitelist, structureWhitelist);

        filter.readBiomes(SeedMapConfigs.BIOMES);
        filter.readStructures(SeedMapConfigs.STRUCTURES);

        return filter;
    }

    private static ConfigEnums.ListFilterMode mode(fi.dy.masa.malilib.config.options.ConfigOptionList option)
    {
        try
        {
            Object value = option.getOptionListValue();

            return value instanceof ConfigEnums.ListFilterMode selected
                    ? selected
                    : ConfigEnums.ListFilterMode.BLACKLIST;
        }
        catch (Throwable ignored)
        {
            return ConfigEnums.ListFilterMode.BLACKLIST;
        }
    }

    private void readBiomes(ListConfigBase list)
    {
        try
        {
            for (String id : list.getStrings())
            {
                int biome = SeedMapPalette.idOf(id);

                if (biome >= 0 && biome < BIOME_SPACE)
                {
                    this.biomeListed[biome] = true;
                    this.stamp = mix(this.stamp, biome);
                }
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private void readStructures(ListConfigBase list)
    {
        try
        {
            for (String id : list.getStrings())
            {
                SeedMapStructure type = SeedMapStructure.byId(id);

                if (type != null)
                {
                    this.structureListed.add(type);
                    this.stamp = mix(this.stamp, type.ordinal());
                }
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    public boolean showsBiome(int biome)
    {
        if (biome < 0 || biome >= BIOME_SPACE)
        {
            return false;
        }

        return this.biomeListed[biome] == this.biomeWhitelist;
    }

    public boolean showsStructure(SeedMapStructure type)
    {
        return this.structureListed.contains(type) == this.structureWhitelist;
    }

    public int stamp()
    {
        return this.stamp;
    }

    private static int mix(int seed, int value)
    {
        return seed * 31 + value + 0x9E3779B9;
    }
}
