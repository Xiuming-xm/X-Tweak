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
    /** 每级缩进的空格数；4 个空格在中文界面里和父项标签几乎对齐，改成 8 才能真正看出“是子项”。 */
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

        // 优先使用对象自己的显示名（插件配置直接写中文名，不依赖语言文件合并）。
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

        // 诊断日志：这两项是用户反复反馈显示不对的配置，记录最终写进 translatedName 的值。
        String name = configBase.getName();

        if (name.startsWith("particle") || name.equals("shulkerExtract"))
        {
            XtweakLog.info("缩进调试", name, "level={} text=[{}] final=[{}]", level, text,
                    configBase.getTranslatedName());
        }
    }
}
