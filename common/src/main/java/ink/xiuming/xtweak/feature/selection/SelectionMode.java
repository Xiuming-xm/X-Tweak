package ink.xiuming.xtweak.feature.selection;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.feature.piston.PbCompat;

/**
 * 框选来源双模式：自带取点（默认）/ 投影选区。
 * 没装 Litematica 时投影档显示「未安装」，并且循环切换会跳过它。
 */
public enum SelectionMode implements IConfigOptionListEntry
{
    BUILTIN("builtin", "xtweak.config.value.selectionMode.builtin"),
    LITEMATICA("litematica", "xtweak.config.value.selectionMode.litematica");

    private static final String UNAVAILABLE_SUFFIX_KEY =
            "xtweak.config.value.selectionMode.unavailableSuffix";

    private final String value;
    private final String translationKey;

    SelectionMode(String value, String translationKey)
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

        return this.isAvailable() ? name : name + StringUtils.translate(UNAVAILABLE_SUFFIX_KEY);
    }

    @Override
    public IConfigOptionListEntry cycle(boolean forward)
    {
        SelectionMode[] values = values();

        for (int i = 1; i <= values.length; i++)
        {
            int index = Math.floorMod(this.ordinal() + (forward ? i : -i), values.length);
            SelectionMode candidate = values[index];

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
        for (SelectionMode mode : values())
        {
            if (mode.value.equals(value))
            {
                return mode;
            }
        }

        return this;
    }

    public boolean isAvailable()
    {
        return this == BUILTIN || PbCompat.hasLitematica();
    }
}