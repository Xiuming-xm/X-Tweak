package ink.xiuming.xtweak.feature;

import fi.dy.masa.malilib.config.ConfigManager;
import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public final class ModListScrollMemoryFeature
{
    public static final double NO_SCROLL_AMOUNT = -1.0;

    private static final long SAVE_INTERVAL_MS = 2000L;

    private static boolean dirty = false;
    private static long lastSaveMs = 0L;

    private ModListScrollMemoryFeature()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.MOD_LIST_MEMORY.getBooleanValue();
    }

    public static void onScrollAmountChanged(double amount)
    {
        if (isEnabled() == false || amount < 0.0 || Double.isNaN(amount))
        {
            return;
        }

        if (Math.abs(PersonalConfig.ModListScrollMemory.SCROLL_AMOUNT.getDoubleValue() - amount) < 0.5)
        {
            return;
        }

        PersonalConfig.ModListScrollMemory.SCROLL_AMOUNT.setDoubleValue(amount);
        dirty = true;
    }

    public static double getSavedScrollAmount()
    {
        if (isEnabled() == false)
        {
            return NO_SCROLL_AMOUNT;
        }

        double amount = PersonalConfig.ModListScrollMemory.SCROLL_AMOUNT.getDoubleValue();

        return amount < 0.0 || Double.isNaN(amount) ? NO_SCROLL_AMOUNT : amount;
    }

    public static void onClientTick()
    {
        if (dirty == false)
        {
            return;
        }

        long now = System.currentTimeMillis();
        Screen screen = Minecraft.getInstance().screen;

        boolean onModMenuScreen = screen != null
                && screen.getClass().getName().startsWith("com.terraformersmc.modmenu");

        if (onModMenuScreen == false || now - lastSaveMs >= SAVE_INTERVAL_MS)
        {
            flush();
        }
    }

    public static void flush()
    {
        if (dirty == false)
        {
            return;
        }

        dirty = false;
        lastSaveMs = System.currentTimeMillis();

        try
        {
            ConfigManager.getInstance().onConfigsChanged(Reference.MOD_ID);
        }
        catch (Exception e)
        {
            XtweakLog.error("模组列表滚动记忆", "写入配置", "把模组列表滚动位置写进配置文件失败（仅影响下次打开时的位置，游戏继续运行）", e);
        }
    }
}
