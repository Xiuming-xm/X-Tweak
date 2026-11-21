package ink.xiuming.xtweak.mixin;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptionsBase;
import ink.xiuming.xtweak.gui.IFavoritesList;
import ink.xiuming.xtweak.options.ConfigFavorites;
import ink.xiuming.xtweak.options.FavoritesOrdering;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

@Mixin(value = WidgetListConfigOptions.class, remap = false)
public abstract class ConfigFavoritesListMixin
        extends WidgetListConfigOptionsBase<GuiConfigsBase.ConfigOptionWrapper, WidgetConfigOption>
        implements IFavoritesList
{
    @Unique
    private Collection<GuiConfigsBase.ConfigOptionWrapper> xtweak$allEntries;

    @Unique
    private Map<String, String> xtweak$childRoots = Collections.emptyMap();

    protected ConfigFavoritesListMixin(int x, int y, int width, int height, int configWidth)
    {
        super(x, y, width, height, configWidth);
    }

    @Inject(method = "getAllEntries", at = @At("RETURN"), require = 0)
    private void xtweak$captureAllEntries(
            CallbackInfoReturnable<Collection<GuiConfigsBase.ConfigOptionWrapper>> cir)
    {
        if (ConfigFavorites.isEnabled() == false)
        {
            return;
        }

        this.xtweak$allEntries = cir.getReturnValue();
    }

    @Inject(method = "reCreateListEntryWidgets()V", at = @At("HEAD"), require = 0)
    private void xtweak$arrangeFavorites(CallbackInfo ci)
    {
        if (ConfigFavorites.isEnabled() == false)
        {
            this.xtweak$childRoots = Collections.emptyMap();
            return;
        }

        // 编辑模式下不按收藏置顶重排，保持用户正在调整的原始位置；
        // 保存/退出编辑后重新构建列表时再恢复收藏置顶。
        if (ink.xiuming.xtweak.options.ConfigUiLayout.isEditMode()
                || ink.xiuming.xtweak.options.CrossModEdit.isEditing())
        {
            return;
        }

        Screen screen = Minecraft.getInstance().screen;

        if (!(screen instanceof GuiConfigsBase gui))
        {
            return;
        }

        String modId = gui.getModId();

        if (modId == null || modId.isEmpty())
        {
            return;
        }

        List<GuiConfigsBase.ConfigOptionWrapper> entries = this.listContents;

        if (entries.isEmpty())
        {
            this.xtweak$childRoots = Collections.emptyMap();
            return;
        }

        Collection<GuiConfigsBase.ConfigOptionWrapper> allEntries = this.xtweak$allEntries;

        if (allEntries == null)
        {
            allEntries = entries;
        }

        Map<String, String> childRoots = FavoritesOrdering.collectChildRoots(
                allEntries, GuiConfigsBase.ConfigOptionWrapper::getConfig);
        this.xtweak$childRoots = childRoots;

        List<GuiConfigsBase.ConfigOptionWrapper> arranged = FavoritesOrdering.arrange(
                entries,
                wrapper -> wrapper.getConfig() == null ? null : wrapper.getConfig().getName(),
                childRoots,
                configName -> ConfigFavorites.isFavorite(modId, configName),
                ConfigFavorites.isOnlyFavorites());

        if (arranged != entries)
        {
            entries.clear();
            entries.addAll(arranged);
        }
    }

    @Override
    public boolean xtweak$isChild(String configName)
    {
        return configName != null && this.xtweak$childRoots != null
                && this.xtweak$childRoots.containsKey(configName);
    }
}
