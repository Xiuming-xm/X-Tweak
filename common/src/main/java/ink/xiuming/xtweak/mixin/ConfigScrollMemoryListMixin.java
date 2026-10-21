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

/**
 * malilib 配置界面滚动位置记忆 —— <b>列表控件侧</b>：记录滚动值 + 恢复滚动值。
 *
 * <p><b>目标类身份（javap 实测）</b>：{@code WidgetListBase} 是
 * <b>{@code abstract class}</b>（不是 interface），所以本 mixin 写成 {@code abstract class}；
 * 目标在 malilib 里，<b>必须 {@code remap = false}</b>。</p>
 *
 * <h2>注入点（javap -p -c 核对，malilib 0.27.20）</h2>
 *
 * <pre>
 * public void refreshEntries();     // 0: invokevirtual refreshBrowserEntries:()V
 *                                   // 4: return      ← 类里只有 1 个 refreshEntries，且
 *                                   //                  WidgetListConfigOptions /
 *                                   //                  WidgetListConfigOptionsBase /
 *                                   //                  XTweakWidgetListConfigOptions 都没覆写它
 * protected void refreshBrowserEntries();   // listContents.clear() → getAllEntries() →
 *                                           // hasFilter() ? addFilteredContents : addNonFilteredContents
 *                                           // → getShouldSortList() ? sort : - → reCreateListEntryWidgets()
 * protected void reCreateListEntryWidgets();// 0..200: 用 scrollBar.getValue()（偏移 63..66）当首行下标建条目控件
 *                                           // 212: <b>GuiScrollBar.setMaxValue(I)V</b> ← 整个类里只有这里刷上界
 *                                           // （WidgetListConfigOptionsBase / WidgetListConfigOptions
 *                                           //   的覆写都是 invokespecial 回这一支，链不断）
 * public void drawContents(Lfi/dy//malilib/render/GuiContext;IIF)V;  // 每帧画列表时调用
 * public WidgetSearchBar getSearchBarWidget();          // 可能为 null（没开搜索框时）
 * public java.util.List&lt;TYPE&gt; getCurrentEntries();  // getfield listContents（当前页条目本体）
 * public GuiScrollBar getScrollbar();                   // getfield scrollBar（public，不必用 Accessor）
 *
 * // fi.dy..malilib.gui.widgets.WidgetSearchBar
 * public boolean hasFilter();   // public！
 *
 * // fi.dy..malilib.gui.GuiScrollBar
 * public int  getValue();     // 当前滚动值
 * public void setValue(int);  // 直接赋值，内部不做钳制 → 由这里用 getMaxValue() 自己夹
 * public int  getMaxValue();  // 上界（reCreateListEntryWidgets 末尾刚刷过）
 * </pre>
 *
 * <p><b>为什么恢复放在 {@code refreshEntries()} 的 RETURN</b>：{@code refreshBrowserEntries()}
 * 会在重建条目控件之前先读一次 {@code scrollBar.getValue()} 当首行下标，
 * 所以「必须先重建完条目、上界也已刷新（偏移 212）再写值」。{@code refreshEntries()} 的 RETURN
 * 是满足这两条的最近位置，而且<b>页签切换也走这里</b> —— 实测 X-Tweak 自己的
 * {@code XTweakConfigGui.selectTab()} 就是
 * {@code if (this.getListWidget() != null) this.getListWidget().refreshEntries();}
 * （不重建界面实例、也不调 initGui），只挂 {@code GuiConfigsBase.initGui()} 是抓不到换页的。</p>
 *
 * <p><b>为什么记录放在 {@code drawContents()} 的 HEAD</b>：滚动值有三条改动路径 ——
 * 滚轮（{@code onMouseScrolled} → {@code offsetSelectionOrScrollbar} → {@code GuiScrollBar.offsetValue}）、
 * 拖滚动条（{@code GuiScrollBar.handleDrag} 直接改 {@code currentValue}）、
 * 键盘上下键（{@code onKeyTyped} → {@code offsetSelectionOrScrollbar}）。
 * 三处最后都体现为「下一帧画出来的那个 {@code GuiScrollBar} 值」，
 * 所以每帧读一次 {@code getScrollbar().getValue()} 是覆盖最全、注入点最少的做法
 * （只读一个 int + 一次比较，没有额外分配）。</p>
 *
 * <p><b>与「快速界面滚动」的关系</b>：那个功能的 mixin（本工程已有的
 * {@code ink.xiuming.xtweak.mixin.WidgetListBaseMixin}）改的是
 * {@code offsetSelectionOrScrollbar(IZ)V} 的<b>入参</b>（{@code @ModifyArg}，一次滚几行），
 * 本 mixin 只做 {@code @Inject} 回调、读写的都是 {@code GuiScrollBar} 里算完的最终值，
 * 注入器类型与读写对象都不同，不会互相覆盖、也不会叠乘。</p>
 *
 * <p><b>刻意不用 {@code @Shadow}</b>：{@code WidgetListBase.hasFilter()} 是 protected，
 * 包外只能靠 {@code @Shadow} 拿；但 {@code @Shadow} 找不到成员时是<b>启动期硬错误</b>，
 * 与「malilib 版本漂移也不能让游戏起不来」的要求冲突。这里改成用它
 * <b>public 的等价写法</b>：{@code getSearchBarWidget() != null && searchBar.hasFilter()}
 * —— 与 {@code hasFilter()} 的字节码（{@code widgetSearchBar != null && widgetSearchBar.hasFilter()}）
 * 等价。</p>
 *
 * <p><b>{@code require = 0} 的取舍</b>：malilib 0.27.20 的这几个成员一旦在后续版本里改名/挪位置，
 * Mixin 只会打一条 warning 并跳过该注入点，游戏照常启动（代价是滚动记忆静默失效，
 * 需要看日志排查）。方法选择器一律带描述符，避免与 {@code GuiBase} 里的同名方法撞候选；
 * 描述符里只有 malilib 类型，<b>不含任何 {@code net/minecraft} 名字</b>，
 * 不会触发 Loom 的靶子重映射问题。</p>
 */
