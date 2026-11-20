package ink.xiuming.xtweak.options;

import fi.dy.masa.malilib.config.options.ConfigBoolean;
import ink.xiuming.xtweak.requirements.FeatureRequirements;

/** 带前置模组检查的普通开关（不占热键，也不显示折叠子项）。 */
public class ConfigBooleanRequired extends ConfigBoolean
{
    private final String[] requiredMods;

    public ConfigBooleanRequired(String name, boolean defaultValue, String comment, String... requiredMods)
    {
        super(name, defaultValue, comment);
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

    @Override
    public ConfigBooleanRequired apply(String translationPrefix)
    {
        super.apply(translationPrefix);
        return this;
    }
}
