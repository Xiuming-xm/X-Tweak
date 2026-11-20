package ink.xiuming.xtweak.feature.fix;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.fix.KeyMappingClickCountAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

public final class GuiUseFix
{
    private GuiUseFix()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.GUI_USE_FIX.getBooleanValue();
    }

    public static boolean shouldClearQueuedUse()
    {
        return isEnabled() && PersonalConfig.GuiUseFix.CLEAR_QUEUED.getBooleanValue();
    }

    public static boolean shouldReleaseUsing()
    {
        return isEnabled() && PersonalConfig.GuiUseFix.RELEASE_USING.getBooleanValue();
    }

    public static boolean isAffectedScreen(Screen screen)
    {
        if (screen == null)
        {
            return false;
        }

        return screen instanceof AbstractContainerScreen<?> || screen instanceof PauseScreen;
    }

    public static void clearQueuedUse(Minecraft minecraft)
    {
        if (minecraft == null || minecraft.options == null)
        {
            return;
        }

        if (minecraft.options.keyUse instanceof KeyMappingClickCountAccessor accessor)
        {
            accessor.xtweak$setClickCount(0);
        }
    }

    public static void releaseUsing(Minecraft minecraft)
    {
        if (minecraft == null || minecraft.player == null)
        {
            return;
        }

        if (minecraft.player.isUsingItem())
        {
            minecraft.player.releaseUsingItem();
        }
    }
}