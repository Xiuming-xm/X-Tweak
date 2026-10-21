package ink.xiuming.xtweak.gui;

/**
 * 配置界面（{@code GuiConfigsBase} 子类）侧的收藏夹桥接接口 —— 由
 * {@code ConfigFavoritesScreenMixin} 实现。
 *
 * <p>它做两件事：</p>
 * <ul>
 *   <li>{@link #xtweak$isChildConfig(String)}：把「是不是子设置」的查询转给当前列表控件
 *       （列表侧实现 {@link IFavoritesList}），供 ★ 按钮的显示条件使用；</li>
 *   <li>{@link #xtweak$refreshFavoritesList()}：收藏状态变化后重建当前列表
 *       （由 {@code ConfigFavorites} 在客户端 tick 上调用 —— 不能在星标点击的
 *       同一调用栈里重建，否则会把正在处理点击的控件自己删掉）。</li>
 * </ul>
 *
 * <p>目标类在 malilib 里，所以实现它的 mixin 是 {@code remap = false}。</p>
 */
public interface IFavoritesScreen
{
    /** @return 该配置名是否是当前页面里某个分组的子设置（子设置行永不显示 ★） */
    boolean xtweak$isChildConfig(String configName);

    /** 重建当前配置列表（收藏变化后由客户端 tick 派发）。 */
    void xtweak$refreshFavoritesList();
}
