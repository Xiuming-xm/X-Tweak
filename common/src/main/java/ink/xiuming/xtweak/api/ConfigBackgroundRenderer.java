package ink.xiuming.xtweak.api;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;










@FunctionalInterface
public interface ConfigBackgroundRenderer
{
    






    void renderConfigBackground(GuiGraphics graphics, Screen screen, int mouseX, int mouseY, float tickDelta);
}
