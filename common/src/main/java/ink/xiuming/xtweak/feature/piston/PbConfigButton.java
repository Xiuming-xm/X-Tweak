package ink.xiuming.xtweak.feature.piston;

import java.util.List;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.options.ConfigActionButton;

public class PbConfigButton extends ConfigActionButton
{
    public static final String DEFAULT_LABEL = "xtweak.gui.button.setCorner";

    public PbConfigButton(String name, String comment, List<IConfigBase> subSettings)
    {
        this(name, comment, DEFAULT_LABEL, subSettings);
    }

    public PbConfigButton(String name, String comment, String labelKey, List<IConfigBase> subSettings)
    {
        super(name, comment, labelKey, subSettings);
    }

    @Override
    public PbConfigButton action(Runnable action)
    {
        super.action(action);
        return this;
    }

    @Override
    public PbConfigButton apply(String translationPrefix)
    {
        super.apply(translationPrefix);
        return this;
    }
}
