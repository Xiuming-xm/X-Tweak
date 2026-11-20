package ink.xiuming.xtweak.options;

import java.util.List;

import fi.dy.masa.malilib.config.IConfigBase;

import ink.xiuming.xtweak.requirements.FeatureRequirements;

public class ConfigBooleanHotkeyedRequired extends ConfigBooleanHotkeyedWithSettings
{
    private final String[] requiredMods;

    public ConfigBooleanHotkeyedRequired(String name, boolean defaultValue, String defaultHotkey,
            List<IConfigBase> subSettings, String comment, String... requiredMods)
    {
        super(name, defaultValue, defaultHotkey, subSettings, comment);
        this.requiredMods = requiredMods != null ? requiredMods.clone() : new String[0];
    }

    public String[] getRequiredMods()
    {
        return this.requiredMods.clone();
    }

    public boolean isRequirementSatisfied()
    {
        return ModRequirements.areAllLoaded(this.requiredMods);
    }

    public String getMissingModsString()
    {
        return ModRequirements.joinMissing(this.requiredMods);
    }

    @Override
    public boolean getBooleanValue()
    {
        return this.isRequirementSatisfied() && super.getBooleanValue();
    }

    @Override
    public void setBooleanValue(boolean value)
    {
        super.setBooleanValue(value && this.isRequirementSatisfied());
    }

    @Override
    public String getConfigGuiDisplayName()
    {
        String name = super.getConfigGuiDisplayName();

        if (this.isRequirementSatisfied())
        {
            return name;
        }

        return "§c" + name;
    }

    @Override
    public String getComment()
    {
        String comment = super.getComment();
        String block = FeatureRequirements.modConditionBlock(this.requiredMods);

        if (block.isEmpty())
        {
            return comment;
        }

        return (comment == null || comment.isEmpty()) ? block.substring(1) : comment + block;
    }
}
