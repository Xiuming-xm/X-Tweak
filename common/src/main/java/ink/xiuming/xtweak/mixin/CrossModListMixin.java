package ink.xiuming.xtweak.mixin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptionsBase;
import ink.xiuming.xtweak.gui.ICrossModList;
import ink.xiuming.xtweak.gui.XTweakConfigGui;
import ink.xiuming.xtweak.options.CrossModEdit;
import net.minecraft.client.Minecraft;


@Mixin(value = WidgetListConfigOptions.class, remap = false)
public abstract class CrossModListMixin
        extends WidgetListConfigOptionsBase<GuiConfigsBase.ConfigOptionWrapper, WidgetConfigOption>
        implements ICrossModList
{
    protected CrossModListMixin(int x, int y, int width, int height, int configWidth)
    {
        super(x, y, width, height, configWidth);
    }

    
    @Inject(method = "getAllEntries", at = @At("RETURN"), require = 0, cancellable = true)
    private void xtweak$crossModEntries(CallbackInfoReturnable<Collection<GuiConfigsBase.ConfigOptionWrapper>> cir)
    {
        Object screen = Minecraft.getInstance().screen;

        if (screen == null || screen instanceof XTweakConfigGui || CrossModEdit.enabled() == false)
        {
            return;
        }

        Collection<GuiConfigsBase.ConfigOptionWrapper> entries = cir.getReturnValue();

        if (entries == null || entries.isEmpty())
        {
            return;
        }

        String page = CrossModEdit.pageOf(screen);
        CrossModEdit.setCurrentList(page, (ICrossModList) (Object) this);
        List<String> order = CrossModEdit.order(page);
        Map<String, Integer> index = new LinkedHashMap<>();

        for (int i = 0; i < order.size(); i++)
        {
            index.put(order.get(i), i);
        }

        List<GuiConfigsBase.ConfigOptionWrapper> visible = new ArrayList<>(entries.size());

        for (GuiConfigsBase.ConfigOptionWrapper wrapper : entries)
        {
            IConfigBase config = wrapper.getConfig();

            if (config != null && CrossModEdit.isHidden(page, config)
                    && ink.xiuming.xtweak.options.ConfigUiLayout.showHidden() == false)
            {
                continue;
            }

            visible.add(wrapper);
        }

        if (index.isEmpty() == false)
        {
            visible.sort((a, b) -> Integer.compare(
                    index.getOrDefault(a.getConfig() == null ? "" : a.getConfig().getName(), Integer.MAX_VALUE),
                    index.getOrDefault(b.getConfig() == null ? "" : b.getConfig().getName(), Integer.MAX_VALUE)));
        }

        cir.setReturnValue(visible);
    }

    
    @Inject(method = "getEntryStringsForFilter", at = @At("RETURN"), require = 0, cancellable = true)
    private void xtweak$searchEnhance(GuiConfigsBase.ConfigOptionWrapper entry,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<List<String>> cir)
    {
        if (entry == null || entry.getConfig() == null
                || ink.xiuming.xtweak.config.PersonalConfig.MalilibSmoothScroll.SEARCH_ENHANCE.getBooleanValue() == false)
        {
            return;
        }

        List<String> strings = cir.getReturnValue();

        if (strings == null)
        {
            return;
        }

        strings = new ArrayList<>(strings);
        cir.setReturnValue(strings);

        IConfigBase config = entry.getConfig();
        java.util.Locale locale = java.util.Locale.ROOT;
        net.minecraft.client.gui.screens.Screen screen = Minecraft.getInstance().screen;
        String page = screen == null ? null : CrossModEdit.pageOf(screen);
        String customName = page == null ? null : CrossModEdit.displayName(page, config);
        String display = customName != null && customName.isBlank() == false
                ? customName : config.getConfigGuiDisplayName();

        if (display != null && display.isBlank() == false)
        {
            strings.add(display.toLowerCase(locale));
        }

        String tip = page == null ? null : CrossModEdit.tooltipText(page, config);

        if (tip != null && tip.isBlank() == false)
        {
            strings.add(tip.toLowerCase(locale));
        }

        String shown = page == null
                ? ink.xiuming.xtweak.requirements.FeatureRequirements.hoverInfo(config)
                : CrossModEdit.originalTooltip(config);

        if (shown != null && shown.isBlank() == false)
        {
            strings.add(shown.toLowerCase(locale));
        }

        String comment = CrossModEdit.rawComment(config);
        String translated = CrossModEdit.translatedComment(config);

        if (translated != null)
        {
            strings.add(translated.toLowerCase(locale));
        }
        else if (comment != null && comment.isBlank() == false)
        {
            strings.add(comment.toLowerCase(locale));
        }
    }

    @Override
    @Unique
    public IConfigBase xtweak$configAt(double mouseY)
    {
        IConfigBase best = null;
        double bestDistance = Double.MAX_VALUE;

        for (WidgetConfigOption widget : this.listWidgets)
        {
            if (widget.getEntry() == null)
            {
                continue;
            }

            double top = widget.getY();
            double bottom = top + widget.getHeight();

            if (mouseY >= top && mouseY < bottom)
            {
                return widget.getEntry().getConfig();
            }

            
            
            double center = (top + bottom) * 0.5D;
            double distance = Math.abs(mouseY - center);

            if (distance < bestDistance)
            {
                bestDistance = distance;
                best = widget.getEntry().getConfig();
            }
        }

        return best;
    }

    @Override
    @Unique
    public boolean xtweak$isOnRow(double mouseX, double mouseY)
    {
        for (WidgetConfigOption widget : this.listWidgets)
        {
            if (widget.getEntry() == null || mouseY < widget.getY()
                    || mouseY >= widget.getY() + widget.getHeight())
            {
                continue;
            }

            
            int right = widget.getX();

            try
            {
                for (fi.dy.masa.malilib.gui.widgets.WidgetBase sub
                        : ((WidgetContainerAccessor) widget).xtweak$subWidgets())
                {
                    right = Math.max(right, sub.getX() + sub.getWidth());
                }
            }
            catch (Throwable ignored)
            {
                right = widget.getX() + widget.getWidth();
            }

            if (mouseX >= widget.getX() && mouseX < right)
            {
                return true;
            }
        }

        return false;
    }

    @Override
    @Unique
    public IConfigBase xtweak$configByName(String name)
    {
        if (name == null)
        {
            return null;
        }

        for (WidgetConfigOption widget : this.listWidgets)
        {
            if (widget.getEntry() != null && widget.getEntry().getConfig() != null
                    && name.equals(widget.getEntry().getConfig().getName()))
            {
                return widget.getEntry().getConfig();
            }
        }

        return null;
    }

    @Override
    @Unique
    public List<String> xtweak$configNames()
    {
        List<String> names = new ArrayList<>();

        for (WidgetConfigOption widget : this.listWidgets)
        {
            if (widget.getEntry() != null && widget.getEntry().getConfig() != null)
            {
                names.add(widget.getEntry().getConfig().getName());
            }
        }

        return names;
    }

    @Override
    @Unique
    public boolean xtweak$isLabelArea(double mouseX, double mouseY)
    {
        for (WidgetConfigOption widget : this.listWidgets)
        {
            if (mouseY >= widget.getY() && mouseY < widget.getY() + widget.getHeight())
            {
                
                return mouseX >= widget.getX()
                        && mouseX < widget.getX() + Math.max(120, widget.getWidth() / 2);
            }
        }

        return false;
    }

    @Override
    @Unique
    public void xtweak$refresh()
    {
        ((WidgetListConfigOptions) (Object) this).refreshEntries();
    }
}
