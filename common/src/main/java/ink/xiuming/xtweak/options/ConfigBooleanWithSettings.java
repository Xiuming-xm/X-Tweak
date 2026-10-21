package ink.xiuming.xtweak.options;

import java.util.List;
import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBoolean;

/**
 * 开关 + 子设置（无热键）。默认收起，界面上只占一行。
 */
public class ConfigBooleanWithSettings extends ConfigBoolean implements IConfigWithSettings
{
    private final ImmutableList<IConfigBase> subSettings;
    private boolean expanded = false;

    public ConfigBooleanWithSettings(String name, boolean defaultValue, List<IConfigBase> subSettings, String comment)
    {
        super(name, defaultValue, comment);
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
    public ConfigBooleanWithSettings apply(String translationPrefix)
    {
        super.apply(translationPrefix);
        return this;
    }
}
