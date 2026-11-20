package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.GuiListBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;
import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.gui.IFavoritesList;
import ink.xiuming.xtweak.gui.IFavoritesScreen;
import ink.xiuming.xtweak.gui.XTweakConfigGui;
import ink.xiuming.xtweak.options.ConfigFavorites;

@Mixin(value = GuiConfigsBase.class, remap = false)
public abstract class ConfigFavoritesScreenMixin
        extends GuiListBase<GuiConfigsBase.ConfigOptionWrapper, WidgetConfigOption, WidgetListConfigOptions>
        implements IFavoritesScreen
{
    @Unique
    private ButtonGeneric xtweak$favoritesFilterButton;

    protected ConfigFavoritesScreenMixin(int listX, int listY)
    {
        super(listX, listY);
    }

    @Inject(method = "initGui()V", at = @At("TAIL"), require = 0)
    private void xtweak$addFavoritesFilterButton(CallbackInfo ci)
    {
        if (ConfigFavorites.isEnabled() == false)
        {
            return;
        }

        if (((Object) this) instanceof XTweakConfigGui)
        {
            return;
        }

        String label = StringUtils.translate(ConfigFavorites.isOnlyFavorites()
                ? ConfigFavorites.FILTER_ALL
                : ConfigFavorites.FILTER_ONLY);

        int buttonWidth = this.getStringWidth(label) + 10;
        ButtonGeneric button = new ButtonGeneric(this.width - 6 - buttonWidth, 26, buttonWidth, 18, label);

        this.addButton(button, (btn, mouseButton) -> this.xtweak$toggleFavoritesFilter());
        this.xtweak$favoritesFilterButton = button;
    }

    @Unique
    private void xtweak$toggleFavoritesFilter()
    {
        boolean onlyFavorites = ConfigFavorites.isOnlyFavorites() == false;

        ConfigFavorites.setOnlyFavorites(onlyFavorites);

        ButtonGeneric button = this.xtweak$favoritesFilterButton;

        if (button != null)
        {
            button.setDisplayString(StringUtils.translate(onlyFavorites
                    ? ConfigFavorites.FILTER_ALL
                    : ConfigFavorites.FILTER_ONLY));
        }

        WidgetListConfigOptions list = this.getListWidget();

        if (list != null)
        {
            list.refreshEntries();
        }
    }

    @Override
    public boolean xtweak$isChildConfig(String configName)
    {
        if (configName == null || configName.isEmpty())
        {
            return false;
        }

        WidgetListConfigOptions list = this.getListWidget();

        return list instanceof IFavoritesList favoritesList && favoritesList.xtweak$isChild(configName);
    }

    @Override
    public void xtweak$refreshFavoritesList()
    {
        if (((Object) this) instanceof XTweakConfigGui)
        {
            return;
        }

        WidgetListConfigOptions list = this.getListWidget();

        if (list != null)
        {
            list.refreshEntries();
        }
    }
}