@Mixin(value = WidgetListBase.class, remap = false)
public abstract class ConfigScrollMemoryListMixin
{
    /**
     * 列表重建完（含换页）：观察当前值、按需恢复存下来的位置。
     *
     * <p>过滤状态（搜索框里有词）下<b>既不记也不恢复</b>：那种条目集合每敲一个键就变一次，
     * 记下来只会把位置表灌满一次性垃圾；half 的 {@code ConfigScrollMemory.save/restore}
     * 同样是 {@code if (hasFilter(widget)) return;}。</p>
     */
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

    /** 每帧画列表时观察一次滚动值（滚轮 / 拖滚动条 / 键盘 / 代码设置都能被这一步收进来）。 */
    @Inject(method = "drawContents(Lfi/dy/masa/malilib/render/GuiContext;IIF)V", at = @At("HEAD"), require = 0)
    private void xtweak$observeScroll(GuiContext context, int mouseX, int mouseY, float partialTicks, CallbackInfo ci)
    {
        MalilibScrollMemoryFeature.onListValueObserved(
                ((WidgetListBase<?, ?>) (Object) this).getScrollbar().getValue());
    }

    /**
     * 当前页条目的指纹 —— 用来区分「同一个配置界面的不同页签」。
     *
     * <p>配置界面的条目都是 {@code GuiConfigsBase.ConfigOptionWrapper}
     * （javap：{@code public IConfigBase getConfig();} / {@code public String getLabel();}），
     * 所以把每条的「配置名」（分组标题那种没有 config 的条目用 {@code getLabel()}）拼起来取哈希就够了 ——
     * 与配置项在界面上的顺序、翻译都无关，只要这一页的条目集合一样，指纹就一样。</p>
     *
     * <p>副作用：某个模组更新后加了新配置项，这一页的指纹会变，于是「忘」一次位置
     * （会退到位置表里该界面的「类名条目」值，不会完全丢）。这是刻意取舍 ——
     * 换来的是页签之间各记各的。</p>
     */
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
