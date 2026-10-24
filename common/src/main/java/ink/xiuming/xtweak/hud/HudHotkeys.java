package ink.xiuming.xtweak.hud;

import java.util.List;

import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.hotkeys.KeybindMulti;

/**
 * 编辑界面专用的按键匹配。
 *
 * <p>为什么不用 malilib 的热键回调：编辑界面是一个原版 {@code Screen}，
 * 它自己就能收到 {@code keyPressed}，直接把按键和「通用」页里配置的热键比对
 * 最直接、也最可控（不会和游戏内热键抢事件，不需要注册 / 注销回调）。</p>
 */
public final class HudHotkeys
{
    private HudHotkeys()
    {
    }

    /** 热键当前是否全部按住（用于 Alt 这类「按住临时生效」的键）。 */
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

    /**
     * 本次按键是否触发了这个热键。
     *
     * <p>组合键（例如 {@code Ctrl+Z}）要求所有键同时按住，并且本次事件是其中
     * 一个键 —— 这样按住 Ctrl 不会误触发，只有按下 Z 那一刻才算。</p>
     */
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
