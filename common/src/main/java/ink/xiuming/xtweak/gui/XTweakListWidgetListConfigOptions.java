package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;

/**
 * 配置列表控件 —— 只把「每行用哪个行控件」换成支持列表展开的
 * {@link XTweakListWidgetConfigOption}，其余（搜索栏、滚动、收藏夹重排、
 * 结构指纹刷新……）全部沿用父类。
 *
 * <p>接入方式只有一处：配置界面创建列表控件时改用本类即可
 * （{@code XTweakConfigGui#createListWidget}）——列表配置的行内展开就全部可用，
 * 不需要为列表再写单独的界面或单独的列表控件。</p>
 */
public class XTweakListWidgetListConfigOptions extends XTweakWidgetListConfigOptions
{
    public XTweakListWidgetListConfigOptions(int x, int y, int width, int height, int configWidth, float zLevel,
            boolean useKeybindSearch, GuiConfigsBase parent)
    {
        super(x, y, width, height, configWidth, zLevel, useKeybindSearch, parent);
    }

    @Override
    protected WidgetConfigOption createListEntryWidget(int x, int y, int listIndex, boolean isOdd,
            GuiConfigsBase.ConfigOptionWrapper wrapper)
    {
        return new XTweakListWidgetConfigOption(x, y, this.browserEntryWidth, this.browserEntryHeight,
                this.maxLabelWidth, this.configWidth, wrapper, listIndex, this.parent, this);
    }
}
