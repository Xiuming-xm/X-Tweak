package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.screens.Screen;

public final class ButtonFix
{
    private ButtonFix()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.BUTTON_FIX.getBooleanValue();
    }

    public static void clearFocusIfFocusedIs(Class<?> widgetType)
    {
        if (isEnabled() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Screen screen = minecraft.screen;

        if (screen == null)
        {
            return;
        }

        ComponentPath path = screen.getCurrentFocusPath();

        if (path == null)
        {
            return;
        }

        while (path instanceof ComponentPath.Path parent)
        {
            path = parent.childPath();

            if (path == null)
            {
                return;
            }
        }

        if (widgetType.isInstance(path.component()))
        {
            path.applyFocus(false);
        }
    }
}

