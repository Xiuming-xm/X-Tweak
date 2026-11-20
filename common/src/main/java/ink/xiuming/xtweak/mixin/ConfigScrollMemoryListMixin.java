package ink.xiuming.xtweak.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.GuiScrollBar;
import fi.dy.masa.malilib.gui.widgets.WidgetListBase;
import fi.dy.masa.malilib.gui.widgets.WidgetSearchBar;
import fi.dy.masa.malilib.render.GuiContext;
import ink.xiuming.xtweak.feature.MalilibScrollMemoryFeature;

@Mixin(value = WidgetListBase.class, remap = false)
public abstract class ConfigScrollMemoryListMixin
{
    @Inject(method = "refreshEntries()V", at = @At("RETURN"), require = 0)
    private void xtweak$onRefreshEntries(CallbackInfo ci)
    {
        if (MalilibScrollMemoryFeature.isEnabled() == false)
        {
            return;
        }

        WidgetListBase<?, ?> self = (WidgetListBase<?, ?>) (Object) this;
        WidgetSearchBar searchBar = self.getSearchBarWidget();

        if (searchBar != null && searchBar.hasFilter())
        {
            return;
        }

        GuiScrollBar scrollBar = self.getScrollbar();

        int wanted = MalilibScrollMemoryFeature.onListRefreshed(
                this.xtweak$fingerprint(self), scrollBar.getValue(), scrollBar.getMaxValue());

        if (wanted >= 0 && wanted != scrollBar.getValue())
        {
            scrollBar.setValue(wanted);
        }
    }

    @Inject(method = "drawContents(Lfi/dy/masa/malilib/render/GuiContext;IIF)V", at = @At("HEAD"), require = 0)
    private void xtweak$observeScroll(GuiContext context, int mouseX, int mouseY, float partialTicks, CallbackInfo ci)
    {
        MalilibScrollMemoryFeature.onListValueObserved(
                ((WidgetListBase<?, ?>) (Object) this).getScrollbar().getValue());
    }

    @Unique
    private String xtweak$fingerprint(WidgetListBase<?, ?> self)
    {
        List<?> entries = self.getCurrentEntries();
        StringBuilder builder = new StringBuilder();

        for (Object entry : entries)
        {
            if (entry instanceof GuiConfigsBase.ConfigOptionWrapper wrapper)
            {
                IConfigBase config = wrapper.getConfig();
                builder.append(config != null ? config.getName() : wrapper.getLabel());
                builder.append(MalilibScrollMemoryFeature.FINGERPRINT_SEPARATOR);
            }
        }

        return Integer.toHexString(builder.toString().hashCode()) + ":" + entries.size();
    }
}
