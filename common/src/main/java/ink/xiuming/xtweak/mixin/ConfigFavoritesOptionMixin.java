package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOptionBase;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptionsBase;
import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.gui.IFavoritesScreen;
import ink.xiuming.xtweak.gui.XTweakFavoritesButton;
import ink.xiuming.xtweak.options.ConfigFavorites;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

@Mixin(value = WidgetConfigOption.class, remap = false)
public abstract class ConfigFavoritesOptionMixin
        extends WidgetConfigOptionBase<GuiConfigsBase.ConfigOptionWrapper>
{
    protected ConfigFavoritesOptionMixin(int x, int y, int width, int height,
            WidgetListConfigOptionsBase<?, ?> parent, GuiConfigsBase.ConfigOptionWrapper entry, int listIndex)
    {
        super(x, y, width, height, parent, entry, listIndex);
    }

    @Inject(method = "addConfigOption", at = @At("HEAD"), require = 0)
    private void xtweak$addFavoritesButton(int x, int y, int labelWidth, int configWidth,
            IConfigBase config, CallbackInfo ci)
    {
        if (ConfigFavorites.isEnabled() == false || config == null)
        {
            return;
        }

        Screen screen = Minecraft.getInstance().screen;

        if (!(screen instanceof GuiConfigsBase gui) || !(gui instanceof IFavoritesScreen favoritesScreen))
        {
            return;
        }

        String configName = config.getName();

        if (favoritesScreen.xtweak$isChildConfig(configName))
        {
            return;
        }

        int resetWidth = this.getStringWidth(StringUtils.translate("malilib.gui.button.reset.caps"));
        int favoriteX = x + labelWidth + configWidth + 25 + resetWidth;

        this.addWidget(new XTweakFavoritesButton(favoriteX, y + 3, gui.getModId(), config));
    }
}
