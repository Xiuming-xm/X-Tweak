package ink.xiuming.xtweak.feature.piston;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * 「增加 / 降低过滤坐标」两个热键<b>作用在哪一端</b>（配置项
 * {@code pistonForceBreakFilterAdjust}）。
 *
 * <p>玩家只有两个热键，但最大值 / 最小值各有一个坐标；用这个下拉切换目标是
 * 「最大值」还是「最小值」，两个热键的显示名保持不变、行为跟着目标走，
 * 比给两端各配一对键更容易记住。</p>
 */
public enum PbFilterAdjust implements IConfigOptionListEntry
{
    MAX("max", "xtweak.config.value.pistonForceBreakFilterAdjust.max"),
    MIN("min", "xtweak.config.value.pistonForceBreakFilterAdjust.min");

    private final String value;
    private final String translationKey;

    PbFilterAdjust(String value, String translationKey)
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
        int id = this.ordinal();
        int next = forward ? id + 1 : id - 1;
        PbFilterAdjust[] values = values();

        if (next >= values.length)
        {
            next = 0;
        }

        if (next < 0)
        {
            next = values.length - 1;
        }

        return values[next];
    }

    @Override
    public IConfigOptionListEntry fromString(String value)
    {
        for (PbFilterAdjust adjust : values())
        {
            if (adjust.value.equals(value))
            {
                return adjust;
            }
        }

        return this;
    }
}
