package ink.xiuming.xtweak.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix3x2fStack;

/**
 * 把「元素内容」按 {@link HudLayout} 画到屏幕上。
 *
 * <p>游戏内 HUD 和编辑界面预览都走这里，保证两边像素级一致。</p>
 */
public final class HudRenderer
{
    private HudRenderer()
    {
    }

    /**
     * 按元素自己的布局画。
     */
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

    /**
     * 在指定矩形里画（编辑界面用，尺寸/缩放已经算好）。
     */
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
