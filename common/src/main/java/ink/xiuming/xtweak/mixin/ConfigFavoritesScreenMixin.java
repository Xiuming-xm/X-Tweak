package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.GuiListBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;
import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.gui.IFavoritesList;
import ink.xiuming.xtweak.gui.IFavoritesScreen;
import ink.xiuming.xtweak.gui.XTweakConfigGui;
import ink.xiuming.xtweak.options.ConfigFavorites;

/**
 * 配置项收藏夹 —— <b>界面侧</b>（对<b>所有</b> malilib 配置页面生效）。
 *
 * <p><b>目标类身份（javap 实测，malilib 0.27.20）</b>：{@code GuiConfigsBase} 是
 * {@code abstract class}，{@code extends GuiListBase<ConfigOptionWrapper, WidgetConfigOption,
 * WidgetListConfigOptions>}，所以本 mixin 写成 {@code abstract class}（并声明同样的
 * 泛型父类，只为编译期能访问 {@code getListWidget()} 等 protected 成员）。
 * 目标在 malilib 里 ⇒ <b>必须 {@code remap = false}</b>。</p>
 *
 * <h2>注入点</h2>
 * <pre>
 * public void initGui();   // 0: invokespecial GuiListBase.initGui:()V
 *                          // 4: invokevirtual buildConfigSwitcher:()V
 *                          // 8: return      ← TAIL 时列表控件已经建好
 * </pre>
 *
 * <p>TAIL 处给「其它模组」的配置页右上角加一个「只看收藏 / 显示全部」按钮
 * （对应常见的 filterSwitch）。X-Tweak 自己的页面在页签行已经有一个同样的按钮，
 * 这里用 {@code instanceof XTweakConfigGui} 跳过，避免出现两个。</p>
 *
 * <p>关闭 {@code configFavorites} 时 TAIL 注入直接 return：<b>一个控件都不加</b>，
 * 其它模组的页面与安装本模组前相同。</p>
 *
 * <p>另外实现 {@link IFavoritesScreen}：把「子设置判定」转给当前列表控件
 * （列表侧见 {@code ConfigFavoritesListMixin}），并提供「重建列表」的入口
 * 给 {@code ConfigFavorites} 的客户端 tick 回调。</p>
 */
@Mixin(value = GuiConfigsBase.class, remap = false)
public abstract class ConfigFavoritesScreenMixin
        extends GuiListBase<GuiConfigsBase.ConfigOptionWrapper, WidgetConfigOption, WidgetListConfigOptions>
        implements IFavoritesScreen
{
    /** 其它模组配置页上的「只看收藏 / 显示全部」按钮（关闭总开关时为 null）。 */
    @Unique
    private ButtonGeneric xtweak$favoritesFilterButton;

    protected ConfigFavoritesScreenMixin(int listX, int listY)
    {
        super(listX, listY);
    }

    @Inject(method = "initGui()V", at = @At("TAIL"), require = 0)
    private void xtweak$addFavoritesFilterButton(CallbackInfo ci)
    {
        if (ConfigFavorites.isEnabled() == false)
        {
            return;
        }

        // 本模组自己的页面在页签行已有过滤按钮，不重复添加
        //（mixin 里 this 的静态类型与本模组 GUI 无继承关系，先转 Object 再判断）
        if (((Object) this) instanceof XTweakConfigGui)
        {
            return;
        }

        String label = StringUtils.translate(ConfigFavorites.isOnlyFavorites()
                ? ConfigFavorites.FILTER_ALL
                : ConfigFavorites.FILTER_ONLY);

        // 位置：右上角、malilib 模组切换下拉框（y=6..24）下方一行，不与其重叠
        int buttonWidth = this.getStringWidth(label) + 10;
        ButtonGeneric button = new ButtonGeneric(this.width - 6 - buttonWidth, 26, buttonWidth, 18, label);

        this.addButton(button, (btn, mouseButton) -> this.xtweak$toggleFavoritesFilter());
        this.xtweak$favoritesFilterButton = button;
    }

    @Unique
    private void xtweak$toggleFavoritesFilter()
    {
        boolean onlyFavorites = ConfigFavorites.isOnlyFavorites() == false;

        ConfigFavorites.setOnlyFavorites(onlyFavorites);

        ButtonGeneric button = this.xtweak$favoritesFilterButton;

        if (button != null)
        {
            button.setDisplayString(StringUtils.translate(onlyFavorites
                    ? ConfigFavorites.FILTER_ALL
                    : ConfigFavorites.FILTER_ONLY));
        }

        // 过滤状态改变了行集合，立即重建（这里是按钮回调，不是列表行回调，重建是安全的）
        WidgetListConfigOptions list = this.getListWidget();

        if (list != null)
        {
            list.refreshEntries();
        }
    }

    @Override
    public boolean xtweak$isChildConfig(String configName)
    {
        if (configName == null || configName.isEmpty())
        {
            return false;
        }

        WidgetListConfigOptions list = this.getListWidget();

        return list instanceof IFavoritesList favoritesList && favoritesList.xtweak$isChild(configName);
    }

    @Override
    public void xtweak$refreshFavoritesList()
    {
        // X-Tweak 自己的页面用「结构指纹」刷新（见 XTweakConfigGui），这里不重复重建
        if (((Object) this) instanceof XTweakConfigGui)
        {
            return;
        }

        WidgetListConfigOptions list = this.getListWidget();

        if (list != null)
        {
            list.refreshEntries();
        }
    }
}
