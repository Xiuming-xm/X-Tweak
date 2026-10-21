package ink.xiuming.xtweak.gui;

/**
 * 「这个配置行是不是某个分组的子设置」的查询接口 —— 由
 * {@code ConfigFavoritesListMixin}（mixin 到 malilib 的
 * {@code WidgetListConfigOptions}）实现。
 *
 * <p>★ 收藏按钮只在<b>顶层</b>配置行上出现，所以
 * {@code ConfigFavoritesOptionMixin} 需要一个途径问到「当前列表里哪些名字是子设置」。
 * 列表控件在每次重建条目之前已经把子设置名集合算好了（见
 * {@code ConfigFavoritesListMixin#xtweak$arrangeFavorites}），这里只是把它暴露出来。</p>
 *
 * <p>方法名带 {@code xtweak$} 前缀，避免与任何模组的同名方法冲突（Mixin 的惯例）。</p>
 */
public interface IFavoritesList
{
    /** @return 该配置名是否是当前列表里某个分组（递归）的子设置 */
    boolean xtweak$isChild(String configName);
}
