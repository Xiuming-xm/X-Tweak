package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;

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
        return new XTweakListWidgetConfigOption(x, y, this.browserEntryWidth, this.getBrowserEntryHeightFor(wrapper),
                this.maxLabelWidth, this.configWidth, wrapper, listIndex, this.parent, this);
    }
}
