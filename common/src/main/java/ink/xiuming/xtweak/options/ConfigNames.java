package ink.xiuming.xtweak.options;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.util.StringUtils;

import ink.xiuming.xtweak.config.XTweakConfigs;









public final class ConfigNames
{
    private ConfigNames()
    {
    }

    public static String resolve(IConfigBase config)
    {
        if (config == null)
        {
            return "";
        }

        if (config instanceof ConfigBase<?> base)
        {
            String pretty = resolveValue(base.getPrettyName(), base);

            if (pretty != null)
            {
                return pretty;
            }

            String translated = resolveValue(base.getTranslatedName(), base);

            if (translated != null)
            {
                return translated;
            }

            return StringUtils.getTranslatedOrFallback(
                    XTweakConfigs.PREFIX + ".name." + base.getCleanName(), base.getName());
        }

        return config.getConfigGuiDisplayName();
    }

    





    public static String resolveBaseName(IConfigBase config)
    {
        if (config == null)
        {
            return "";
        }

        if (config instanceof ConfigBase<?> base)
        {
            String pretty = resolveValue(base.getPrettyName(), base);

            if (pretty != null)
            {
                return pretty;
            }

            return StringUtils.getTranslatedOrFallback(
                    XTweakConfigs.PREFIX + ".name." + base.getCleanName(), base.getName());
        }

        return config.getConfigGuiDisplayName();
    }

    
    private static String resolveValue(String value, ConfigBase<?> base)
    {
        if (value == null || value.isBlank() || value.equals(base.getName()))
        {
            return null;
        }

        
        String translated = StringUtils.getTranslatedOrFallback(value, value);

        if (translated.equals(value) && looksLikeTranslationKey(value))
        {
            return null;
        }

        if (translated.startsWith(XTweakConfigs.PREFIX + "."))
        {
            return null;
        }

        return translated;
    }

    private static boolean looksLikeTranslationKey(String value)
    {
        return value.indexOf('.') >= 0 && value.indexOf(' ') < 0;
    }
}
