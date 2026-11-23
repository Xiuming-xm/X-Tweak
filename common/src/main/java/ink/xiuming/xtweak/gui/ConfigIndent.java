package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.options.ConfigNames;
import ink.xiuming.xtweak.options.ConfigUiLayout;
import ink.xiuming.xtweak.options.TestProjects;

public final class ConfigIndent
{
    
    public static final int SPACES_PER_LEVEL = 8;

    private ConfigIndent()
    {
    }

    public static void applyIndent(IConfigBase config, int level)
    {
        String faultPrefix = FeatureGuard.labelPrefix(config);
        String prefix = faultPrefix.isEmpty() ? TestProjects.labelPrefix(config) : faultPrefix;
        String customName = ConfigUiLayout.customName(config);
        boolean hidden = ConfigUiLayout.isHidden(config) && ConfigUiLayout.showHidden();

        if (!(config instanceof ConfigBase<?> configBase))
        {
            return;
        }

        
        String text = customName == null
                ? ConfigNames.resolveBaseName(configBase)
                : (customName.isEmpty() ? " " : customName);
        String spaces = level > 0 ? " ".repeat(SPACES_PER_LEVEL * level) : "";

        if (hidden)
        {
            prefix = prefix + "§8";
        }

        boolean decorated = level > 0 || prefix.isEmpty() == false || customName != null || hidden;
        configBase.setTranslatedName(decorated ? spaces + prefix + text : text);

        
        String name = configBase.getName();

        if (name.startsWith("particle") || name.equals("shulkerExtract"))
        {
            XtweakLog.info("缩进调试", name, "level={} text=[{}] final=[{}]", level, text,
                    configBase.getTranslatedName());
        }
    }
}
