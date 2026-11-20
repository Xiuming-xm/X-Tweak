package ink.xiuming.xtweak.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix3x2fStack;

public final class HudRenderer
{
    private HudRenderer()
    {
    }

    public static void render(GuiGraphics graphics, HudElement element)
    {
        if (graphics == null || element == null || element.isVisible() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        HudSize size = element.measure(minecraft);

        if (size.isEmpty())
        {
            return;
        }

        HudLayout layout = element.getLayout();
        HudRect rect = layout.resolve(size, graphics.guiWidth(), graphics.guiHeight());

        renderAt(graphics, element, minecraft, size, rect, layout.getScale(), false);
    }

    public static void renderAt(GuiGraphics graphics, HudElement element,
            Minecraft minecraft, HudSize size, HudRect rect, double scale, boolean editing)
    {
        int width = (int) Math.ceil(size.width());
        int height = (int) Math.ceil(size.height());

        if (width <= 0 || height <= 0)
        {
            return;
        }

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate((float) rect.x(), (float) rect.y());
        pose.scale((float) scale, (float) scale);

        element.render(graphics, minecraft, width, height, editing);

        pose.popMatrix();
    }
}
