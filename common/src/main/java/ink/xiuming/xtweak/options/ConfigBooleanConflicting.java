package ink.xiuming.xtweak.options;

import fi.dy.masa.malilib.config.options.ConfigBoolean;
import ink.xiuming.xtweak.requirements.FeatureRequirements;

/**
 * 与某些模组功能重复的开关：只要对应模组存在，就强制视为关闭，
 * 并在名称/说明里标出冲突，避免玩家同时开启两套相同功能。
 */
public class ConfigBooleanConflicting extends ConfigBoolean
{
    private final String[] conflictingMods;

    public ConfigBooleanConflicting(String name, boolean defaultValue, String comment, String... conflictingMods)
    {
        super(name, defaultValue, comment);
        this.conflictingMods = conflictingMods != null ? conflictingMods.clone() : new String[0];
    }

    public String[] getConflictingMods()
    {
        return this.conflictingMods.clone();
    }

    public boolean isConflictPresent()
    {
        return ModRequirements.areAnyLoaded(this.conflictingMods);
    }

    public String getConflictModsString()
    {
        return String.join("、", ModRequirements.getLoadedMods(this.conflictingMods));
    }

    @Override
    public boolean getBooleanValue()
    {
        return this.isConflictPresent() == false && super.getBooleanValue();
    }

    @Override
    public void setBooleanValue(boolean value)
    {
        super.setBooleanValue(value && this.isConflictPresent() == false);
    }

    @Override
    public String getConfigGuiDisplayName()
    {
        String name = super.getConfigGuiDisplayName();

        return this.isConflictPresent() ? "\u00a77" + name : name;
    }

    @Override
    public String getComment()
    {
        String comment = super.getComment();
        String block = FeatureRequirements.conflictBlock(this.conflictingMods);

        if (block.isEmpty())
        {
            return comment;
        }

        return (comment == null || comment.isEmpty()) ? block.substring(1) : comment + block;
    }
}
