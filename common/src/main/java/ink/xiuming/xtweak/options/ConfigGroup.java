package ink.xiuming.xtweak.options;

import java.util.List;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import fi.dy.masa.malilib.config.ConfigType;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;

public class ConfigGroup extends ConfigBase<ConfigGroup> implements IConfigWithSettings
{
    private final ImmutableList<IConfigBase> subSettings;
    private boolean expanded;

    public ConfigGroup(String name, String comment, List<IConfigBase> subSettings)
    {
        super(ConfigType.BOOLEAN, name, comment);
        this.subSettings = ImmutableList.copyOf(subSettings);
    }

    @Override
    public ConfigGroup apply(String translationPrefix)
    {
        super.apply(translationPrefix);
        return this;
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
    public JsonElement getAsJsonElement()
    {
        return new JsonPrimitive(false);
    }

    @Override
    public void setValueFromJsonElement(JsonElement element)
    {
    }

    @Override
    public boolean isModified()
    {
        return false;
    }

    @Override
    public void resetToDefault()
    {
    }
}
