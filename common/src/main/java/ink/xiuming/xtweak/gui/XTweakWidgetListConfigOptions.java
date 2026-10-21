package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;

/**
 * 本模组专用的配置列表控件 —— 只负责「换成本模组的行控件」
 * （{@link XTweakWidgetConfigOption}：折叠按钮、条件禁用、故障标黄等）。
 *
 * <p><b>置顶 / 过滤 / 子项判定已经全部上移到 malilib 层</b>
 * （{@code ConfigFavoritesListMixin} 注入 {@code WidgetListConfigOptions#reCreateListEntryWidgets}），
 * 所以这里刻意<b>不再</b>覆写 {@code getShouldSortList()} / {@code getComparator()} /
 * {@code addFilteredContents()} / {@code addNonFilteredContents()}：</p>
 * <ul>
 *   <li>以前在这里覆写，只对本模组自己的页面生效（用户实测问题 #3：
 *       收藏在其它模组的配置页里完全没用）；</li>
 *   
 *   <li>现在由 {@code FavoritesOrdering} 按「父项 + 子设置」整块重排，
 *       本类保持默认的 {@code shouldSortList = false}（malilib 0.27.20 的默认值），
 *       让重排结果原样进入条目控件创建。</li>
 * </ul>
 *
 * <p>总开关 {@code configFavorites} 关闭时，malilib 侧的注入点在第一行就 return，
 * 本类也不做任何额外处理，行为与加入收藏夹之前相同。</p>
 */
public class XTweakWidgetListConfigOptions extends WidgetListConfigOptions
{
    public XTweakWidgetListConfigOptions(int x, int y, int width, int height, int configWidth, float zLevel,
            boolean useKeybindSearch, GuiConfigsBase parent)
    {
        super(x, y, width, height, configWidth, zLevel, useKeybindSearch, parent);
    }

    @Override
    protected WidgetConfigOption createListEntryWidget(int x, int y, int listIndex, boolean isOdd,
            GuiConfigsBase.ConfigOptionWrapper wrapper)
    {
        return new XTweakWidgetConfigOption(x, y, this.browserEntryWidth, this.browserEntryHeight,
                this.maxLabelWidth, this.configWidth, wrapper, listIndex, this.parent, this);
    }
}
