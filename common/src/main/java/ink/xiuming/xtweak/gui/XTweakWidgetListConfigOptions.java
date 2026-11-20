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

    /**
     * 直接接管过滤判定：不依赖父类 getEntryStringsForFilter 的派发路径，
     * 确保搜索增强开启时 Comment 一定参与匹配。
     */
    @Override
    protected boolean entryMatchesFilter(fi.dy.masa.malilib.gui.GuiConfigsBase.ConfigOptionWrapper entry,
            String filter)
    {
        if (searchEnhance() == false || entry == null || entry.getConfig() == null)
        {
            return super.entryMatchesFilter(entry, filter);
        }

        final CachedSearch info = searchInfo(entry.getConfig());

        // 名字/键位照旧走原版匹配（含拼音），这部分字符串很短，代价可以忽略
        if (super.entryMatchesFilter(entry, filter))
        {
            return true;
        }

        final String needle = filter == null ? "" : filter.toLowerCase(java.util.Locale.ROOT).trim();

        if (needle.isEmpty())
        {
            return true;
        }

        // Tooltip / 注释只做纯文本包含判断：以前把它们交给 malilib 的匹配器，
        // 会对每一条超长中文注释跑一遍拼音转换（wuhuclient 的 PinYinSearch），
        // 六百多条配置 × 每次按键 = 渲染线程直接卡死（jstack 里就是这条栈）。
        return info.blob.contains(needle);
    }

    /** 搜索用的缓存文本：配置名、显示名（短）与整段说明（截断）分开存，避免每次按键重算。 */
    private static final class CachedSearch
    {
        private String version;
        private java.util.List<String> strings;
        private String blob;
    }

    private static final java.util.Map<String, CachedSearch> SEARCH_CACHE = new java.util.HashMap<>();

    /** 说明文本最多取这么多字符参与"包含"匹配，足够用又能避免长文本拖慢搜索。 */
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

    /** 搜索栏或某一行内的可交互控件是否压住了鼠标（拖动滚动要绕开这些地方）。 */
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

    /** 拖动滚动的折算基准：一行配置占多少像素。 */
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
            // 拖动排序会让行整体换位置：这是"内容一直在、只是换位置"，允许补位移动画
            SmoothMotion.markStructureChange(SmoothMotion.CHANGE_REORDER);
            this.refreshEntries();
        }

        // refreshEntries 已经算过动画就跳过，避免同一批位移叠加两次。
        if (SmoothMotion.animates(SmoothMotion.CHANGE_REORDER) && SmoothMotion.generation() == generation)
        {
            SmoothMotion.animateRows(previousPositions, rowPositions(), getEntryHeightPixels());
        }
    }

    /** 展开/折叠、排序、刷新都会走这里：统一在刷新前后对比行位置，交给 SmoothMotion 做过渡。 */
    @Override
    public void refreshEntries()
    {
        // 重入保护：搜索栏重建、结构指纹刷新、滚动条回调都可能在同一帧里再次触发刷新，
        // 没有这道锁就会递归刷新，表现就是"搜索时卡死"。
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

            // 切换分类页是整页重建：走「从左侧逐行滑入」，绝不能走行位移，
            // 否则整页的新行都会先抬高一行再放下（就是看起来「往上顶一下」的那个跳动）。
            if (tabSwitch)
            {
                SmoothMotion.animateTabEnter(currentPositions, getEntryHeightPixels());
                return;
            }

            // 只有展开/折叠、拖动排序（并且对应开关打开）才补行位移；
            // 滚动与搜索一律不动，否则行会被"拉回旧位置"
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

    /** 当前列表中每行配置的 y 坐标，用于排序/展开后给移动过的行加平滑动画。 */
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

    /** 刷新重入保护：搜索/滚动/结构指纹更新可能互相触发刷新。 */
    private boolean refreshingEntries;

    /**
     * 开始折叠一个分组：先播动画，动画结束再真正收起并刷新。
     *
     * @return 是否接管了这次点击（false 表示条件不满足，走原来的立即折叠）
     */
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
