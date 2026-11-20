package ink.xiuming.xtweak.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public interface HudElement
{
    String getId();

    String getNameKey();

    HudLayout getLayout();

    void setLayout(HudLayout layout);

    HudLayout createDefaultLayout();

    HudSize measure(Minecraft minecraft);

    void render(GuiGraphics graphics, Minecraft minecraft, int width, int height, boolean editing);

    default boolean isVisible()
    {
        return true;
    }

    default boolean isEditable()
    {
        return true;
    }
}
