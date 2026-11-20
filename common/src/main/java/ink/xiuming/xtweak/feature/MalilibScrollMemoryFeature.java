package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.List;

import fi.dy.masa.malilib.config.ConfigManager;
import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class MalilibScrollMemoryFeature
{
    public static final int NO_VALUE = -1;

    private static final int MAX_POSITIONS = 128;

    private static final char KEY_SEPARATOR = '#';

    private static final char ENTRY_SEPARATOR = '=';

    public static final char FINGERPRINT_SEPARATOR = '\u0001';

    private static Object sessionScreen;

    private static String sessionScreenClass;

    private static String sessionKey;

    private static int sessionValue = NO_VALUE;

    private static boolean restorePending;

    private static boolean dirty;

    private MalilibScrollMemoryFeature()
    {
    }

    public static boolean isEnabled()
    {
        return ink.xiuming.xtweak.config.PersonalConfig.MalilibSmoothScroll.SCROLL_MODS.getBooleanValue()
                && ink.xiuming.xtweak.config.PersonalConfig.MalilibSmoothScroll.SCROLL_MEMORY.getBooleanValue();
    }

    public static void onScreenInit(Object screen, String screenClassName)
    {
        boolean enabled = isEnabled();

        commit(sessionKey, sessionValue);

        sessionScreen = screen;
        sessionScreenClass = screenClassName;
        sessionKey = null;
        sessionValue = NO_VALUE;
        restorePending = enabled;

        if (enabled)
        {
            flush();
        }
    }

    public static void onScreenRemoved(Object screen)
    {
        if (screen != sessionScreen)
        {
            return;
        }

        commit(sessionKey, sessionValue);

        sessionScreen = null;
        sessionScreenClass = null;
        sessionKey = null;
        sessionValue = NO_VALUE;
        restorePending = false;

        flush();
    }

    public static int onListRefreshed(String fingerprint, int currentValue, int maxValue)
    {
        if (isEnabled() == false || sessionScreenClass == null)
        {
            return NO_VALUE;
        }

        String key = sessionScreenClass + KEY_SEPARATOR + fingerprint;
        boolean pageChanged = sessionKey == null || sessionKey.equals(key) == false;

        if (pageChanged)
        {
            commit(sessionKey, sessionValue);
            sessionKey = key;
        }

        if (pageChanged || restorePending)
        {
            restorePending = false;

            int saved = findPosition(key);

            if (saved >= 0)
            {
                int value = Math.max(0, Math.min(saved, Math.max(0, maxValue)));
                sessionValue = value;
                flush();

                return value;
            }
        }

        sessionValue = Math.max(0, currentValue);
        restorePending = false;

        return NO_VALUE;
    }

    public static void onListValueObserved(int value)
    {
        if (isEnabled() && sessionKey != null && value >= 0)
        {
            sessionValue = value;
        }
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
            XtweakLog.error("malilib 界面滚动记忆", "写入配置", "把 malilib 配置界面的滚动位置写进配置文件失败（仅影响下次打开时的位置，游戏继续运行）", e);
        }
    }

    private static void commit(String pageKey, int value)
    {
        if (isEnabled() == false || pageKey == null || value < 0 || sessionScreenClass == null)
        {
            return;
        }

        List<String> current = PersonalConfig.MalilibScrollMemory.SCROLL_POSITIONS.getStrings();
        List<String> updated = new ArrayList<>(current);

        putEntry(updated, pageKey, value);
        putEntry(updated, sessionScreenClass, value);

        if (updated.equals(current) == false)
        {
            if (updated.size() > MAX_POSITIONS)
            {
                updated = new ArrayList<>(updated.subList(updated.size() - MAX_POSITIONS, updated.size()));
            }

            PersonalConfig.MalilibScrollMemory.SCROLL_POSITIONS.setStrings(updated);
            PersonalConfig.MalilibScrollMemory.SCROLL_AMOUNT.setDoubleValue(value);
            dirty = true;
        }
    }

    private static void putEntry(List<String> entries, String key, int value)
    {
        String prefix = key + ENTRY_SEPARATOR;

        for (int i = 0; i < entries.size(); ++i)
        {
            String existing = entries.get(i);
            int separator = existing.lastIndexOf(ENTRY_SEPARATOR);

            if (separator <= 0 || existing.startsWith(prefix) == false)
            {
                continue;
            }

            entries.set(i, prefix + value);
            return;
        }

        entries.add(prefix + value);
    }

    private static int findPosition(String pageKey)
    {
        List<String> entries = PersonalConfig.MalilibScrollMemory.SCROLL_POSITIONS.getStrings();

        int value = findEntry(entries, pageKey);

        if (value >= 0)
        {
            return value;
        }

        value = findEntry(entries, sessionScreenClass);

        if (value >= 0)
        {
            return value;
        }

        if (entries.isEmpty())
        {
            double fallback = PersonalConfig.MalilibScrollMemory.SCROLL_AMOUNT.getDoubleValue();

            if (Double.isNaN(fallback) == false && fallback >= 0.0)
            {
                return (int) fallback;
            }
        }

        return NO_VALUE;
    }

    private static int findEntry(List<String> entries, String key)
    {
        if (key == null)
        {
            return NO_VALUE;
        }

        String prefix = key + ENTRY_SEPARATOR;

        for (String entry : entries)
        {
            int separator = entry.lastIndexOf(ENTRY_SEPARATOR);

            if (separator <= 0 || entry.startsWith(prefix) == false)
            {
                continue;
            }

            try
            {
                return Integer.parseInt(entry.substring(separator + 1).trim());
            }
            catch (NumberFormatException e)
            {
                return NO_VALUE;
            }
        }

        return NO_VALUE;
    }
}
