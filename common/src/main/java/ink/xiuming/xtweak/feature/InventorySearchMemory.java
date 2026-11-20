package ink.xiuming.xtweak.feature;

import fi.dy.masa.malilib.config.ConfigManager;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.item.CreativeModeTab;

import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class InventorySearchMemory
{
    private static String query = "";

    private static boolean dirty = false;

    private InventorySearchMemory()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.PERSISTENT_INVENTORY_SEARCH.getBooleanValue();
    }

    public static boolean isSearchTab(CreativeModeTab tab)
    {
        return tab != null && tab.getType() == CreativeModeTab.Type.SEARCH;
    }

    public static void onKeyReleased(EditBox searchBox)
    {
        if (isEnabled() == false || searchBox == null)
        {
            return;
        }

        if (searchBox.isFocused() == false || searchBox.isVisible() == false)
        {
            return;
        }

        remember(searchBox.getValue());
    }

    public static void onScreenRemoved(EditBox searchBox)
    {
        if (isEnabled() == false)
        {
            return;
        }

        if (searchBox != null)
        {
            remember(searchBox.getValue());
        }

        flush();
    }

    public static boolean restore(EditBox searchBox)
    {
        if (isEnabled() == false || searchBox == null)
        {
            return false;
        }

        String saved = getSavedQuery();

        if (saved.isEmpty())
        {
            return false;
        }

        searchBox.setValue(saved);

        return true;
    }

    public static boolean restoreOnTabSwitch(EditBox searchBox)
    {
        if (PersonalConfig.InventorySearchMemory.RESTORE_ON_TAB_SWITCH.getBooleanValue() == false)
        {
            return false;
        }

        return restore(searchBox);
    }

    public static String getSavedQuery()
    {
        if (query.isEmpty() == false)
        {
            return query;
        }

        if (PersonalConfig.InventorySearchMemory.PERSIST_ACROSS_RESTART.getBooleanValue())
        {
            String stored = PersonalConfig.InventorySearchMemory.STORED_QUERY.getStringValue();

            return stored == null ? "" : stored;
        }

        return "";
    }

    public static void remember(String text)
    {
        String value = text == null ? "" : text;
        query = value;

        if (PersonalConfig.InventorySearchMemory.PERSIST_ACROSS_RESTART.getBooleanValue() == false)
        {
            return;
        }

        if (value.equals(PersonalConfig.InventorySearchMemory.STORED_QUERY.getStringValue()))
        {
            return;
        }

        PersonalConfig.InventorySearchMemory.STORED_QUERY.setStringValue(value);
        dirty = true;
    }

    public static void flush()
    {
        if (dirty == false)
        {
            return;
        }

        dirty = false;

        try
        {
            ConfigManager.getInstance().onConfigsChanged(Reference.MOD_ID);
        }
        catch (Exception e)
        {
            XtweakLog.error("创造栏搜索记忆", "写入配置", "把搜索词写进配置文件失败（仅影响跨重启记忆，游戏继续运行）", e);
        }
    }
}
