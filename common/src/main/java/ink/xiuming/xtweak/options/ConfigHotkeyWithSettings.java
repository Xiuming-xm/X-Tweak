package ink.xiuming.xtweak.options;

import java.util.List;

import com.google.common.collect.ImmutableList;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.hotkeys.KeybindSettings;

/** 带子配置的编辑模式热键：子项在原生界面里缩进显示，可折叠。 */
public class ConfigHotkeyWithSettings extends ConfigHotkey implements IConfigWithSettings
{
    private final ImmutableList<IConfigBase> subSettings;
    private boolean expanded = true;

    public ConfigHotkeyWithSettings(String name, String defaultHotkey, KeybindSettings settings,
            List<IConfigBase> subSettings, String comment)
    {
        super(name, defaultHotkey, settings, comment);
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
    public ConfigHotkeyWithSettings apply(String translationPrefix)
    {
        super.apply(translationPrefix);
        return this;
    }
}
