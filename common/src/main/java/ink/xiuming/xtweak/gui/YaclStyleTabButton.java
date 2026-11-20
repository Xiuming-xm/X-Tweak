package ink.xiuming.xtweak.gui;

import ink.xiuming.xtweak.config.XTweakConfigs;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.render.GuiContext;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public class YaclStyleTabButton extends ButtonGeneric
{
    private static final WidgetSprites SPRITES = new WidgetSprites(
            Identifier.withDefaultNamespace("widget/tab_selected"),
            Identifier.withDefaultNamespace("widget/tab"),
            Identifier.withDefaultNamespace("widget/tab_selected_highlighted"),
            Identifier.withDefaultNamespace("widget/tab_highlighted"));

    private boolean selected;
    private ConfigGuiTab tab;

    public YaclStyleTabButton(int x, int y, int width, int height, String text)
    {
        super(x, y, width, height, text);
    }

    public void setTab(ConfigGuiTab tab)
    {
        this.tab = tab;
    }

    public ConfigGuiTab getTab()
    {
        return this.tab;
    }

    public void setSelected(boolean selected)
    {
        this.selected = selected;
    }

    @SuppressWarnings("unused")
    public boolean isSelected()
    {
        return this.selected;
    }

    @Override
    public void render(GuiContext context, int mouseX, int mouseY, boolean hovered)
    {
        boolean yaclStyle = XTweakConfigs.Features.YACL_STYLE.getBooleanValue();

        this.renderDefaultBackground = yaclStyle == false;
        this.textCentered = yaclStyle;

        final String tabName = this.tab == null ? null : this.tab.name();
        final double motionX = SmoothMotion.tabOffsetX(tabName);
        final double motionY = SmoothMotion.tabOffsetY(tabName);
        final boolean shifted = motionX != 0.0D || motionY != 0.0D;

        if (shifted)
        {
            final org.joml.Matrix3x2fStack pose = context.pose();
            pose.pushMatrix();
            pose.translate((float) motionX, (float) motionY);

            try
            {
                renderBody(context, mouseX, mouseY, hovered, tabName, yaclStyle);
            }
            finally
            {
                pose.popMatrix();
            }

            return;
        }

        renderBody(context, mouseX, mouseY, hovered, tabName, yaclStyle);
    }

    private void renderBody(GuiContext context, int mouseX, int mouseY, boolean hovered, String tabName, boolean yaclStyle)
    {
        if (yaclStyle && this.visible)
        {
            this.hovered = this.isMouseOver(mouseX, mouseY);

            context.blitSprite(RenderPipelines.GUI_TEXTURED,
                    SPRITES.get(this.selected, this.hovered),
                    this.getX(), this.getY() - 2, this.getWidth(), this.getHeight());
        }

        super.render(context, mouseX, mouseY, hovered);
    }
}
