package ink.xiuming.xtweak.options;

import java.util.List;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import fi.dy.masa.malilib.config.ConfigType;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;

public class ConfigActionButton extends ConfigBase<ConfigActionButton> implements IConfigWithSettings
{
    private final ImmutableList<IConfigBase> subSettings;
    private final String labelKey;
    private boolean expanded;
    private Runnable action = () -> { };

    public ConfigActionButton(String name, String comment, String labelKey, List<IConfigBase> subSettings)
    {
        super(ConfigType.BOOLEAN, name, comment);
        this.labelKey = labelKey;
        this.subSettings = ImmutableList.copyOf(subSettings);
    }

    public ConfigActionButton(String name, String comment, String labelKey)
    {
        this(name, comment, labelKey, List.of());
    }

    public String getButtonLabelKey()
    {
        return this.labelKey;
    }

    public ConfigActionButton action(Runnable action)
    {
        if (action != null)
        {
            this.action = action;
        }

        return this;
    }

    public void runAction()
    {
        this.action.run();
    }

    @Override
    public ConfigActionButton apply(String translationPrefix)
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
