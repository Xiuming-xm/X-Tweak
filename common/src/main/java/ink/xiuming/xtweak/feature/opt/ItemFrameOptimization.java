package ink.xiuming.xtweak.feature.opt;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class ItemFrameOptimization
{
    private ItemFrameOptimization()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ITEM_FRAME_OPTIMIZATION.getBooleanValue();
    }

    public static boolean hidesMapItems()
    {
        return isEnabled() && mode() != ConfigEnums.ItemFrameRenderMode.KEEP_VISIBLE;
    }

    public static boolean hidesAllItems()
    {
        return isEnabled() && mode() == ConfigEnums.ItemFrameRenderMode.ALL_ITEMS;
    }

    public static boolean hidesFireAnimation()
    {
        return isEnabled() && PersonalConfig.ItemFrameOptimization.HIDE_FIRE.getBooleanValue();
    }

    public static boolean stateTextureMissing(net.minecraft.client.renderer.state.MapRenderState state)
    {
        if (state == null)
        {
            return true;
        }

        try
        {
            return state.texture == null;
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return false;
        }
    }

    private static ConfigEnums.ItemFrameRenderMode mode()
    {
        Object value = PersonalConfig.ItemFrameOptimization.MODE.getOptionListValue();

        return value instanceof ConfigEnums.ItemFrameRenderMode mode
                ? mode
                : ConfigEnums.ItemFrameRenderMode.KEEP_VISIBLE;
    }
}
