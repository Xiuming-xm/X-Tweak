package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.config.FeatureCategories;

/**
 * 配置界面的页签（分类）。
 *
 * <p>新增分类时<b>两处都要改</b>（这是本类最容易漏的地方，2026-10-20 踩过一次）：</p>
 * <ol>
 *   <li>在 {@link FeatureCategories.Category} 里加枚举项；</li>
 *   <li>在 {@link FeatureCategories} 里登记它的成员 id；</li>
 *   <li><b>并且在这里加一个 {@code ConfigGuiTab} 项</b> —— 界面上的页签由本枚举决定，
 *       只改前两处的话分类数据是存在的，但<b>页签根本不会显示</b>，
 *       表现为「功能加了却找不到」（经验库 {@code cfg-04} 的同类问题）。</li>
 * </ol>
 *
 * <p>本枚举只是 {@link FeatureCategories.Category} 的界面外壳 ——
 * 「有哪些分类、每个分类装哪些功能」全部由 {@link FeatureCategories} 回答，
 * 这里只负责「显示名」和「示例页」这个特例。这样分类名单只有一份，不会走样。</p>
 *
 * <p>「示例」页签不是功能分类，它展示各种控件类型，恒定排在最后。</p>
 */
public enum ConfigGuiTab
{
    /**
     * 通用页（2026-10-21 新增）。
     *
     * <p>放「不属于任何单个功能、多个功能共用」的项 —— 目前只有「高亮方式」
     * （范围填充 / 容器填充 / 活塞破坏 / 睡眠怪物这四类高亮框的颜色、粗细、
     * 是否穿透渲染、是否渲染面）。排在最前。</p>
     */
    /**
     * <b>全部</b>（2026-10-23 新增）—— 聚合页：所有一级功能按其它分类的原顺序排列，方便搜索。
     * 声明在最前面 ⇒ 页签排第一个。
     */
    ALL(FeatureCategories.Category.ALL),
    GENERAL(FeatureCategories.Category.GENERAL),
    AUTO(FeatureCategories.Category.AUTO),
    MOVEMENT(FeatureCategories.Category.MOVEMENT),
    DISPLAY(FeatureCategories.Category.DISPLAY),
    OPERATION(FeatureCategories.Category.OPERATION),
    FIX(FeatureCategories.Category.FIX),
    PERSISTENCE(FeatureCategories.Category.PERSISTENCE),
    SPECIAL(FeatureCategories.Category.SPECIAL),
    SECURITY(FeatureCategories.Category.SECURITY),
    PERFORMANCE(FeatureCategories.Category.PERFORMANCE),
    /**
     * 调试页（2026-10-20 新增）。
     *
     * <p>只放「不改变游戏行为、纯观测」的项（显示挖掘耗时、日志等级）。
     * 排在「性能」之后、「示例」之前。</p>
     */
    DEBUG(FeatureCategories.Category.DEBUG),
    /** 示例页：不是功能分类。 */
    INSTANCE(null);

    /** 对应的功能分类；「示例」页为 null。 */
    private final FeatureCategories.Category category;

    ConfigGuiTab(FeatureCategories.Category category)
    {
        this.category = category;
    }

    /** 对应的功能分类；「示例」页返回 null。 */
    public FeatureCategories.Category getCategory()
    {
        return this.category;
    }

    /** 是否是正式的「功能分类」页签（而不是「示例」页）。 */
    public boolean isFeatureCategory()
    {
        return this.category != null;
    }

    public String getTranslationKey()
    {
        // 功能分类的键由 Category 自己给出，保证与热键分类用的同一套命名
        return this.category != null
                ? this.category.translationKey()
                : "xtweak.gui.tab.instance";
    }

    public String getDisplayName()
    {
        return StringUtils.translate(this.getTranslationKey());
    }
}
