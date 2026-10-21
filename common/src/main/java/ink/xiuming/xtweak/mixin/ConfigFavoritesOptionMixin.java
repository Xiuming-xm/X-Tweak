package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOptionBase;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptionsBase;
import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.gui.IFavoritesScreen;
import ink.xiuming.xtweak.gui.XTweakFavoritesButton;
import ink.xiuming.xtweak.options.ConfigFavorites;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * 配置项收藏夹 —— <b>配置行侧 ★ 按钮</b>（对<b>所有</b> malilib 配置页面生效）。
 *
 * <p><b>目标类身份（javap 实测，malilib 0.27.20）</b>：{@code WidgetConfigOption}
 * 是 {@code class}，{@code extends WidgetConfigOptionBase<ConfigOptionWrapper>}；
 * 目标在 malilib 里 ⇒ <b>必须 {@code remap = false}</b>。</p>
 *
 * <h2>注入点</h2>
 * <pre>
 * protected void addConfigOption(int x, int y, int labelWidth, int configWidth, IConfigBase config);
 * // 入口处只做 iinc 2,1（y += 1），所以 HEAD 拿到的 y 还是「行顶端」基准，
 * // 与常见的 MixinWidgetConfigOption 相同（y + 3 定位图标）。
 * // 构造器只在 wrapper.getType() == CONFIG 时才会调到本方法 ⇒ 传入的 config 必非 null。
 * </pre>
 *
 * <p>位置公式沿用的做法：
 * {@code x + labelWidth + configWidth + 25 + getStringWidth(tr("malilib.gui.button.reset.caps"))}，
 * 即 reset 按钮右侧 3px。X-Tweak 自己的行控件（{@code XTweakWidgetConfigOption}）虽然
 * 在调 {@code super} 之前把 labelWidth 加宽、configWidth 收窄，但两者之和不变，
 * 所以这里的公式照样对应。</p>
 *
 * <p><b>只在顶层配置行加 ★</b>：通过 {@link IFavoritesScreen#xtweak$isChildConfig(String)}
 * 问当前列表 —— 分组的子设置（含递归/嵌套）永远不单独显示星标、也永远不能单独收藏。</p>
 *
 * <p>关闭 {@code configFavorites} 时 HEAD 第一行直接 return：<b>一个星标都不创建</b>，
 * 其它模组的页面与安装本模组前相同。</p>
 */
@Mixin(value = WidgetConfigOption.class, remap = false)
public abstract class ConfigFavoritesOptionMixin
        extends WidgetConfigOptionBase<GuiConfigsBase.ConfigOptionWrapper>
{
    protected ConfigFavoritesOptionMixin(int x, int y, int width, int height,
            WidgetListConfigOptionsBase<?, ?> parent, GuiConfigsBase.ConfigOptionWrapper entry, int listIndex)
    {
        super(x, y, width, height, parent, entry, listIndex);
    }

    @Inject(method = "addConfigOption", at = @At("HEAD"), require = 0)
    private void xtweak$addFavoritesButton(int x, int y, int labelWidth, int configWidth,
            IConfigBase config, CallbackInfo ci)
    {
        if (ConfigFavorites.isEnabled() == false || config == null)
        {
            return;
        }

        Screen screen = Minecraft.getInstance().screen;

        if (!(screen instanceof GuiConfigsBase gui) || !(gui instanceof IFavoritesScreen favoritesScreen))
        {
            return;
        }

        String configName = config.getName();

        // 子设置行：不显示 ★（用户实测问题 #2 —— 子配置项不应能单独收藏）
        if (favoritesScreen.xtweak$isChildConfig(configName))
        {
            return;
        }

        int resetWidth = this.getStringWidth(StringUtils.translate("malilib.gui.button.reset.caps"));
        int favoriteX = x + labelWidth + configWidth + 25 + resetWidth;

        this.addWidget(new XTweakFavoritesButton(favoriteX, y + 3, gui.getModId(), config));
    }
}
