package ink.xiuming.xtweak.feature.piston;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * 「活塞强制破坏」的激励源：拉杆或红石火把。
 *
 * <p>拉杆放下后需要再点击通电；红石火把放下即常亮，靠它或它上方的方块给活塞充能。
 * 两者都复用同一套「活塞正交相邻空气格 + sturdy 支撑面」的搜索，只是放置物品与通电阶段不同。</p>
 */
public enum PbSignalSource implements IConfigOptionListEntry
{
    LEVER("lever", "xtweak.config.value.pistonForceBreakSignalSource.lever"),
    TORCH("torch", "xtweak.config.value.pistonForceBreakSignalSource.torch");

    private final String value;
    private final String translationKey;

    PbSignalSource(String value, String translationKey)
    {
        this.value = value;
        this.translationKey = translationKey;
    }

    @Override
    public String getStringValue()
    {
        return this.value;
    }

    @Override
    public String getDisplayName()
    {
        return StringUtils.translate(this.translationKey);
    }

    @Override
    public IConfigOptionListEntry cycle(boolean forward)
    {
        int next = this.ordinal() + (forward ? 1 : -1);

        if (next >= values().length) next = 0;
        if (next < 0) next = values().length - 1;

        return values()[next];
    }

    @Override
    public IConfigOptionListEntry fromString(String value)
    {
        for (PbSignalSource source : values())
        {
            if (source.value.equalsIgnoreCase(value) || source.name().equalsIgnoreCase(value))
            {
                return source;
            }
        }

        return this;
    }
}
