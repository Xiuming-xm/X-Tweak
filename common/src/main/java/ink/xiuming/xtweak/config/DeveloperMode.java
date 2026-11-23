package ink.xiuming.xtweak.config;

import net.minecraft.client.Minecraft;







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

        
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.screen instanceof ink.xiuming.xtweak.gui.XTweakConfigGui gui)
        {
            gui.initGui();
        }
    }

    




    public static boolean onTitleClick(Object screen, int mouseX, int mouseY, int button)
    {
        if (!(screen instanceof fi.dy.masa.malilib.gui.GuiConfigsBase))
        {
            return false;
        }

        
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
