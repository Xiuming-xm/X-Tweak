package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.interfaces.IGuiIcon;
import net.minecraft.resources.Identifier;

public class XTweakIconButton extends ButtonGeneric
{
    public XTweakIconButton(int x, int y, int width, int height, IGuiIcon icon, String... hoverStrings)
    {
        super(x, y, width, height, "", icon, hoverStrings);
    }

    @Override
    protected Identifier getTexture(boolean hovered)
    {
        return super.getTexture(false);
    }
}
