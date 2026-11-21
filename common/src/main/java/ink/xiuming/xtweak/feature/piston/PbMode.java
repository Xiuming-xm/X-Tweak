package ink.xiuming.xtweak.feature.piston;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

public enum PbMode implements IConfigOptionListEntry
{
    CORNER("corner", "xtweak.config.value.pistonForceBreakMode.corner"),
    LITEMATICA("litematica", "xtweak.config.value.pistonForceBreakMode.litematica");

    private static final String UNAVAILABLE_SUFFIX_KEY =
            "xtweak.config.value.pistonForceBreakMode.unavailableSuffix";

    private final String value;
    private final String translationKey;

    PbMode(String value, String translationKey)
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
        String name = StringUtils.translate(this.translationKey);

        if (this.isAvailable() == false)
        {
            return name + StringUtils.translate(UNAVAILABLE_SUFFIX_KEY);
        }

        return name;
    }

    @Override
    public IConfigOptionListEntry cycle(boolean forward)
    {
        PbMode[] values = values();

        for (int i = 1; i <= values.length; i++)
        {
            int index = Math.floorMod(this.ordinal() + (forward ? i : -i), values.length);
            PbMode candidate = values[index];

            if (candidate.isAvailable())
            {
                return candidate;
            }
        }

        return this;
    }

    @Override
    public IConfigOptionListEntry fromString(String value)
    {
        for (PbMode mode : values())
        {
            if (mode.value.equals(value))
            {
                return mode;
            }
        }

        return this;
    }

    public boolean isFilterMode()
    {
        return this == LITEMATICA;
    }

    public boolean isAvailable()
    {
        return switch (this)
        {
            case LITEMATICA -> PbCompat.hasLitematica();
            case CORNER -> true;
        };
    }
}
