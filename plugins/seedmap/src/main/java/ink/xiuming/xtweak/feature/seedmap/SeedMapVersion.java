package ink.xiuming.xtweak.feature.seedmap;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * 结构生成版本（插件私有，不再依赖主模组 ConfigEnums）。
 *
 * <p>索引与原生库的版本表一致：{@code SeedMapEngine.versionTable()} 返回的下标 0~3
 * 分别对应 1.21.5 / 1.21.6 / 1.21.9 / 1.21.11；AUTO 表示跟随客户端版本。</p>
 */
public enum SeedMapVersion implements IConfigOptionListEntry
{
    AUTO("auto", "xtweak.config.value.seedMapVersion.auto", "跟随客户端", -1),
    V1_21_5("1_21_5", "xtweak.config.value.seedMapVersion.v1_21_5", "1.21.5", 0),
    V1_21_6("1_21_6", "xtweak.config.value.seedMapVersion.v1_21_6", "1.21.6", 1),
    V1_21_9("1_21_9", "xtweak.config.value.seedMapVersion.v1_21_9", "1.21.9", 2),
    V1_21_11("1_21_11", "xtweak.config.value.seedMapVersion.v1_21_11", "1.21.11", 3);

    private final String value;
    private final String translationKey;
    private final String fallback;
    private final int index;

    SeedMapVersion(String value, String translationKey, String fallback, int index)
    {
        this.value = value;
        this.translationKey = translationKey;
        this.fallback = fallback;
        this.index = index;
    }

    public boolean isAuto()
    {
        return this.index < 0;
    }

    public int index()
    {
        return this.index;
    }

    @Override
    public String getStringValue()
    {
        return this.value;
    }

    @Override
    public String getDisplayName()
    {
        return StringUtils.getTranslatedOrFallback(this.translationKey, this.fallback);
    }

    @Override
    public IConfigOptionListEntry cycle(boolean forward)
    {
        int ordinal = this.ordinal();

        if (forward)
        {
            ordinal = (ordinal + 1) % values().length;
        }
        else
        {
            ordinal = (ordinal - 1 + values().length) % values().length;
        }

        return values()[ordinal];
    }

    @Override
    public IConfigOptionListEntry fromString(String value)
    {
        for (SeedMapVersion version : values())
        {
            if (version.value.equals(value))
            {
                return version;
            }
        }

        return AUTO;
    }
}
