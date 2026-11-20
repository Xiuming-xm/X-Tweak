package ink.xiuming.xtweak.feature.piston;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

public enum PbFilterAxis implements IConfigOptionListEntry
{
    OFF("off", "xtweak.config.value.pistonForceBreakFilterAxis.off"),
    X("x", "xtweak.config.value.pistonForceBreakFilterAxis.x"),
    Y("y", "xtweak.config.value.pistonForceBreakFilterAxis.y"),
    Z("z", "xtweak.config.value.pistonForceBreakFilterAxis.z");

    private final String value;
    private final String translationKey;

    PbFilterAxis(String value, String translationKey)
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
        PbFilterAxis[] values = values();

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
        for (PbFilterAxis axis : values())
        {
            if (axis.value.equals(value))
            {
                return axis;
            }
        }

        return this;
    }

    public boolean isOff()
    {
        return this == OFF;
    }
}
