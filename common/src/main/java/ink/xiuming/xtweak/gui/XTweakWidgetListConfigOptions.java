package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;
import ink.xiuming.xtweak.options.ConfigCurve;
import ink.xiuming.xtweak.options.ConfigUiLayout;

public class XTweakWidgetListConfigOptions extends WidgetListConfigOptions
{
    private IConfigBase dragTarget;

    public GuiConfigsBase getGuiParent()
    {
        return this.parent;
    }

    public XTweakWidgetListConfigOptions(int x, int y, int width, int height, int configWidth, float zLevel,
            boolean useKeybindSearch, GuiConfigsBase parent)
    {
        super(x, y, width, height, configWidth, zLevel, useKeybindSearch, parent);
    }

    @Override
    protected java.util.List<String> getEntryStringsForFilter(
            fi.dy.masa.malilib.gui.GuiConfigsBase.ConfigOptionWrapper entry)
    {
        if (searchEnhance() == false || entry == null || entry.getConfig() == null)
        {
            return super.getEntryStringsForFilter(entry);
        }

        return searchInfo(entry.getConfig()).strings;
    }

    private static boolean searchEnhance()
    {
        try
        {
            return ink.xiuming.xtweak.config.PersonalConfig.MalilibSmoothScroll.SEARCH_ENHANCE.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    



    @Override
    protected boolean entryMatchesFilter(fi.dy.masa.malilib.gui.GuiConfigsBase.ConfigOptionWrapper entry,
            String filter)
    {
        if (searchEnhance() == false || entry == null || entry.getConfig() == null)
        {
            return super.entryMatchesFilter(entry, filter);
        }

        final CachedSearch info = searchInfo(entry.getConfig());

        
        if (super.entryMatchesFilter(entry, filter))
        {
            return true;
        }

        final String needle = filter == null ? "" : filter.toLowerCase(java.util.Locale.ROOT).trim();

        if (needle.isEmpty())
        {
            return true;
        }

        
        
        
        return info.blob.contains(needle);
    }

    
    private static final class CachedSearch
    {
        private String version;
        private java.util.List<String> strings;
        private String blob;
    }

    private static final java.util.Map<String, CachedSearch> SEARCH_CACHE = new java.util.HashMap<>();

    
    private static final int SEARCH_BLOB_LIMIT = 260;

    private static CachedSearch searchInfo(IConfigBase config)
    {
        final String customName = ConfigUiLayout.customName(config);
        final String customTooltip = ConfigUiLayout.customTooltip(config);
        final String comment = config.getComment();
        final String version = (customName == null ? "" : customName) + '\u0000'
                + (customTooltip == null ? "" : customTooltip) + '\u0000'
                + (comment == null ? "" : comment);

        CachedSearch cached = SEARCH_CACHE.get(config.getName());

        if (cached != null && version.equals(cached.version))
        {
            return cached;
        }

        final java.util.Locale locale = java.util.Locale.ROOT;
        final String display = customName != null ? customName : config.getConfigGuiDisplayName();
        final java.util.List<String> strings = new java.util.ArrayList<>(2);
        strings.add(config.getName().toLowerCase(locale));

        if (display != null && display.isBlank() == false)
        {
            strings.add(display.toLowerCase(locale));
        }

        final StringBuilder blob = new StringBuilder(SEARCH_BLOB_LIMIT + 32);
        appendSearchText(blob, customTooltip);

        try
        {
            appendSearchText(blob, ink.xiuming.xtweak.requirements.FeatureRequirements.hoverInfo(config));
        }
        catch (Throwable ignored)
        {
        }

        appendSearchText(blob, comment);

        cached = new CachedSearch();
        cached.version = version;
        cached.strings = strings;
        cached.blob = blob.toString().toLowerCase(locale).replace('\n', ' ');

        if (SEARCH_CACHE.size() > 4096)
        {
            SEARCH_CACHE.clear();
        }

        SEARCH_CACHE.put(config.getName(), cached);
        return cached;
    }

    private static void appendSearchText(StringBuilder blob, String text)
    {
        if (text == null || text.isEmpty() || blob.length() >= SEARCH_BLOB_LIMIT)
        {
            return;
        }

        final int room = SEARCH_BLOB_LIMIT - blob.length();
        blob.append(text.length() <= room ? text : text.substring(0, room)).append(' ');
    }

    
    public boolean isMouseOverInteractive(int mouseX, int mouseY)
    {
        if (this.getSearchBarWidget() != null && this.getSearchBarWidget().isMouseOver(mouseX, mouseY))
        {
            return true;
        }

        for (WidgetConfigOption widget : this.listWidgets)
        {
            if (widget.isMouseOver(mouseX, mouseY))
            {
                return widget instanceof XTweakWidgetConfigOption row
                        ? row.isMouseOverInteractive(mouseX, mouseY)
                        : true;
            }
        }

        return false;
    }

    
    public int getEntryHeightPixels()
    {
        return this.browserEntryHeight > 0 ? this.browserEntryHeight : Math.max(12, this.entryHeight);
    }

    public void setDragTarget(int mouseY)
    {
        this.dragTarget = this.getConfigAt(mouseY);
    }

    public XTweakWidgetConfigOption getRowAt(double mouseY)
    {
        for (WidgetConfigOption widget : this.listWidgets)
        {
            if (mouseY >= widget.getY() && mouseY < widget.getY() + widget.getHeight())
            {
                return widget instanceof XTweakWidgetConfigOption row ? row : null;
            }
        }

        return null;
    }

    public IConfigBase getConfigAt(double mouseY)
    {
        for (WidgetConfigOption widget : this.listWidgets)
        {
            if (mouseY >= widget.getY() && mouseY < widget.getY() + widget.getHeight())
            {
                return widget.getEntry() == null ? null : widget.getEntry().getConfig();
            }
        }

        return null;
    }

    public void finishDrag()
    {
        final java.util.Map<String, Double> previousPositions = rowPositions();
        final long generation = SmoothMotion.generation();
        IConfigBase target = this.dragTarget;
        this.dragTarget = null;

        if (target != null)
        {
            ConfigUiLayout.moveTo(target);
        }

        if (this.parent != null)
        {
            
            SmoothMotion.markStructureChange(SmoothMotion.CHANGE_REORDER);
            this.refreshEntries();
        }

        
        if (SmoothMotion.animates(SmoothMotion.CHANGE_REORDER) && SmoothMotion.generation() == generation)
        {
            SmoothMotion.animateRows(previousPositions, rowPositions(), getEntryHeightPixels());
        }
    }

    
    @Override
    public void refreshEntries()
    {
        
        
        if (this.refreshingEntries)
        {
            return;
        }

        this.refreshingEntries = true;

        try
        {
            final boolean tabSwitch = SmoothMotion.consumeTabSwitch();
            final int change = SmoothMotion.consumeStructureChange();
            final java.util.Map<String, Double> previousPositions = rowPositions();

            super.refreshEntries();

            final java.util.Map<String, Double> currentPositions = rowPositions();

            
            
            if (tabSwitch)
            {
                SmoothMotion.animateTabEnter(currentPositions, getEntryHeightPixels());
                return;
            }

            
            
            if (SmoothMotion.animates(change))
            {
                SmoothMotion.animateRows(previousPositions, currentPositions, getEntryHeightPixels());
            }
        }
        finally
        {
            this.refreshingEntries = false;
        }
    }

    
    private java.util.Map<String, Double> rowPositions()
    {
        final java.util.Map<String, Double> positions = new java.util.LinkedHashMap<>();

        for (WidgetConfigOption widget : this.listWidgets)
        {
            if (widget.getEntry() != null && widget.getEntry().getConfig() != null)
            {
                positions.put(widget.getEntry().getConfig().getName(), (double) widget.getY());
            }
        }

        return positions;
    }

    
    private boolean refreshingEntries;

    




    public boolean beginCollapse(fi.dy.masa.malilib.config.IConfigBase option)
    {
        if (SmoothMotion.animates(SmoothMotion.CHANGE_COLLAPSE) == false
                || (option instanceof ink.xiuming.xtweak.options.IConfigWithSettings) == false)
        {
            return false;
        }

        final ink.xiuming.xtweak.options.IConfigWithSettings group =
                (ink.xiuming.xtweak.options.IConfigWithSettings) option;
        final java.util.Map<String, Double> positions = rowPositions();
        final java.util.Set<String> children = new java.util.HashSet<>();

        collectVisibleChildren(group, positions, children);

        if (children.isEmpty())
        {
            return false;
        }

        double top = Double.MAX_VALUE;
        double bottom = -Double.MAX_VALUE;

        for (String name : children)
        {
            final Double position = positions.get(name);

            if (position == null)
            {
                continue;
            }

            top = Math.min(top, position);
            bottom = Math.max(bottom, position + getEntryHeightPixels());
        }

        if (bottom <= top)
        {
            return false;
        }

        SmoothMotion.setCollapseRowHeight(getEntryHeightPixels());
        SmoothMotion.beginCollapse(positions, children, bottom, bottom - top, () ->
        {
            group.setExpanded(false);
            SmoothMotion.markStructureChange(SmoothMotion.CHANGE_COLLAPSE);
            this.refreshEntries();
        });

        return true;
    }

    private static void collectVisibleChildren(ink.xiuming.xtweak.options.IConfigWithSettings group,
            java.util.Map<String, Double> positions, java.util.Set<String> out)
    {
        for (fi.dy.masa.malilib.config.IConfigBase child : group.getSubSettings())
        {
            if (child == null)
            {
                continue;
            }

            if (positions.containsKey(child.getName()))
            {
                out.add(child.getName());
            }

            if (child instanceof ink.xiuming.xtweak.options.IConfigWithSettings nested)
            {
                collectVisibleChildren(nested, positions, out);
            }
        }
    }

    @Override
    protected int getBrowserEntryHeightFor(GuiConfigsBase.ConfigOptionWrapper wrapper)
    {
        IConfigBase config = wrapper.getConfig();

        if (config instanceof ConfigCurve curve)
        {
            return curve.isExpanded() ? 72 : this.browserEntryHeight;
        }

        return super.getBrowserEntryHeightFor(wrapper);
    }

    @Override
    protected WidgetConfigOption createListEntryWidget(int x, int y, int listIndex, boolean isOdd,
            GuiConfigsBase.ConfigOptionWrapper wrapper)
    {
        return new XTweakWidgetConfigOption(x, y, this.browserEntryWidth, this.getBrowserEntryHeightFor(wrapper),
                this.maxLabelWidth, this.configWidth, wrapper, listIndex, this.parent, this);
    }
}
