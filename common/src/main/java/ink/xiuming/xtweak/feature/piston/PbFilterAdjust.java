package ink.xiuming.xtweak.feature.piston;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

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
