package ink.xiuming.xtweak.options;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.util.StringUtils;

import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * 配置项显示名的统一解析。
 *
 * <p>内置配置用 {@code .apply("xtweak.config")} 把名字改写成翻译键，所以默认走语言文件；
 * 但插件/热加载配置没有语言文件时，{@code getPrettyName()} 里可能就是一段直接写好的显示名。
 * 这里优先用对象自己的 prettyName / translatedName（并能识别“还是翻译键”的情况退回语言文件），
 * 避免再出现“说明是中文、名字却是英文键名”的不一致。</p>
 */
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

    /**
     * 解析“原始显示名”：只看 prettyName 与语言文件，不读 translatedName。
     *
     * <p>ConfigIndent / 需求标记会往 translatedName 里写缩进与颜色前缀，
     * 这里必须读稳定来源，否则会把上一次的缩进一起缓存下来。</p>
     */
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

    /** 返回 null 表示这个值不是可读名字、需要继续退回语言文件。 */
    private static String resolveValue(String value, ConfigBase<?> base)
    {
        if (value == null || value.isBlank() || value.equals(base.getName()))
        {
            return null;
        }

        // 翻译键先翻译；翻译不到就当成键名（继续退回语言文件），不要直接显示 "xtweak.config.xxx"。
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
