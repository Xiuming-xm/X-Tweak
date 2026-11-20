package ink.xiuming.xtweak.compat;

import java.util.LinkedHashMap;
import java.util.Map;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

public final class CompatMatrix
{
    public static final String VERIFIED_MIN = "1.21.11";

    public static final String VERIFIED_MAX_EXCLUSIVE = "26.0";

    public record Support(String minInclusive, String maxExclusive, String note)
    {
        public boolean matches(MinecraftVersion version)
        {
            return version.isBetween(this.minInclusive, this.maxExclusive);
        }
    }

    private static final Map<String, Support> OVERRIDES = new LinkedHashMap<>();

    private CompatMatrix()
    {
    }

    public static void declare(String featureId, String minInclusive, String maxExclusive, String note)
    {
        OVERRIDES.put(featureId, new Support(minInclusive, maxExclusive, note));
    }

    public static boolean isSupported(String featureId)
    {
        Support support = OVERRIDES.get(featureId);
        MinecraftVersion version = MinecraftVersion.current();

        if (support != null)
        {
            return support.matches(version);
        }

        if (version.isUnknown())
        {
            return false;
        }

        return version.isBetween(VERIFIED_MIN, VERIFIED_MAX_EXCLUSIVE);
    }

    public static String unsupportedReason(String featureId)
    {
        if (isSupported(featureId))
        {
            return null;
        }

        Support support = OVERRIDES.get(featureId);

        if (support != null && support.note() != null)
        {
            return support.note();
        }

        return "本版本（" + MinecraftVersion.current().raw() + "）尚未验证，已默认标记为不可用";
    }

    public static void logSummary()
    {
        try
        {
            int supported = 0;
            int unsupported = 0;
            java.util.List<String> sample = new java.util.ArrayList<>();

            for (IConfigBase config : XTweakConfigs.Features.OPTIONS)
            {
                if (config == null)
                {
                    continue;
                }

                if (isSupported(config.getName()))
                {
                    supported++;
                }
                else
                {
                    unsupported++;

                    if (sample.size() < 5)
                    {
                        sample.add(config.getName());
                    }
                }
            }

            XtweakLog.info("版本能力表", "汇总",
                    "Minecraft " + MinecraftVersion.current().raw()
                            + " | 可用 " + supported + " 项 / 不可用 " + unsupported + " 项"
                            + (unsupported == 0 ? "" : " | 例：" + String.join(", ", sample)));
        }
        catch (Throwable ignored)
        {
        }
    }
}