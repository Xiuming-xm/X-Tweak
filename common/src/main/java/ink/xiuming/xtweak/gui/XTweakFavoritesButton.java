package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.widgets.WidgetHoverInfo;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.options.ConfigFavorites;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;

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

        this.getLines().clear();
        this.setInfoLines(tooltipKey(this.favorite));

        return true;
    }

    private static String tooltipKey(boolean favorite)
    {
        return favorite ? ConfigFavorites.TOOLTIP_REMOVE : ConfigFavorites.TOOLTIP_ADD;
    }
}
