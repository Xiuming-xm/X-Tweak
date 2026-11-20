package ink.xiuming.xtweak.config;

import net.minecraft.client.Minecraft;

/**
 * 隐藏的开发者模式：在配置界面左上角 "X-Tweak" 标题上连续左键 5 次开启/关闭。
 *
 * <p>开启后才显示「显示与调试」里的开发者测试项（如崩溃测试、污染插件注册的配置组）。
 * 开关本身也是一个隐藏配置项，会被持久化。</p>
 */
public final class DeveloperMode
{
    private static final int REQUIRED_CLICKS = 5;
    private static final long CLICK_WINDOW_MS = 700L;
    private static final int TITLE_WIDTH = 300;
    private static final int TITLE_HEIGHT = 40;

    private static int clicks;
    private static long lastClickMs;

    private DeveloperMode()
    {
    }

    public static boolean isEnabled()
    {
        return PersonalConfig.DEVELOPER_MODE.getBooleanValue();
    }

    public static void setEnabled(boolean enabled)
    {
        PersonalConfig.DEVELOPER_MODE.setBooleanValue(enabled);

        try
        {
            XTweakConfigHandler.saveNow();
        }
        catch (Throwable ignored)
        {
        }

        // 不刷聊天栏，直接重建已打开的配置界面，让隐藏分组立刻出现/消失。
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.screen instanceof ink.xiuming.xtweak.gui.XTweakConfigGui gui)
        {
            gui.initGui();
        }
    }

    /**
     * 配置界面标题区域的点击计数。
     *
     * @return true 表示这次点击应该被吞掉（刚触发开关切换）
     */
    public static boolean onTitleClick(Object screen, int mouseX, int mouseY, int button)
    {
        if (!(screen instanceof fi.dy.masa.malilib.gui.GuiConfigsBase))
        {
            return false;
        }

        // 只认左键、且必须点在左上角标题区域；点别处或超时都清零。
        if (button != 0 || mouseX < 0 || mouseY < 0 || mouseX > TITLE_WIDTH || mouseY > TITLE_HEIGHT)
        {
            clicks = 0;
            return false;
        }

        long now = System.currentTimeMillis();
        clicks = (now - lastClickMs <= CLICK_WINDOW_MS) ? clicks + 1 : 1;
        lastClickMs = now;

        if (clicks >= REQUIRED_CLICKS)
        {
            clicks = 0;
            setEnabled(!isEnabled());
            return true;
        }

        return false;
    }

    /**
     * 把这些配置项登记为「仅在隐藏开发者模式可见」。
     *
     * <p>只做 {@link ink.xiuming.xtweak.options.ConfigVisibility} 注册，不碰 Minecraft/PersonalConfig
     * 的静态初始化；条件在界面构建时才求值，所以开关开发者模式后 {@link #setEnabled(boolean)}
     * 里的 {@code initGui()} 能立刻生效。</p>
     */
    public static void hideUnlessEnabled(fi.dy.masa.malilib.config.IConfigBase... configs)
    {
        if (configs == null)
        {
            return;
        }

        for (fi.dy.masa.malilib.config.IConfigBase config : configs)
        {
            if (config == null)
            {
                continue;
            }

            ink.xiuming.xtweak.options.ConfigVisibility.register(config, DeveloperMode::isEnabled);
        }
    }
}
