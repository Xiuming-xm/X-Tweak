package ink.xiuming.xtweak.gui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.FeatureCategories;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.feature.piston.PbSharedConfig;
import ink.xiuming.xtweak.options.ConfigAvailability;
import ink.xiuming.xtweak.options.ConfigFavorites;
import ink.xiuming.xtweak.options.ConfigLiveUpdate;
import ink.xiuming.xtweak.options.ConfigVisibility;
import ink.xiuming.xtweak.options.IConfigWithSettings;
import ink.xiuming.xtweak.options.TestProjects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * X-Tweak 配置界面 —— <b>分类页签</b> + 可折叠的功能分组。
 *
 * <p>页签由 {@link ConfigGuiTab} 声明：九个功能分类（轻自动化 / 移动 / 显示 / 操作 /
 * 修复 / 持久化 / 特殊 / 安全 / 性能）外加「示例」。</p>
 *
 * <h2>为什么分类要占一整行、还要自动换行</h2>
 * <p>十个页签横排在一条 20 像素高的行里，在常见的 GUI 缩放下会超出窗口宽度
 * （尤其中文页签名比英文宽）。所以按钮行按 {@link #TAB_MAX_WIDTH_RATIO} 自动折行，
 * 折完再按实际行数把配置列表整体下移 —— 否则第一行配置会被页签压住。</p>
 *
 * <h2>配置实时生效（需求 #6 后半）</h2>
 * <p>本界面是「改了配置要重开界面才变」这个问题的<b>现场</b>：
 * 条件可见性（例如「掉落物形式」选物理才显示翻滚速度）只在 {@code getConfigs()}
 * 里被求值，而 malilib 只在 {@code initGui()} / {@code refreshEntries()} 时调它。
 * 现在通过 {@link ConfigLiveUpdate} 订阅「配置变了」，并只在
 * <b>列表结构真的变了</b>时重建列表（{@link #refreshListIfStructureChanged()}）：</p>
 * <ul>
 *   <li>切换「掉落物形式」⇒ 可见子设置换一批 ⇒ 结构指纹变化 ⇒ <b>立刻重建</b>，
 *       不用关掉重开；</li>
 *   <li>拖数值滑块 / 切布尔开关 ⇒ 结构没变 ⇒ 什么都不做，
 *       所以拖动滑块不会被中途重建打断（这也是不能无脑 refreshEntries 的原因）。</li>
 * </ul>
 */
public class XTweakConfigGui extends GuiConfigsBase
{
    private static final int TAB_WIDTH = 70;
    private static final int TAB_HEIGHT = 20;
    private static final int TAB_SPACING = 2;
    private static final int TAB_START_X = 10;
    private static final int TAB_Y = 26;
    /** 页签行右侧留白：折行判断用「窗口宽 - 这个值」当可用宽度。 */
    private static final int TAB_RIGHT_MARGIN = 10;
    /**
     * 页签行的最大宽度占窗口宽度的比例（百分比）。
     *
     * <p>留出右侧空白是为了不和 malilib 右上角的模组切换下拉框（宽 130、
     * 起点 {@code 窗口宽 - 155}）抢位置。取 70% 是保守值：中文页签名 +
     * 十个页签在 480 像素宽（GUI 缩放 4）下大约会折成两行。</p>
     */
    private static final int TAB_MAX_WIDTH_RATIO = 70;
    /** 「只看收藏」过滤按钮与页签之间的空隙 */
    private static final int FILTER_BUTTON_GAP = 8;

    /** YACL 风格下配置列表固定从这一行开始（单行页签 20 高 + 间隙）。 */
    private static final int YACL_LIST_Y = 50;

    /** YACL 风格下页签行的鼠标命中范围（上下各留一点余量，方便点边缘）。 */
    private static final int YACL_TAB_HIT_TOP = TAB_Y - 6;
    private static final int YACL_TAB_HIT_BOTTOM = TAB_Y + TAB_HEIGHT + 4;

    /** YACL 风格下滚轮一格横向滚动的像素。 */
    private static final int YACL_SCROLL_STEP = 24;

    /** 当前页签折行占用的总高度（像素），用来把配置列表整体下移。 */
    private static int tabRowsHeight = TAB_HEIGHT;

    /** 记住上次用的页签；默认落在第一个功能分类（轻自动化）上。 */
    private static ConfigGuiTab lastTab = ConfigGuiTab.AUTO;

    static
    {
        // 「掉落物形式」：选了哪个形式就只显示那个形式相关的子设置
        //（物理 → 翻滚速度/空中倍率；2D → 侧面/阴影/3D 模型）
        ConfigVisibility.register(PersonalConfig.ItemEntityStyle.ROTATE_SPEED,
                () -> currentDropStyleMode() == ConfigEnums.DropStyleMode.PHYSICS);
        ConfigVisibility.register(PersonalConfig.ItemEntityStyle.AIR_ROTATE_MULTIPLIER,
                () -> currentDropStyleMode() == ConfigEnums.DropStyleMode.PHYSICS);
        ConfigVisibility.register(PersonalConfig.ItemEntityStyle.RENDER_SIDES,
                () -> currentDropStyleMode() == ConfigEnums.DropStyleMode.FLAT_2D);
        ConfigVisibility.register(PersonalConfig.ItemEntityStyle.CAST_SHADOWS,
                () -> currentDropStyleMode() == ConfigEnums.DropStyleMode.FLAT_2D);
        ConfigVisibility.register(PersonalConfig.ItemEntityStyle.AFFECT_3D_MODELS,
                () -> currentDropStyleMode() == ConfigEnums.DropStyleMode.FLAT_2D);

        // 订阅「配置变了」：模式类配置一改，列表结构（可见子设置）可能就变了
        ConfigLiveUpdate.addListener(XTweakConfigGui::refreshOpenScreenIfStructureChanged);
    }

    /**
     * 配置变化后的界面回调（由 {@link ConfigLiveUpdate} 在客户端 tick 尾巴上派发，
     * 也就是<b>不在</b>按钮自己的点击回调里 —— 避免重建列表时把正在处理点击的控件删掉）。
     */
    private static void refreshOpenScreenIfStructureChanged()
    {
        try
        {
            Minecraft minecraft = Minecraft.getInstance();

            if (minecraft != null && minecraft.screen instanceof XTweakConfigGui gui)
            {
                gui.refreshListIfStructureChanged();
            }
        }
        catch (Throwable ignored)
        {
            // 界面刷新失败不影响游戏；下一次配置变化还会再试
        }
    }

    /** 当前显示列表的「结构指纹」：变了才需要重建列表控件。 */
    private String lastStructure = "";

    /** 共用白名单上一次的值：变了就重建列表，让两个功能页里的两行同时刷新。 */
    private String lastSharedWhitelist;

    /**
     * 每个配置对象的<b>嵌套深度</b>（0 = 顶层功能行，1 = 子设置，2 = 子项的子项……）。
     *
     * <p>为什么单独算：缩进不能依赖「渲染时递归到第几层」，否则一旦某个配置对象被
     * 共享/提前渲染（例如手动与自动两个功能共用同一份白名单），最后应用的层级就可能不是
     * 它的真实嵌套深度。这里在构建列表前先按配置树把深度算好，渲染时只查表。</p>
     */
    private final Map<IConfigBase, Integer> depthByConfig = new IdentityHashMap<>();

    /**
     * 结构变了才重建列表。
     *
     * <p>指纹里只有「哪些行可见 / 缩进层级 / 是否折叠 / 是否故障标黄 / 是否条件禁用」，
     * 没有具体数值 —— 所以改数值不会打断拖动，改模式/可见性/故障状态/条件可用性
     * （例如打开「步高」的作弊模式）会立刻刷新。</p>
     */
    public void refreshListIfStructureChanged()
    {
        if (this.getListWidget() == null)
        {
            return;
        }

        // 手动 / 自动两个功能共用同一个「破坏白名单」实例，页面上可能同时显示两行。
        // 改其中一行时另一个控件手里的输入缓冲不会自己知道 —— 这里在值变化时重建一次列表，
        // 保证两行立刻显示同一个值（其它配置项的数值变化仍然不重建，避免打断滑块拖动）。
        String whitelist = PbSharedConfig.WHITELIST.getStringValue();

        if (this.lastSharedWhitelist == null)
        {
            this.lastSharedWhitelist = whitelist;
        }
        else if (this.lastSharedWhitelist.equals(whitelist) == false)
        {
            this.lastSharedWhitelist = whitelist;
            this.getListWidget().refreshEntries();

            return;
        }

        // 「示例」页签开关：改了要立即重建整行页签（实时显示 / 隐藏）。
        if (XTweakConfigs.Features.SHOW_EXAMPLE_TAB.getBooleanValue() != this.lastShowExampleTab)
        {
            this.initGui();
            return;
        }

        // 「YACL 风格界面」开关：改的不只是贴图，还有布局（折行 ↔ 单行滚动）
        // 与列表起点，所以必须整屏重建。这就是 Lucidity 原版「开了按钮不更新」的修法。
        if (isYaclStyle() != this.lastYaclStyle)
        {
            this.initGui();
            return;
        }

        // 收藏夹总开关自己也是列表里的一行：切换它要连带重建按钮行
        //（关闭时「只看收藏」按钮必须消失，打开时要重新出现）。
        if (ConfigFavorites.isEnabled() != this.lastFavoritesEnabled)
        {
            this.initGui();
            return;
        }

        String structure = this.computeStructureFingerprint();

        if (structure.equals(this.lastStructure))
        {
            return;
        }

        this.getListWidget().refreshEntries();
    }

    /** 当前选中的掉落物形式（读不到时按"物理"处理，与本功能的默认值一致）。 */
    private static ConfigEnums.DropStyleMode currentDropStyleMode()
    {
        Object value = PersonalConfig.ItemEntityStyle.MODE.getOptionListValue();

        return value instanceof ConfigEnums.DropStyleMode mode
                ? mode
                : ConfigEnums.DropStyleMode.PHYSICS;
    }

    private final List<YaclStyleTabButton> tabButtons = new ArrayList<>();

    /** 按钮行上的「只看收藏 / 显示全部」开关；总开关关闭时为 null（不显示）。 */
    private YaclStyleTabButton favoritesFilterButton;

    /** 上一次建界面时收藏夹总开关的状态，用来在它被切换后重建按钮行。 */
    private boolean lastFavoritesEnabled;

    /** 上一次建界面时「示例页签」开关的状态，用来在它被切换后重建页签行。 */
    private boolean lastShowExampleTab;

    /** 上一次建界面时「YACL 风格」开关的状态，用来在它被切换后重建页签行。 */
    private boolean lastYaclStyle;

    /** YACL 风格下页签行已横向滚动的像素。 */
    private int tabScrollOffset;

    /** YACL 风格下页签行最多能滚多少像素（0 = 不需要滚动）。 */
    private int maxTabScroll;

    /** 当前帧的 partialTick：YACL 背景要传给全景渲染。 */
    private float lastPartialTick;

    /** 上一次建页签时最后一行末尾的落点，用来把「只看收藏」按钮接在后面。 */
    private int nextTabX = TAB_START_X;
    private int nextTabY = TAB_Y;

    private ConfigGuiTab selectedTab;

    public XTweakConfigGui()
    {
        super(10, 50, Reference.MOD_ID, null, "X-Tweak 配置");
        this.selectedTab = clampTab(lastTab);
    }

    /** 「使用 YACL 风格界面」当前是否开启。 */
    private static boolean isYaclStyle()
    {
        return XTweakConfigs.Features.YACL_STYLE.getBooleanValue();
    }

    /**
     * 当前应显示的页签列表。
     *
     * <p>「示例」页默认隐藏（调试页的 {@code showExampleTab} 打开后才显示）。</p>
     */
    private static List<ConfigGuiTab> visibleTabs()
    {
        boolean showExampleTab = XTweakConfigs.Features.SHOW_EXAMPLE_TAB.getBooleanValue();
        List<ConfigGuiTab> tabs = new ArrayList<>(ConfigGuiTab.values().length);

        for (ConfigGuiTab tab : ConfigGuiTab.values())
        {
            if (tab == ConfigGuiTab.INSTANCE && showExampleTab == false)
            {
                continue;
            }

            tabs.add(tab);
        }

        return tabs;
    }

    /** 若当前页签已被隐藏（示例页被关掉），回落到一个可见页签。 */
    private static ConfigGuiTab clampTab(ConfigGuiTab tab)
    {
        if (tab == ConfigGuiTab.INSTANCE
                && XTweakConfigs.Features.SHOW_EXAMPLE_TAB.getBooleanValue() == false)
        {
            return ConfigGuiTab.AUTO;
        }

        return tab;
    }

    @Override
    protected int getBrowserHeight()
    {
        if (isYaclStyle())
        {
            // YACL 风格只有一行页签，列表起点固定 50；高度沿用 malilib 默认值。
            return Math.max(40, this.height - 80);
        }

        // 列表高度必须扣掉「页签折行后多出来的那几行」。
        //
        // malilib 默认是 `this.height - 80`（页签恒定一行时的值）。页签一旦折成
        // 两三行，列表还按老高度算就会把最后几行推到窗口外面去 —— 表现为
        // 「滚到底还有内容，但看不见」。这里按实测的页签区高度做差值：
        // 页签每多占一行，列表就少一行的高度。
        int extra = tabRowsHeight - TAB_HEIGHT;

        return Math.max(40, this.height - 80 - Math.max(0, extra));
    }

    @Override
    public void initGui()
    {
        // malilib 右上角的模组切换器会复用最早创建的那个界面实例，
        // 必须在 super.initGui() 之前同步成“上次使用的页签”（super 里就会用 getConfigs() 建列表）。
        this.selectedTab = clampTab(lastTab);
        this.lastShowExampleTab = XTweakConfigs.Features.SHOW_EXAMPLE_TAB.getBooleanValue();

        boolean yaclStyle = isYaclStyle();
        this.lastYaclStyle = yaclStyle;
        this.tabScrollOffset = 0;
        this.maxTabScroll = 0;

        // 再往前一步：先定好配置列表的起点。
        // - 经典样式：按「页签折行后占几行」整体下移，否则第一行配置会被第二行页签压住
        //   （super.initGui() 里就会用列表位置建列表）。
        // - YACL 风格：页签恒定单行，列表固定在 50，页签多了靠横向滚动。
        this.setListPosition(this.getListX(), yaclStyle
                ? YACL_LIST_Y
                : TAB_Y + this.computeTabRowsHeight() + TAB_LIST_GAP);

        super.initGui();

        this.buildTabButtons();

        // 「只看收藏」过滤开关：接在最后一个页签按钮后面；放不下就另起一行。
        // 收藏夹总开关关闭时整个按钮不创建，界面与本功能加入前相同。
        this.favoritesFilterButton = null;
        this.lastFavoritesEnabled = ConfigFavorites.isEnabled();

        if (this.lastFavoritesEnabled)
        {
            String label = StringUtils.translate(ConfigFavorites.isOnlyFavorites()
                    ? ConfigFavorites.FILTER_ALL
                    : ConfigFavorites.FILTER_ONLY);
            int filterX;
            int filterY;

            if (yaclStyle)
            {
                // 具体位置由 layoutYaclTabs() 统一排（它负责横向滚动与夹取）
                filterX = 0;
                filterY = TAB_Y;
            }
            else
            {
                YaclStyleTabButton probe = new YaclStyleTabButton(0, 0, -1, TAB_HEIGHT, label);
                int available = this.getTabAvailableWidth();
                filterX = this.nextTabX;
                filterY = this.nextTabY;

                if (filterX + FILTER_BUTTON_GAP + probe.getWidth() > available)
                {
                    filterX = TAB_START_X;
                    filterY += TAB_HEIGHT + TAB_SPACING;
                }
                else
                {
                    filterX += FILTER_BUTTON_GAP;
                }
            }

            YaclStyleTabButton filterButton = new YaclStyleTabButton(filterX, filterY, -1, TAB_HEIGHT, label);
            this.addButton(filterButton, (btn, mouseButton) -> this.toggleFavoritesFilter());
            this.favoritesFilterButton = filterButton;
        }

        if (yaclStyle)
        {
            this.layoutYaclTabs();
        }
    }

    /** 页签行与配置列表之间的空隙。 */
    private static final int TAB_LIST_GAP = 2;

    /**
     * 建页签按钮，自动折行。
     *
     * <p>折行位置按<b>实际文字宽度</b>算（{@code ButtonGeneric} 传 {@code -1} 会按
     * 文字宽自适应，见 malilib {@code ButtonBase} 的构造），所以中文/英文页签名
     * 都能正确排布 —— 中文名比英文长，固定宽度会溢出或者留大片空白。</p>
     */
    private void buildTabButtons()
    {
        this.tabButtons.clear();

        if (isYaclStyle())
        {
            // YACL 风格：所有页签排成一行，超出可用宽度时靠滚轮横向滚动。
            // 位置先给 0，initGui() 末尾由 layoutYaclTabs() 统一排。
            int totalWidth = -TAB_SPACING;

            for (ConfigGuiTab tab : visibleTabs())
            {
                YaclStyleTabButton probe = new YaclStyleTabButton(0, 0, -1, TAB_HEIGHT, tab.getDisplayName());
                int width = probe.getWidth();

                YaclStyleTabButton button = new YaclStyleTabButton(0, 0, width, TAB_HEIGHT, tab.getDisplayName());
                button.setSelected(this.selectedTab == tab);
                this.addButton(button, (btn, mouseButton) -> this.selectTab(tab));

                this.tabButtons.add(button);
                totalWidth += width + TAB_SPACING;
            }

            this.nextTabX = TAB_START_X + Math.max(0, totalWidth);
            this.nextTabY = TAB_Y;

            return;
        }

        int available = this.getTabAvailableWidth();
        int x = TAB_START_X;
        int y = TAB_Y;

        for (ConfigGuiTab tab : visibleTabs())
        {
            // 先量宽度：传 -1 的按钮会自己按文字宽调整
            YaclStyleTabButton probe = new YaclStyleTabButton(0, 0, -1, TAB_HEIGHT, tab.getDisplayName());
            int width = probe.getWidth();

            if (x > TAB_START_X && x + width > available)
            {
                x = TAB_START_X;
                y += TAB_HEIGHT + TAB_SPACING;
            }

            YaclStyleTabButton button = new YaclStyleTabButton(x, y, width, TAB_HEIGHT, tab.getDisplayName());
            button.setSelected(this.selectedTab == tab);
            button.setEnabled(this.selectedTab != tab);
            this.addButton(button, (btn, mouseButton) -> this.selectTab(tab));

            this.tabButtons.add(button);
            x += width + TAB_SPACING;
        }

        this.nextTabX = x;
        this.nextTabY = y;
    }

    /** 页签行可用的最大 x 坐标（不含）。 */
    private int getTabAvailableWidth()
    {
        return Math.max(TAB_START_X + TAB_WIDTH,
                this.width * TAB_MAX_WIDTH_RATIO / 100 - TAB_RIGHT_MARGIN);
    }

    /**
     * 页签折行后占了多少像素高 —— 用实测的按钮宽度算，而不是再复制一遍折行逻辑。
     *
     * <p>必须用实测：中英文页签名宽度不同，估算会让列表和页签重叠或留出多余的空白。</p>
     */
    private int computeTabRowsHeight()
    {
        if (isYaclStyle())
        {
            // 单行固定高度；滚动条不占额外行。
            tabRowsHeight = TAB_HEIGHT;
            return TAB_HEIGHT;
        }

        int available = this.getTabAvailableWidth();
        int x = TAB_START_X;
        int rows = 1;

        for (ConfigGuiTab tab : visibleTabs())
        {
            YaclStyleTabButton probe = new YaclStyleTabButton(0, 0, -1, TAB_HEIGHT, tab.getDisplayName());
            int width = probe.getWidth();

            if (x > TAB_START_X && x + width > available)
            {
                x = TAB_START_X;
                rows++;
            }

            x += width + TAB_SPACING;
        }

        // 「只看收藏」按钮也要占位：它接在最后一行末尾，放不下时同样另起一行
        if (ConfigFavorites.isEnabled())
        {
            String label = StringUtils.translate(ConfigFavorites.isOnlyFavorites()
                    ? ConfigFavorites.FILTER_ALL
                    : ConfigFavorites.FILTER_ONLY);
            YaclStyleTabButton probe = new YaclStyleTabButton(0, 0, -1, TAB_HEIGHT, label);

            if (x + FILTER_BUTTON_GAP + probe.getWidth() > available)
            {
                rows++;
            }
        }

        tabRowsHeight = rows * TAB_HEIGHT + (rows - 1) * TAB_SPACING;

        // 极端分辨率保护：页签区最多占窗口高度的四成，剩下的必须留给配置列表。
        //
        // 触发条件是「窗口逻辑分辨率本身很小」——例如 854x480 的窗口配 GUI 缩放 4，
        // 逻辑尺寸只有 214x120，十个页签无论怎么排都放不下。
        // 这种情况下宁可让页签区被裁掉一部分（用户还能缩小 GUI 缩放），
        // 也不能把配置列表挤成一条看不见内容的细缝。
        int maxTabHeight = Math.max(TAB_HEIGHT, this.height * 40 / 100);

        tabRowsHeight = Math.min(tabRowsHeight, maxTabHeight);

        return tabRowsHeight;
    }

    /** 切换「只看收藏」：立即改内部状态、立即写盘，并重建列表（置顶规则不变）。 */
    private void toggleFavoritesFilter()
    {
        boolean onlyFavorites = ConfigFavorites.isOnlyFavorites() == false;

        ConfigFavorites.setOnlyFavorites(onlyFavorites);

        if (this.favoritesFilterButton != null)
        {
            String label = StringUtils.translate(onlyFavorites
                    ? ConfigFavorites.FILTER_ALL
                    : ConfigFavorites.FILTER_ONLY);

            this.favoritesFilterButton.setDisplayString(label);
            // 两种文案宽度不同（英文尤其明显）：跟着重算宽度，否则会截字。
            this.favoritesFilterButton.setWidth(this.favoritesFilterButton.getStringWidth(label) + 10);

            if (isYaclStyle())
            {
                this.layoutYaclTabs();
            }
        }

        if (this.getListWidget() != null)
        {
            this.getListWidget().refreshEntries();
        }
    }

    @Override
    protected WidgetListConfigOptions createListWidget(int listX, int listY)
    {
        // 列表控件换成支持「行内展开列表配置」的版本：只影响每行用哪个行控件，
        // 搜索栏 / 滚动 / 收藏夹重排 / 结构指纹刷新全部沿用父类。
        return new XTweakListWidgetListConfigOptions(listX, listY, this.getBrowserWidth(), this.getBrowserHeight(),
                this.getConfigWidth(), 0f, this.useKeybindSearch(), this);
    }

    private void selectTab(ConfigGuiTab tab)
    {
        if (this.selectedTab == tab)
        {
            return;
        }

        this.selectedTab = tab;
        lastTab = tab;

        // 选中的页签按钮是 disabled 的，切换时必须重新启用上一个页签，否则点不回去
        this.updateTabButtons();

        if (this.getListWidget() != null)
        {
            this.getListWidget().refreshEntries();
        }
    }

    private void updateTabButtons()
    {
        List<ConfigGuiTab> tabs = visibleTabs();
        boolean yaclStyle = isYaclStyle();

        for (int i = 0; i < tabs.size() && i < this.tabButtons.size(); ++i)
        {
            YaclStyleTabButton button = this.tabButtons.get(i);
            boolean selected = this.selectedTab == tabs.get(i);

            button.setSelected(selected);
            // 经典样式沿用「选中页签禁用」的老做法；YACL 样式要保留正常文字颜色，
            // 选中页签由贴图区分，点击同一个页签时 selectTab() 会直接返回。
            button.setEnabled(yaclStyle || selected == false);
        }
    }

    // ==================================================================
    // YACL 风格：背景、页签行滚动与点击
    // ==================================================================

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick)
    {
        // 全景背景需要 partialTick，而 drawScreenBackground() 的签名里没有，
        // 所以在这里记一份再交给 super。
        this.lastPartialTick = partialTick;
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    /**
     * YACL 风格背景：全景（标题界面）/ 模糊（游戏内）+ 原版菜单底纹，
     * 再在列表上下各画一条原版分隔线。
     *
     * <p>刻意<b>不</b>调用 malilib 的默认实现 —— 它会在整屏盖一层暗色矩形，
     * 那样就和 YACL 的通透背景完全不是一个观感了。</p>
     */
    @Override
    protected void drawScreenBackground(GuiContext context, int mouseX, int mouseY)
    {
        if (isYaclStyle() == false)
        {
            super.drawScreenBackground(context, mouseX, mouseY);
            return;
        }

        if (this.minecraft.level == null)
        {
            this.renderPanorama(context, this.lastPartialTick);
        }

        this.renderBlurredBackground(context);
        this.renderMenuBackground(context);

        // 页签底边接在 header 分隔线上；列表底部再画一条 footer 分隔线。
        int listY = this.getListY();
        context.blit(RenderPipelines.GUI_TEXTURED, Screen.HEADER_SEPARATOR,
                0, listY - 6, 0.0F, 0.0F, this.width, 2, 32, 2);
        context.blit(RenderPipelines.GUI_TEXTURED, Screen.FOOTER_SEPARATOR,
                0, listY + this.getBrowserHeight(), 0.0F, 0.0F, this.width, 2, 32, 2);
    }

    /** YACL 风格下标题上移，避免和页签贴图重叠。 */
    @Override
    protected void drawTitle(GuiContext context, int mouseX, int mouseY, float partialTick)
    {
        if (isYaclStyle() == false)
        {
            super.drawTitle(context, mouseX, mouseY, partialTick);
            return;
        }

        this.drawString(context, this.getTitleString(), 10, 8, 0xFFFFFFFF);
    }

    /**
     * 只画页签行，并把它裁剪到可用宽度内 —— 否则横向滚出屏幕的页签
     * 会画到右上角模组切换器下面。
     *
     * <p>本界面只往按钮表里加页签与「只看收藏」，没有别的按钮，
     * 所以整体裁剪不会误伤其它控件（模组切换器是 widget，不走这里）。</p>
     */
    @Override
    protected void drawButtons(GuiContext context, int mouseX, int mouseY, float partialTick)
    {
        if (isYaclStyle() == false)
        {
            super.drawButtons(context, mouseX, mouseY, partialTick);
            return;
        }

        context.enableScissor(0, YACL_TAB_HIT_TOP, this.getTabAvailableWidth(), YACL_TAB_HIT_BOTTOM);
        super.drawButtons(context, mouseX, mouseY, partialTick);
        context.disableScissor();
    }

    /** YACL 风格：鼠标在页签行上滚动 => 页签左右滚动，而不是滚配置列表。 */
    @Override
    public boolean onMouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount)
    {
        if (isYaclStyle() && mouseY >= YACL_TAB_HIT_TOP && mouseY <= YACL_TAB_HIT_BOTTOM)
        {
            double delta = verticalAmount != 0.0D ? verticalAmount : horizontalAmount;

            if (delta != 0.0D)
            {
                int next = this.tabScrollOffset - (int) Math.round(delta * YACL_SCROLL_STEP);
                int clamped = Math.max(0, Math.min(next, this.maxTabScroll));

                if (clamped != this.tabScrollOffset)
                {
                    this.tabScrollOffset = clamped;
                    this.layoutYaclTabs();
                }
            }

            return true;
        }

        return super.onMouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    /**
     * 挡住「已经滚出可用区域、但仍被画在裁剪区外」的页签点击。
     *
     * <p>右上角的模组切换器正好占着同一行，所以点在它上面时要放行。</p>
     */
    @Override
    public boolean onMouseClicked(MouseButtonEvent click, boolean doubleClick)
    {
        if (isYaclStyle()
                && click.y() >= YACL_TAB_HIT_TOP && click.y() <= YACL_TAB_HIT_BOTTOM
                && click.x() >= this.getTabAvailableWidth()
                && (this.modSwitchWidget == null
                        || this.modSwitchWidget.isMouseOver((int) click.x(), (int) click.y()) == false))
        {
            return true;
        }

        return super.onMouseClicked(click, doubleClick);
    }

    /**
     * 按当前滚动偏移排页签行，并夹取滚动范围。
     *
     * <p>每次都从「所有页签的宽度之和」重算，而不是在上次坐标上累加 ——
     * 这样窗口缩放、页签增减、收藏按钮出现/消失都不会把位置算歪。</p>
     */
    private void layoutYaclTabs()
    {
        int available = this.getTabAvailableWidth();
        int total = -TAB_SPACING;

        for (YaclStyleTabButton button : this.tabButtons)
        {
            total += button.getWidth() + TAB_SPACING;
        }

        if (this.favoritesFilterButton != null)
        {
            total += this.favoritesFilterButton.getWidth() + TAB_SPACING;
        }

        this.maxTabScroll = Math.max(0, TAB_START_X + total - available);
        this.tabScrollOffset = Math.max(0, Math.min(this.tabScrollOffset, this.maxTabScroll));

        int x = TAB_START_X - this.tabScrollOffset;

        for (YaclStyleTabButton button : this.tabButtons)
        {
            button.setPosition(x, TAB_Y);
            x += button.getWidth() + TAB_SPACING;
        }

        if (this.favoritesFilterButton != null)
        {
            this.favoritesFilterButton.setPosition(x + FILTER_BUTTON_GAP, TAB_Y);
        }
    }

    /**
     * 当前页签要显示的配置项。
     *
     * <p>九个功能分类由 {@link FeatureCategories#optionsOf} 从完整的
     * {@code Features.OPTIONS} 里过滤得到 —— 注意是<b>调用时</b>才去读配置表，
     * 所以不会像静态字段那样踩到「对方还没初始化完」的坑。</p>
     *
     * <p>{@code Generic.OPTIONS}（打开配置界面的热键）放在<b>调试</b>页 —— 原先只在示例页，
     * 而示例页现在默认隐藏；放到调试页后，任何情况下都能改这个热键。</p>
     */
    private List<IConfigBase> getCurrentTabOptions()
    {
        List<IConfigBase> list = new ArrayList<>();
        FeatureCategories.Category category = this.selectedTab.getCategory();

        if (category == null)
        {
            // 「示例」页（默认隐藏，调试页开关打开后才可见）
            list.addAll(XTweakConfigs.Instance.OPTIONS);
        }
        else
        {
            list.addAll(FeatureCategories.optionsOf(category, XTweakConfigs.Features.OPTIONS));

            // 「打开配置界面的热键」：原先只在示例页显示，示例页默认隐藏后放到调试页
            if (category == FeatureCategories.Category.DEBUG)
            {
                list.addAll(XTweakConfigs.Generic.OPTIONS);
            }

            // HUD 编辑界面的快捷键放在「通用」页，玩家可以自己改
            if (category == FeatureCategories.Category.GENERAL)
            {
                list.addAll(XTweakConfigs.HudEditing.OPTIONS);
            }
        }

        return list;
    }

    @Override
    public ImmutableList<ConfigOptionWrapper> getConfigs()
    {
        List<IConfigBase> options = this.getCurrentTabOptions();

        // 先记下「这次建出来的列表长什么样」，供 refreshListIfStructureChanged() 比对。
        // 比对用只读遍历（不改 translatedName、不改展开状态），所以不会影响下面真正的构建。
        this.lastStructure = this.computeStructureFingerprint(options);

        // 缩进按「配置树里的真实嵌套深度」算好再渲染：顶层 0，子设置 1，子项的子项 2……
        // 无论界面上展开到第几层，深度都从配置表本身得到，不依赖渲染递归的层级。
        this.depthByConfig.clear();
        this.collectDepths(options, 0);

        ImmutableList.Builder<ConfigOptionWrapper> builder = ImmutableList.builder();

        this.addOptions(builder, options, 0);

        return builder.build();
    }

    /**
     * 这一行当前是否要显示 —— 两道条件都要满足。
     *
     * <ol>
     *   <li><b>测试项目</b>（{@link TestProjects}）：尚未完成 / 已知有问题的功能，
     *       只有「调试」页的 {@code showTestProjects} 打开时才出现；</li>
     *   <li><b>条件可见性</b>（{@link ConfigVisibility}）：「只有某个档位才有意义」的子设置。</li>
     * </ol>
     *
     * <p>两处调用点（列表结构指纹、真正建行）必须走同一个判断，否则指纹会与实际
     * 行集合不一致 ⇒ 开关切了界面却不变。</p>
     */
    private static boolean isRowVisible(IConfigBase config)
    {
        return TestProjects.isVisible(config) && ConfigVisibility.isVisible(config);
    }

    /** 按配置树收集每个配置对象的嵌套深度（没展开的分组也会算到，供以后展开时使用）。 */
    private void collectDepths(Iterable<? extends IConfigBase> options, int level)
    {
        for (IConfigBase config : options)
        {
            this.depthByConfig.put(config, level);

            if (config instanceof IConfigWithSettings group)
            {
                this.collectDepths(group.getSubSettings(), level + 1);
            }
        }
    }

    private String computeStructureFingerprint()
    {
        return this.computeStructureFingerprint(this.getCurrentTabOptions());
    }

    /**
     * 列表结构指纹（只读）：{@code 配置名|层级|是否故障|是否条件禁用|是否收藏} 逐行拼接，
     * 末尾再附上收藏夹的两个全局状态。
     *
     * <p>刻意<b>不</b>包含任何数值，这样「改数值」不会触发重建；
     * 也刻意与 {@link #addOptions} 用同一套遍历顺序（可见性 + 折叠展开），
     * 保证指纹能真实反映行集合。「只看收藏」的过滤发生在列表控件里
     * （{@code ConfigFavoritesListMixin}），所以指纹里只保留两个全局状态，
     * 不用再复制一份过滤逻辑。</p>
     */
    private String computeStructureFingerprint(List<? extends IConfigBase> options)
    {
        StringBuilder builder = new StringBuilder(512);
        this.collectStructure(options, 0, builder);

        // 收藏夹的两个全局状态也进指纹：点亮/取消 ★ 会让收藏项换位置，
        // 切换「只看收藏」会让行集合变化，两者都必须触发列表重建。
        builder.append("#favoritesEnabled=").append(ConfigFavorites.isEnabled()).append('\n');
        builder.append("#onlyFavorites=").append(ConfigFavorites.isOnlyFavorites()).append('\n');

        return builder.toString();
    }

    private void collectStructure(Iterable<? extends IConfigBase> options, int level, StringBuilder out)
    {
        for (IConfigBase config : options)
        {
            if (isRowVisible(config) == false)
            {
                continue;
            }

            boolean favorite = ConfigFavorites.isEnabled() && ConfigFavorites.isFavorite(Reference.MOD_ID, config);

            out.append(config.getName()).append('|').append(level)
               .append(FeatureGuard.isConfigFailed(config) ? "|failed" : "")
               .append(ConfigAvailability.isDisabled(config) ? "|disabled" : "")
               .append(favorite ? "|favorite" : "")
               .append('\n');

            if (config instanceof IConfigWithSettings group && group.isExpanded())
            {
                this.collectStructure(group.getSubSettings(), level + 1, out);
            }
        }
    }

    private void addOptions(ImmutableList.Builder<ConfigOptionWrapper> builder,
            Iterable<? extends IConfigBase> options, int level)
    {
        for (IConfigBase config : options)
        {
            // 条件可见性：「掉落物形式」选物理时才显示翻滚相关、选 2D 时才显示平面相关
            if (isRowVisible(config) == false)
            {
                continue;
            }

            // 「只看收藏」的过滤不在这里做：由 ConfigFavoritesListMixin 在
            // 列表控件里按「父项 + 子设置」整块过滤（父项被收藏时子设置跟着留下）。
            // 这样同一个机制对其它模组的配置页面也生效。
            // 缩进查「配置树深度表」：三级（子项的子项）会拿到 depth=2 ⇒ 8 空格，不会与二级混在一起。
            Integer depth = this.depthByConfig.get(config);
            ConfigIndent.applyIndent(config, depth == null ? level : depth);
            builder.add(new ConfigOptionWrapper(config));

            if (config instanceof IConfigWithSettings group && group.isExpanded())
            {
                this.addOptions(builder, group.getSubSettings(), level + 1);
            }
        }
    }
}
