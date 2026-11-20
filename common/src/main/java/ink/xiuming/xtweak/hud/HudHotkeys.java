package ink.xiuming.xtweak.hud;

import java.util.List;

import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.hotkeys.KeybindMulti;

public final class HudHotkeys
{
    private HudHotkeys()
    {
    }

    public static boolean isHeld(ConfigHotkey hotkey)
    {
        if (hotkey == null)
        {
            return false;
        }

        List<Integer> keys = hotkey.getKeybind().getKeys();

        if (keys.isEmpty())
        {
            return false;
        }

        for (int key : keys)
        {
            if (KeybindMulti.isKeyDown(key) == false)
            {
                return false;
            }
        }

        return true;
    }

    public static boolean matches(ConfigHotkey hotkey, int eventKey)
    {
        if (hotkey == null)
        {
            return false;
        }

        List<Integer> keys = hotkey.getKeybind().getKeys();

        if (keys.isEmpty() || keys.contains(eventKey) == false)
        {
            return false;
        }

        return isHeld(hotkey);
    }
}
