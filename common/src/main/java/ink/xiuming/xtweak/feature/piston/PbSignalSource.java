package ink.xiuming.xtweak.feature.piston;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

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
