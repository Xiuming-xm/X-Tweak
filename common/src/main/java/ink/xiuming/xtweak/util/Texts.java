package ink.xiuming.xtweak.util;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

public final class Texts
{
    private static final String FORMAT_ERROR = "Format error: ";

    private Texts()
    {
    }

    public static String tr(String key, String fallback, Object... args)
    {
        if (args == null || args.length == 0)
        {
            return tr(key, fallback);
        }

        try
        {
            if (exists(key))
            {
                return Component.translatable(key, args).getString();
            }
        }
        catch (Throwable ignored)
        {
        }

        return String.format(fallback, args);
    }

    public static String tr(String key, String fallback)
    {
        if (key == null)
        {
            return fallback;
        }

        try
        {
            String translated = I18n.get(key);

            if (translated.equals(key))
            {
                return fallback;
            }

            if (translated.startsWith(FORMAT_ERROR))
            {
                return translated.substring(FORMAT_ERROR.length());
            }

            return translated;
        }
        catch (Throwable ignored)
        {
            return fallback;
        }
    }

    public static boolean exists(String key)
    {
        try
        {
            return key != null && I18n.exists(key);
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }
}
