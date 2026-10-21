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

/**
 * 配置项收藏夹 —— <b>列表侧</b>（对<b>所有</b> malilib 配置页面生效）。
 *
 * <p><b>目标类身份（javap 实测，malilib 0.27.20）</b>：{@code WidgetListConfigOptions}
 * 是 {@code class}（不是 interface），{@code extends WidgetListConfigOptionsBase<...>}，
 * 目标在 malilib 里 ⇒ <b>必须 {@code remap = false}</b>。</p>
 *
 * <h2>两个注入点（javap -p -c 核对）</h2>
 * <pre>
 * protected Collection&lt;ConfigOptionWrapper&gt; getAllEntries();
 *      0: getfield parent     // GuiConfigsBase
 *      4: invokevirtual GuiConfigsBase.getConfigs:()Ljava/util/List;
 *      7: areturn             ← 第一枪（RETURN）：这里是「过滤/搜索之前」的完整配置表
 *
 * protected void reCreateListEntryWidgets();   (WidgetListConfigOptions)
 *      0: getfield listContents                     // ← 第二枪（HEAD）
 *      6: invokevirtual getMaxNameLengthWrapped
 *     13: invokespecial WidgetListConfigOptionsBase.reCreateListEntryWidgets
 *
 * protected void refreshBrowserEntries();       (WidgetListBase)
 *      0: listContents.clear()
 *      9: getAllEntries()
 *     14: hasFilter() ? addFilteredContents : addNonFilteredContents
 *     35: getShouldSortList() ? sort : -
 *     54: reCreateListEntryWidgets()              ← 上面第二枪在这里生效
 * </pre>
 *
 * <p><b>为什么第一枪要抓 {@code getAllEntries}</b>：搜索过滤是「逐行独立匹配」的，
 * 父项不匹配、只有子项匹配时，行集合里就只剩一个孤儿子项。若拿过滤后的行去判断
 * 「谁是子设置」，这个子项会被误当成顶层项、允许被单独收藏（正是用户实测问题 #2）。
 * 完整配置表里父项一定在（malilib 只会在分组展开时才把子项放进 {@code getConfigs()}），
 * 所以从这里算「子项 → 顶层父项」最可靠。</p>
 *
 * <p><b>为什么第二枪选 {@code reCreateListEntryWidgets} 的 HEAD</b>：</p>
 * <ol>
 *   <li>{@code addNonFilteredContents} <b>不是</b> {@code WidgetListConfigOptions} 自己的方法
 *       （继承自 {@code WidgetListBase}），直接对它写 {@code @Inject} 会「0 个候选」启动即崩；</li>
 *   <li>{@code reCreateListEntryWidgets} 是「过滤/搜索都算完、条目控件还没建」的唯一公共收口，
 *       一次注入同时覆盖「无搜索」与「有搜索」两条路径；</li>
 *   <li>它就在 {@code listContents} 填好之后、{@code maxLabelWidth} 计算之前 ——
 *       重排/过滤后的行集合能直接参与标签宽度计算。</li>
 * </ol>
 *
 * <p>这里做两件事：</p>
 * <ul>
 *   <li>用完整配置表算出「子项 → 顶层父项」映射，供 ★ 按钮判断「只在顶层行显示」；</li>
 *   
 * </ul>
 *
 * <p>关闭 {@code configFavorites} 时两个注入点都直接 return：<b>不重排、不过滤</b>，
 * {@code listContents} 保持 malilib 原本的顺序，其它模组的页面行为与安装本模组前相同。
 * ★ 按钮也不会出现（{@code ConfigFavoritesOptionMixin} 同样在第一行 return）。</p>
 */
@Mixin(value = WidgetListConfigOptions.class, remap = false)
public abstract class ConfigFavoritesListMixin
        extends WidgetListConfigOptionsBase<GuiConfigsBase.ConfigOptionWrapper, WidgetConfigOption>
        implements IFavoritesList
{
    /** 本次刷新「过滤之前」的完整配置表（{@code getAllEntries()} 的返回值）。 */
    @Unique
    private Collection<GuiConfigsBase.ConfigOptionWrapper> xtweak$allEntries;

    /** 子项名 → 顶层父项名（每次重建列表时刷新）。 */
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
            // 兜底：若某些页面没走 getAllEntries（理论上不会），至少别把子项当顶层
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
        return configName != null && this.xtweak$childRoots.containsKey(configName);
    }
}
