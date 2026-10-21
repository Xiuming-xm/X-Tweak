package ink.xiuming.xtweak.options;

import java.util.List;
import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;

/**
 * 开关 + 热键 + 子设置。默认收起，界面上只占一行。
 */
public class ConfigBooleanHotkeyedWithSettings extends ConfigBooleanHotkeyed implements IConfigWithSettings
{
    private final ImmutableList<IConfigBase> subSettings;
    private boolean expanded = false;

    public ConfigBooleanHotkeyedWithSettings(String name, boolean defaultValue, String defaultStorageString, List<IConfigBase> subSettings, String comment)
    {
        super(name, defaultValue, defaultStorageString, comment);
        this.subSettings = ImmutableList.copyOf(subSettings);
    }

    @Override
    public List<IConfigBase> getSubSettings()
    {
        return this.subSettings;
    }

    @Override
    public boolean isExpanded()
    {
        return this.expanded;
    }

    @Override
    public void setExpanded(boolean expanded)
    {
        this.expanded = expanded;
    }

    @Override
    public ConfigBooleanHotkeyedWithSettings apply(String translationPrefix)
    {
        super.apply(translationPrefix);
        return this;
    }
}
