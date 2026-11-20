package ink.xiuming.xtweak.feature.seedmap;

import java.util.OptionalLong;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.levelgen.WorldOptions;

import net.fabricmc.loader.api.FabricLoader;

import ink.xiuming.xtweak.feature.ConfigGate;
import ink.xiuming.xtweak.feature.XtweakLog;

public final class SeedMapFeature
{
    public static final String FEATURE_ID = "seedMap";

    public static final String LOG_TAG = "种子地图";

    public static final String REQUIRED_MOD_ID = "xaeroworldmap";

    private static final double ICON_AUTO_NEAR_SCALE = 0.5D;

    private static final double ICON_AUTO_MIN = 0.55D;

    private SeedMapFeature()
    {
    }


    public static boolean isAvailable()
    {
        return NativeSeedMap.isSupportedPlatform() && hasRequiredMod();
    }

    /** 前置模组是否已安装（插件自带判定，不再依赖主模组的 FeatureRequirements）。 */
    public static boolean hasRequiredMod()
    {
        try
        {
            return FabricLoader.getInstance().isModLoaded(REQUIRED_MOD_ID);
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    public static boolean isEnabled()
    {
        // 插件被禁用时：即使配置值还留着 true，也必须当作关闭（覆盖层 / 引擎 / 定位都读这里）
        if (SeedMapPlugin.isActive() == false || ConfigGate.isConfigReady() == false || isAvailable() == false)
        {
            return false;
        }

        try
        {
            return SeedMapConfigs.SEED_MAP.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }


    public static boolean showBiomes()
    {
        return SeedMapConfigs.SHOW_BIOMES.getBooleanValue();
    }

    public static boolean showStructures()
    {
        return SeedMapConfigs.SHOW_STRUCTURES.getBooleanValue();
    }

    public static double structureIconSize(double scale)
    {
        try
        {
            if (SeedMapConfigs.STRUCTURE_ICON_SIZE_MODE.getOptionListValue()
                    == ink.xiuming.xtweak.config.ConfigEnums.ListIconSizeMode.MANUAL)
            {
                return SeedMapConfigs.STRUCTURE_ICON_SIZE.getDoubleValue();
            }

            double t = scale / ICON_AUTO_NEAR_SCALE;

            if (Double.isNaN(t) || t < 0)
            {
                t = 0;
            }
            else if (t > 1.0D)
            {
                t = 1.0D;
            }

            double size = ICON_AUTO_MIN + (1.0D - ICON_AUTO_MIN) * t;

            return Math.max(ICON_AUTO_MIN, size);
        }
        catch (Throwable ignored)
        {
            return 1.0D;
        }
    }

    public static int structureMaxIcons()
    {
        try
        {
            return Math.max(50, SeedMapConfigs.STRUCTURE_MAX_ICONS.getIntegerValue());
        }
        catch (Throwable ignored)
        {
            return 300;
        }
    }

    public static int biomeAlpha()
    {
        int percent = SeedMapConfigs.BIOME_OPACITY.getIntegerValue();

        if (percent <= 0)
        {
            return 0;
        }

        if (percent >= 100)
        {
            return 0xFF;
        }

        return Math.round(percent * 255 / 100.0F);
    }

    private static boolean rememberPerWorld()
    {
        return SeedMapConfigs.REMEMBER_PER_WORLD.getBooleanValue();
    }


    public static Long parseSeed(String text)
    {
        if (text == null)
        {
            return null;
        }

        try
        {
            OptionalLong parsed = WorldOptions.parseSeed(text);

            return parsed.isPresent() ? Long.valueOf(parsed.getAsLong()) : null;
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    public static Long manualSeed()
    {
        try
        {
            return parseSeed(SeedMapConfigs.SEED.getStringValue());
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    public static Long currentSeed()
    {
        Long manual = manualSeed();

        if (manual != null)
        {
            return manual;
        }

        if (rememberPerWorld())
        {
            Long stored = SeedMapStore.get(SeedMapWorldKey.current());

            if (stored != null)
            {
                return stored;
            }
        }

        return levelSeed();
    }

    public static Long levelSeed()
    {
        Minecraft client = Minecraft.getInstance();

        if (client == null)
        {
            return null;
        }

        try
        {
            IntegratedServer server = client.getSingleplayerServer();

            if (server == null)
            {
                return null;
            }

            return Long.valueOf(server.getWorldData().worldGenOptions().seed());
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }


    public static void onClientTick(Minecraft client)
    {
        if (SeedMapPlugin.isActive() == false)
        {
            return;
        }

        SeedMapEngine.get().refreshIfRequested();

        SeedMapLocate.onTick();

        if (isEnabled() == false)
        {
            return;
        }

        if (XtweakLog.isFirstTime("seedMap.init"))
        {
            if (NativeSeedMap.available())
            {
                SeedMapEngine.get().checkStructureTable();
            }
            else
            {
                XtweakLog.warn(LOG_TAG, "初始化", "原生库不可用（{}），种子地图画不出东西", NativeSeedMap.unavailableReason());
            }
        }

        SeedMapEngine.get().refresh();

        SeedMapWorldKey key = SeedMapWorldKey.current();

        if (key == null)
        {
            return;
        }

        Long manual = manualSeed();

        if (manual != null && rememberPerWorld() && SeedMapStore.put(key, manual.longValue()))
        {
            XtweakLog.info(LOG_TAG, "记忆种子", "{} 记住种子 {}", key.id(), manual);
        }

        Long seed = currentSeed();

        if (seed == null)
        {
            XtweakLog.onStateChange(LOG_TAG + ".noSeed", LOG_TAG, "种子",
                    key.id(), "{} 没有可用种子（单人世界才有存档种子，其它情况请手填）", key.id());

            return;
        }

        XtweakLog.onStateChange(LOG_TAG + ".seed", LOG_TAG, "种子",
                key.id() + "=" + seed, "{} 使用种子 {}", key.id(), seed);
    }
}
