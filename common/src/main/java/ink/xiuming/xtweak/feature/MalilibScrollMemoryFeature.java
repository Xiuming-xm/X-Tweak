package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.List;

import fi.dy.masa.malilib.config.ConfigManager;
import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * malilib 配置界面滚动位置记忆 —— malilib 模组的配置界面 / X-Tweak 自己的配置界面，
 * 重新打开时恢复上次的列表滚动位置。
 *
 * <p><b>与「模组列表滚动位置记忆」（{@link ModListScrollMemoryFeature}）的关系</b>：同一个思路，
 * 但那一支是给 ModMenu 的 {@code ModListWidget} 做的（MC 自己的 {@code ObjectSelectionList}，
 * 滚动值是 {@code double}），本支做的是 malilib 的 GUI 框架
 * （{@code WidgetListBase} + {@code GuiScrollBar}，滚动值是 <b>int 行号</b>）。两者各写各的，
 * 互不影响。</p>
 *
 * <h2>malilib 真实 API（javap 证据）</h2>
 *
 * <p>核对基准：{@code
 * malilib-765234bd\0.27.20\malilib-765234bd-0.27.20.jar}，
 * 命令 {@code javap -p -c -cp <jar> <类名>}。</p>
 *
 * <pre>
 * // fi.dy..malilib.gui.GuiScrollBar —— 滚动值就在这个控件里
 * public int  getValue();        // 当前滚动值（= 第一条可见条目的下标）
 * public void setValue(int);     // 直接赋值，内部不钳制
 * public int  getMaxValue();     // 上界，由 reCreateListEntryWidgets() 末尾 setMaxValue() 刷新
 *
 * // fi.dy..malilib.gui.widgets.WidgetListBase
 * public  fi.dy..malilib.gui.GuiScrollBar getScrollbar();   // 拿滚动条（public，不需要 Accessor）
 * public  java.util.List&lt;TYPE&gt; getCurrentEntries();  // 返回 listContents 本体（当前页条目）
 * protected boolean hasFilter();                 // 搜索框有过滤词时为 true（null 安全）
 * protected void refreshBrowserEntries();        // listContents.clear() → addFiltered/NonFiltered → reCreateListEntryWidgets()
 * public  void refreshEntries();                 // 只是转调 refreshBrowserEntries()
 * protected void reCreateListEntryWidgets();     // 末尾才 GuiScrollBar.setMaxValue(...)
 *
 * // fi.dy..malilib.gui.GuiConfigsBase（abstract class，extends GuiListBase）
 * public void initGui();   // → GuiListBase.initGui() → GuiBase.initGui() + getBrowserWidth/Height + widget.setSize + widget.initGui()
 * public void removed();   // <b>只</b>处理「配置项有改动就落盘」，<b>没有</b>调用 super.removed()
 * public java.lang.String getModId();
 *
 * // net.minecraft.client.Minecraft#setScreen(Screen)（官方映射 jar 反汇编，偏移 27..206）
 *   27..41 : if (this.screen != null) this.screen.removed();   // 旧界面先 removed
 *  158..160: this.screen = guiScreen;
 *  177..206: guiScreen.init(w, h);                             // 新界面后 init
 * // net.minecraft.client.gui.screens.Screen#init(int,int) 是 final：
 * //   initialized == false → this.init()（malilib 的 GuiBase.init() → this.initGui()）
 * //   initialized == true  → this.repositionElements()，<b>不会</b>再调 initGui()
 * </pre>
 *
 * <h2>记录 / 恢复的时机</h2>
 *
 * <ul>
 *   <li><b>开始一次会话</b>：{@code GuiConfigsBase.initGui()} 的 HEAD
 *       （{@link ink.xiuming.xtweak.mixin.ConfigScrollMemoryScreenMixin}）。
 *       此时先把上一个界面的滚动位置落袋，再开新会话、置「待恢复」标记。</li>
 *   <li><b>记录当前滚动值</b>：{@code WidgetListBase.drawContents(...)} 的 HEAD —— 每帧读一次
 *       {@code getScrollbar().getValue()}。滚轮、拖滚动条、键盘上下、代码里主动改，
 *       所有能改变滚动值的路径都会在<b>下一帧画出来的时候</b>被记下，
 *       等价于「记玩家最后看到的位置」，也省掉了 4 个分别注入的观察点。</li>
 *   <li><b>换页（页签 / 模组切换器）</b>：{@code WidgetListBase.refreshEntries()} 的 RETURN。
 *       malilib 的配置列表换页就是把条目集合换掉再 refreshEntries（实测 X-Tweak 自己的
 *       {@code XTweakConfigGui.selectTab()} 就是 {@code getListWidget().refreshEntries()}），
 *       这里用「条目指纹」判断是否换了页：换了就提交旧页、恢复新页。</li>
 *   <li><b>关闭界面</b>：{@code GuiConfigsBase.removed()} 的 HEAD（MC 的
 *       {@code setScreen} 保证会调）→ 提交 + <b>立刻落盘</b>，所以关掉界面后马上强退也不丢。</li>
 * </ul>
 *
 * <h2>持久化</h2>
 *
 * <p>复用 malilib 的 {@code ConfigManager}：本功能的两个「内部状态」配置项挂在
 * {@link XTweakConfigs.Features#HIDDEN_OPTIONS} 上（会随 {@code xtweak.json} 读写，
 * 但<b>不出现在界面上</b>）：</p>
 *
 * <ul>
 *   <li>{@link PersonalConfig.MalilibScrollMemory#SCROLL_POSITIONS}
 *       （{@code ConfigStringList}）—— 按界面区分的滚动位置表。每提交一次写两条：
 *       <ul>
 *         <li>{@code 界面类名=滚动值} —— 该界面的「最近一次位置」（也是没命中页签条目时的回退值）；</li>
 *         <li>{@code 界面类名#条目指纹=滚动值} —— 该界面<b>当前这一页</b>的位置，
 *             页签之间各记各的。</li>
 *       </ul>
 *       解析一律用 {@code lastIndexOf('=')} + {@code Integer.parseInt} 的容错写法：
 *       任何解析不出数字的条目都<b>原样保留</b>，只当它不存在。</li>
 *   <li>{@link PersonalConfig.MalilibScrollMemory#SCROLL_AMOUNT}
 *       （{@code ConfigDouble}）—— 最近一次落盘的滚动值，单槽（诊断用 +
 *       整张位置表为空时（手改过配置 / 从旧版本升级）的最后兜底）。</li>
 * </ul>
 *
 * <p><b>不另写第二份 JSON</b>：写入后调 {@code ConfigManager.getInstance().onConfigsChanged("xtweak")}，
 * 由 {@code XTweakConfigHandler#save()} 把整份 {@code xtweak.json}（含这两个内部状态）写出去。</p>
 *
 * <h2>与「快速界面滚动」的关系（互不干扰）</h2>
 *
 * <p> + {@code ink.xiuming.xtweak.mixin.WidgetListBaseMixin} 改的是
 * {@code offsetSelectionOrScrollbar(IZ)V} 的<b>入参</b>（一次滚轮滚几行，走 {@code @ModifyArg}）；
 * 本功能只在 {@code refreshEntries}/drawContents 上做 {@code @Inject} 回调，
 * 读写的都是 {@code GuiScrollBar} 里<b>已经算好的最终值</b>。
 * 两者挂在同一个类上但注入器类型与读写对象都不同，不会互相覆盖，也不会叠乘。</p>
 *
 * <h2>与其它 malilib 模组的关系</h2>
 *
 * <p>只认 {@code GuiConfigsBase} 的子类（malilib 模组的配置界面 / X-Tweak 的配置界面都继承它），
 * 其它 malilib 界面（常见的区域编辑器、方块列表等 {@code GuiListBase} 子类）<b>不碰</b>：
 * 会话是由配置界面开的，会话没开时本类全部方法都是空操作。</p>
 *
 * <h2>已知取舍</h2>
 *
 * <ul>
 *   <li><b>指纹会随配置项增减而变</b>：某个模组更新、加了新配置项之后，那一页的滚动位置会「忘」一次
 *       （这时会退到该界面的「类名条目」值，不会完全丢）。这是刻意取舍 —— 指纹方案换来的
 *       「页签之间各记各的」比「永不失忆」更值。</li>
 *   <li><b>搜索过滤中不记也不恢复</b>：过滤状态下的条目集合每次敲键都在变，
 *       记下来只会把位置表灌满垃圾（half 的 {@code ConfigScrollMemory.save/restore}
 *       也是直接 {@code if (hasFilter(widget)) return;}），所以与它保持一致。</li>
 *   <li><b>不做定时落盘</b>：只有「换页」与「关界面」两个提交点会写盘（都不是每帧事件），
 *       所以不需要 tick 节流。代价是界面开着时崩游戏会丢掉这一次的位置。</li>
 *   <li><b>界面实例被复用时不会触发</b>：MC 的 {@code Screen.init(int,int)} 是 final，
 *       同一个界面实例第二次打开只会走 {@code repositionElements()}，<b>不再调 initGui()</b>；
 *       但那种情况下 malilib 的列表控件本身就没被重建，滚动位置天然还在，
 *       不需要本功能介入。</li>
 * </ul>
 */
public final class MalilibScrollMemoryFeature
{
    /** 「没有记录 / 不该恢复」的哨兵值（malilib 的滚动值恒 &gt;= 0） */
    public static final int NO_VALUE = -1;

    /** 位置表最多存多少条（页签很多也不至于让配置文件无限膨胀） */
    private static final int MAX_POSITIONS = 128;

    /** 位置表里「界面类名」与「条目指纹」的分隔符 */
    private static final char KEY_SEPARATOR = '#';

    /** 位置表里「键」与「值」的分隔符（解析用 lastIndexOf，键里不会出现它） */
    private static final char ENTRY_SEPARATOR = '=';

    /**
     * 拼条目指纹时的分隔符（SOH 控制字符，配置名里不可能出现），
     * 由 {@code ConfigScrollMemoryListMixin} 使用。
     */
    public static final char FINGERPRINT_SEPARATOR = '\u0001';

    /** 当前会话的界面实例（用于识别 {@code removed()} 是不是在拆掉当前会话） */
    private static Object sessionScreen;

    /** 当前会话的界面类名（位置表里的一级键） */
    private static String sessionScreenClass;

    /** 当前会话的完整键：{@code 界面类名#条目指纹} */
    private static String sessionKey;

    /** 当前会话最后一次观察到的滚动值（{@link #NO_VALUE} = 还没有可用值） */
    private static int sessionValue = NO_VALUE;

    /** 这次会话是否还等着「把存下来的值写回列表」（列表重建后的第一次 refresh 消费它） */
    private static boolean restorePending;

    /** 有改动还没落盘 */
    private static boolean dirty;

    private MalilibScrollMemoryFeature()
    {
    }

    /** 总开关（malilib 配置界面滚动位置记忆）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.MALILIB_SCROLL_MEMORY.getBooleanValue();
    }

    /**
     * 配置界面开始一次 {@code initGui()}（由 {@code ConfigScrollMemoryScreenMixin} 调用）。
     *
     * <p>MC 的 {@code Minecraft#setScreen} 保证「旧界面 {@code removed()} 在前、新界面
     * {@code init()} 在后」，所以这里正常只会看到上一次会话已经被 {@link #onScreenRemoved} 收尾过；
     * 但同一个界面实例重新 initGui（窗口缩放、malilib 的模组切换器复用实例）会走到这里两次，
     * 所以这里也再提交一次（{@link #commit} 自带「值没变就不写」的判断，重复调用是幂等的）。</p>
     */
    public static void onScreenInit(Object screen, String screenClassName)
    {
        boolean enabled = isEnabled();

        commit(sessionKey, sessionValue);

        sessionScreen = screen;
        sessionScreenClass = screenClassName;
        sessionKey = null;
        sessionValue = NO_VALUE;
        // 列表马上就会被重建（initGui → getListWidget → setSize → widget.initGui → refreshEntries），
        // 重建后的第一次 refreshEntries 负责把存下来的值写回去
        restorePending = enabled;

        if (enabled)
        {
            flush();
        }
    }

    /**
     * 配置界面关闭（由 {@code ConfigScrollMemoryScreenMixin} 注入
     * {@code GuiConfigsBase.removed()} 的 HEAD）。
     *
     * <p>用实例同一性判断「拆的是不是当前会话」：万一以后 MC 把 {@code setScreen} 里
     * {@code removed()} 与 {@code init()} 的顺序反过来，新界面 init 之后旧界面的 removed
     * 也不会把新会话清掉。</p>
     */
    public static void onScreenRemoved(Object screen)
    {
        if (screen != sessionScreen)
        {
            return;
        }

        commit(sessionKey, sessionValue);

        sessionScreen = null;
        sessionScreenClass = null;
        sessionKey = null;
        sessionValue = NO_VALUE;
        restorePending = false;

        flush();
    }

    /**
     * 列表条目集合被重建（由 {@code ConfigScrollMemoryListMixin} 注入
     * {@code WidgetListBase.refreshEntries()} 的 RETURN 调用）。
     *
     * @param fingerprint 当前页条目的指纹（换页会变）
     * @param currentValue 列表刚重建完时的滚动值
     * @param maxValue {@code getScrollbar().getMaxValue()}（{@code reCreateListEntryWidgets()} 末尾刚刷过）
     * @return 需要写回 {@code GuiScrollBar} 的滚动值；{@link #NO_VALUE} = 保持原样
     */
    public static int onListRefreshed(String fingerprint, int currentValue, int maxValue)
    {
        if (isEnabled() == false || sessionScreenClass == null)
        {
            return NO_VALUE;
        }

        String key = sessionScreenClass + KEY_SEPARATOR + fingerprint;
        boolean pageChanged = sessionKey == null || sessionKey.equals(key) == false;

        // 换了页（页签 / 模组切换器）：先把上一页的位置落袋，再按新页的键去查
        if (pageChanged)
        {
            commit(sessionKey, sessionValue);
            sessionKey = key;
        }

        if (pageChanged || restorePending)
        {
            restorePending = false;

            int saved = findPosition(key);

            if (saved >= 0)
            {
                int value = Math.max(0, Math.min(saved, Math.max(0, maxValue)));
                sessionValue = value;
                flush();

                return value;
            }
        }

        sessionValue = Math.max(0, currentValue);
        restorePending = false;

        return NO_VALUE;
    }

    /**
     * 观察当前滚动值（由 {@code ConfigScrollMemoryListMixin} 注入
     * {@code WidgetListBase.drawContents(...)} 的 HEAD 调用，每帧一次）。
     *
     * <p>只写内存，不落盘 —— 落盘只在换页 / 关界面两个提交点发生。</p>
     */
    public static void onListValueObserved(int value)
    {
        if (isEnabled() && sessionKey != null && value >= 0)
        {
            sessionValue = value;
        }
    }

    /**
     * 把「脏了」的位置表写进 {@code xtweak.json}：通知 malilib 的配置管理器
     * 「xtweak 的配置脏了」，它会转调 {@code XTweakConfigHandler#save()}。
     */
    public static void flush()
    {
        if (dirty == false)
        {
            return;
        }

        dirty = false;

        try
        {
            ConfigManager.getInstance().onConfigsChanged(Reference.MOD_ID);
        }
        catch (Exception e)
        {
            XtweakLog.error("malilib 界面滚动记忆", "写入配置", "把 malilib 配置界面的滚动位置写进配置文件失败（仅影响下次打开时的位置，游戏继续运行）", e);
        }
    }

    /**
     * 提交一个（键, 滚动值）：同时更新「页签级」与「界面类名级」两条，
     * 值没变化时什么都不做（避免刷新页面时反复写盘）。
     */
    private static void commit(String pageKey, int value)
    {
        if (isEnabled() == false || pageKey == null || value < 0 || sessionScreenClass == null)
        {
            return;
        }

        List<String> current = PersonalConfig.MalilibScrollMemory.SCROLL_POSITIONS.getStrings();
        List<String> updated = new ArrayList<>(current);

        putEntry(updated, pageKey, value);
        putEntry(updated, sessionScreenClass, value);

        if (updated.equals(current) == false)
        {
            if (updated.size() > MAX_POSITIONS)
            {
                updated = new ArrayList<>(updated.subList(updated.size() - MAX_POSITIONS, updated.size()));
            }

            PersonalConfig.MalilibScrollMemory.SCROLL_POSITIONS.setStrings(updated);
            PersonalConfig.MalilibScrollMemory.SCROLL_AMOUNT.setDoubleValue(value);
            dirty = true;
        }
    }

    /** 在位置表里写一条 {@code 键=值}（同键覆盖，不新建重复条目）。 */
    private static void putEntry(List<String> entries, String key, int value)
    {
        String prefix = key + ENTRY_SEPARATOR;

        for (int i = 0; i < entries.size(); ++i)
        {
            String existing = entries.get(i);
            int separator = existing.lastIndexOf(ENTRY_SEPARATOR);

            // 容错：没有 '='（或 '=' 在开头）的条目一律当外来的坏数据，原样留着不动
            if (separator <= 0 || existing.startsWith(prefix) == false)
            {
                continue;
            }

            entries.set(i, prefix + value);
            return;
        }

        entries.add(prefix + value);
    }

    /**
     * 查一个键对应的滚动值。
     *
     * <p>三级回退：<b>页签级</b> → <b>界面类名级</b>（模组更新改了配置项、指纹对不上时仍然记得该界面
     * 大概在哪）→ <b>单槽兜底</b>（整张位置表为空，即配置文件被手改过时）。</p>
     *
     * @return 查到的滚动值；{@link #NO_VALUE} = 没有任何可用记录
     */
    private static int findPosition(String pageKey)
    {
        List<String> entries = PersonalConfig.MalilibScrollMemory.SCROLL_POSITIONS.getStrings();

        int value = findEntry(entries, pageKey);

        if (value >= 0)
        {
            return value;
        }

        value = findEntry(entries, sessionScreenClass);

        if (value >= 0)
        {
            return value;
        }

        if (entries.isEmpty())
        {
            double fallback = PersonalConfig.MalilibScrollMemory.SCROLL_AMOUNT.getDoubleValue();

            if (Double.isNaN(fallback) == false && fallback >= 0.0)
            {
                return (int) fallback;
            }
        }

        return NO_VALUE;
    }

    /** 精确匹配 {@code 键=值} 并解析值；找不到或值不是数字都返回 {@link #NO_VALUE}。 */
    private static int findEntry(List<String> entries, String key)
    {
        if (key == null)
        {
            return NO_VALUE;
        }

        String prefix = key + ENTRY_SEPARATOR;

        for (String entry : entries)
        {
            int separator = entry.lastIndexOf(ENTRY_SEPARATOR);

            if (separator <= 0 || entry.startsWith(prefix) == false)
            {
                continue;
            }

            try
            {
                return Integer.parseInt(entry.substring(separator + 1).trim());
            }
            catch (NumberFormatException e)
            {
                // 容错：值不是数字（手改坏了 / 以后换了格式）就当这条不存在
                return NO_VALUE;
            }
        }

        return NO_VALUE;
    }
}
