package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.config.FeatureCategories;

public enum ConfigGuiTab
{
    ALL(FeatureCategories.Category.ALL),
    GENERAL(FeatureCategories.Category.GENERAL),
    AUTO(FeatureCategories.Category.AUTO),
    MOVEMENT(FeatureCategories.Category.MOVEMENT),
    DISPLAY(FeatureCategories.Category.DISPLAY),
    OPERATION(FeatureCategories.Category.OPERATION),
    FIX(FeatureCategories.Category.FIX),
    LINKAGE(FeatureCategories.Category.LINKAGE),
    SPECIAL(FeatureCategories.Category.SPECIAL),
    SECURITY(FeatureCategories.Category.SECURITY),
    PERFORMANCE(FeatureCategories.Category.PERFORMANCE),
    DEBUG(FeatureCategories.Category.DEBUG),
    INSTANCE(null);

    private final FeatureCategories.Category category;

    ConfigGuiTab(FeatureCategories.Category category)
    {
        this.category = category;
    }

    public FeatureCategories.Category getCategory()
    {
        return this.category;
    }

    public boolean isFeatureCategory()
    {
        return this.category != null;
    }

    public String getTranslationKey()
    {
        return this.category != null
                ? this.category.translationKey()
                : "xtweak.gui.tab.instance";
    }

    public String getDisplayName()
    {
        String custom = ink.xiuming.xtweak.options.ConfigUiLayout.customTabName(this.name());

        if (custom != null && custom.isBlank() == false)
        {
            return custom;
        }

        return StringUtils.translate(this.getTranslationKey());
    }

    /** 分类页的默认（未重命名）显示名，重命名对话框的“重置”用。 */
    public String getDefaultDisplayName()
    {
        return StringUtils.translate(this.getTranslationKey());
    }
}
