package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.widgets.WidgetHoverInfo;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.options.ConfigFavorites;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;

/**
 * ★ 收藏按钮 —— 配置行右侧的一个 16x16 可点击星标（参考常见的
 * {@code 收藏按钮控件}）。
 *
 * <p>继承 {@link WidgetHoverInfo} 而不是 {@code ButtonBase}：不需要按钮底图，
 * 悬停时用一圈淡边框 + tooltip 表示可点，图标本身直接画 4 张星标变体。</p>
 *
 * <p>贴图 {@code xtweak:textures/gui/favorites.png} 是本工程自带素材
 * （作者，已获授权）：u=0 是实心星、u=16 是悬停高亮、
 * v=0 是已收藏、v=16 是未收藏，所以四种状态各取一个 16x16 切片。</p>
 *
 * <p><b>现在是全局按钮</b>：控件由 {@code ConfigFavoritesOptionMixin}
 * 在 malilib 的 {@code WidgetConfigOption#addConfigOption} HEAD 里创建，
 * 因此所有基于 malilib 的配置页面（含其它模组）都会出现 ★。
 * 构造时带上 {@code modId}（来自 {@code GuiConfigsBase#getModId()}），
 * 收藏按 {@code modId} 分桶存储 —— 不同模组的同名配置不会互相串。</p>
 *
 * <p>点击后 {@link ConfigFavorites#toggle(String, IConfigBase)} 立即写盘并广播配置变化，
 * 当前界面在下一个客户端 tick 重建（收藏块置顶 / 只看收藏时被筛掉）。</p>
 */
public class XTweakFavoritesButton extends WidgetHoverInfo
{
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(Reference.MOD_ID, "textures/gui/favorites.png");
    private static final int SIZE = 16;

    private final String modId;
    private final IConfigBase config;
    private boolean favorite;

    public XTweakFavoritesButton(int x, int y, String modId, IConfigBase config)
    {
        super(x, y, SIZE, SIZE, tooltipKey(ConfigFavorites.isFavorite(modId, config)));

        this.modId = modId;
        this.config = config;
        this.favorite = ConfigFavorites.isFavorite(modId, config);
    }

    @Override
    public void render(GuiContext ctx, int mouseX, int mouseY, boolean selected)
    {
        super.render(ctx, mouseX, mouseY, selected);

        boolean hovered = this.isMouseOver(mouseX, mouseY);
        int u = hovered ? SIZE : 0;
        int v = this.favorite ? 0 : SIZE;

        RenderUtils.drawTexturedRect(ctx, TEXTURE, this.x, this.y, u, v, SIZE, SIZE, this.zLevel);

        if (hovered)
        {
            RenderUtils.drawOutlinedBox(ctx, this.x, this.y, SIZE, SIZE, 0x20C0C0C0, -520093697);
        }
    }

    @Override
    protected boolean onMouseClickedImpl(MouseButtonEvent click, boolean doubleClick)
    {
        this.favorite = ConfigFavorites.toggle(this.modId, this.config);

        // tooltip 随状态切换：未收藏 →「收藏此项」，已收藏 →「取消收藏」
        this.getLines().clear();
        this.setInfoLines(tooltipKey(this.favorite));

        return true;
    }

    private static String tooltipKey(boolean favorite)
    {
        return favorite ? ConfigFavorites.TOOLTIP_REMOVE : ConfigFavorites.TOOLTIP_ADD;
    }
}
