package ink.xiuming.xtweak.plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import fi.dy.masa.malilib.config.IConfigBase;

import ink.xiuming.xtweak.api.PluginConditions;
import ink.xiuming.xtweak.options.ModRequirements;
import ink.xiuming.xtweak.requirements.FeatureRequirements;








final class PluginConditionsImpl implements PluginConditions
{
    private final IConfigBase option;
    private final FeatureRequirements.Spec spec;

    PluginConditionsImpl(IConfigBase option)
    {
        this.option = option;
        this.spec = FeatureRequirements.declare(option.getName());
    }

    IConfigBase option()
    {
        return this.option;
    }

    @Override
    public PluginConditions requireMods(String... modIds)
    {
        this.addMods(this.spec.allRequiredMods, modIds);

        return this;
    }

    @Override
    public PluginConditions requireAnyOf(String... modIds)
    {
        List<FeatureRequirements.ModNeed> group = new ArrayList<>();
        this.addMods(group, modIds);

        if (group.isEmpty() == false)
        {
            this.spec.modGroups.add(group);
        }

        return this;
    }

    @Override
    public PluginConditions requireModVersion(String modId, String minVersion)
    {
        if (isBlank(modId) || isBlank(minVersion))
        {
            return this;
        }

        this.spec.modVersions.add(new FeatureRequirements.ModVersionNeed(
                modId, ModRequirements.getDisplayName(modId), minVersion));

        return this;
    }

    @Override
    public PluginConditions conflictWithMods(String... modIds)
    {
        this.addMods(this.spec.incompatibleMods, modIds);

        return this;
    }

    @Override
    public PluginConditions requireGameVersion(String minVersion, String display)
    {
        if (isBlank(minVersion))
        {
            return this;
        }

        this.spec.minVersion = minVersion;
        this.spec.versionDisplay = isBlank(display) ? minVersion : display;

        return this;
    }

    @Override
    public PluginConditions addCheck(String label, String display, BooleanSupplier satisfied)
    {
        if (isBlank(label) || satisfied == null)
        {
            return this;
        }

        this.spec.checks.add(new FeatureRequirements.Check(label, display == null ? "" : display, satisfied));

        return this;
    }

    private void addMods(List<FeatureRequirements.ModNeed> target, String... modIds)
    {
        if (modIds == null)
        {
            return;
        }

        for (String modId : modIds)
        {
            if (isBlank(modId) == false)
            {
                target.add(new FeatureRequirements.ModNeed(modId, ModRequirements.getDisplayName(modId)));
            }
        }
    }

    private static boolean isBlank(String text)
    {
        return text == null || text.isBlank();
    }
}
