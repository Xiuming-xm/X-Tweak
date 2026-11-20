package ink.xiuming.xtweak.feature.seedmap;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import fi.dy.masa.malilib.config.options.ConfigString;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.gui.list.ListConfigBase;
import ink.xiuming.xtweak.gui.list.ListEntryKind;
import ink.xiuming.xtweak.options.ConfigAvailability;
import ink.xiuming.xtweak.options.ConfigBooleanHotkeyedWithSettings;
import ink.xiuming.xtweak.options.ConfigCompanion;
import ink.xiuming.xtweak.options.ConfigVisibility;

/**
 * 种子地图插件的配置项。
 *
 * <p>从主模组的 {@code PersonalConfig.SeedMap} 整块搬过来，配置名、默认值不变，
 * 因此旧 {@code config/xtweak.json} 里的 {@code seedMap*} 值仍然生效。</p>
 *
 * <p>显示名 / 说明全部走插件自带语言文件（{@code assets/xtweak/lang/*.json}）：
 * {@code apply("xtweak.config")} 会把 name / prettyName / comment 改写成翻译键，
 * 由 {@code HotPluginLanguage} 在插件加载后把条目并入当前语言表。</p>
 */
public final class SeedMapConfigs
{
    public static final ConfigString SEED = cfg(new ConfigString("seedMapSeed", "", ""));

    public static final ConfigBoolean REMEMBER_PER_WORLD = cfg(new ConfigBoolean(
            "seedMapRememberPerWorld", true, ""));

    public static final ConfigBoolean SHOW_BIOMES = cfg(new ConfigBoolean("seedMapShowBiomes", true, ""));

    public static final ConfigBoolean SHOW_STRUCTURES = cfg(new ConfigBoolean("seedMapShowStructures", true, ""));

    public static final ConfigOptionList STRUCTURE_ICON_SIZE_MODE = cfg(new ConfigOptionList(
            "seedMapStructureIconSizeMode", ConfigEnums.ListIconSizeMode.AUTO, ""));

    public static final ConfigDouble STRUCTURE_ICON_SIZE = cfg(new ConfigDouble(
            "seedMapStructureIconSize", 1.0D, 0.05D, 2.0D, ""));

    public static final ConfigInteger STRUCTURE_MAX_ICONS = cfg(new ConfigInteger(
            "seedMapStructureMaxIcons", 300, 50, 10_000, ""));

    public static final ConfigOptionList VERSION = cfg(new ConfigOptionList(
            "seedMapVersion", SeedMapVersion.AUTO, ""));

    public static final ConfigInteger BIOME_OPACITY = cfg(new ConfigInteger(
            "seedMapBiomeOpacity", 35, 0, 100, ""));

    public static final ConfigOptionList BIOME_FILTER_MODE = cfg(new ConfigOptionList(
            "seedMapBiomeFilterMode", ConfigEnums.ListFilterMode.BLACKLIST, ""));

    public static final ListConfigBase BIOMES = cfg(new ListConfigBase(
            "seedMapBiomes", "", ListEntryKind.BIOME, ListConfigBase.ValueFormat.JSON_ARRAY,
            ImmutableList.of())
            .withFilterMode(ListConfigBase.toggleOf(BIOME_FILTER_MODE)));

    public static final ConfigOptionList STRUCTURE_FILTER_MODE = cfg(new ConfigOptionList(
            "seedMapStructureFilterMode", ConfigEnums.ListFilterMode.WHITELIST, ""));

    public static final ListConfigBase STRUCTURES = cfg(new ListConfigBase(
            "seedMapStructures", "", ListEntryKind.STRUCTURE, ListConfigBase.ValueFormat.JSON_ARRAY,
            ImmutableList.of("world_spawn", "village", "stronghold"))
            .withFilterMode(ListConfigBase.toggleOf(STRUCTURE_FILTER_MODE)));

    static
    {
        ConfigVisibility.register(BIOME_FILTER_MODE, () -> false);
        ConfigVisibility.register(STRUCTURE_FILTER_MODE, () -> false);

        ConfigAvailability.register(STRUCTURE_ICON_SIZE,
                () -> STRUCTURE_ICON_SIZE_MODE.getOptionListValue() == ConfigEnums.ListIconSizeMode.MANUAL);

        ConfigCompanion.register(STRUCTURE_ICON_SIZE_MODE, STRUCTURE_ICON_SIZE);
    }

    public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
            SEED,
            REMEMBER_PER_WORLD,
            SHOW_BIOMES,
            SHOW_STRUCTURES,
            STRUCTURE_ICON_SIZE_MODE,
            STRUCTURE_ICON_SIZE,
            STRUCTURE_MAX_ICONS,
            VERSION,
            BIOME_OPACITY,
            BIOME_FILTER_MODE,
            BIOMES,
            STRUCTURE_FILTER_MODE,
            STRUCTURES);

    /** 功能总开关；由插件在 onLoad 里注册到 X-Tweak 配置界面（联动分类）。 */
    public static final ConfigBooleanHotkeyedWithSettings SEED_MAP = cfg(new ConfigBooleanHotkeyedWithSettings(
            "seedMap", false, "", OPTIONS, ""));

    private SeedMapConfigs()
    {
    }

    /**
     * 套上 {@code xtweak.config} 翻译前缀：name / prettyName / comment 变成
     * {@code xtweak.config.*.<配置名>}，由插件语言文件提供文本。
     */
    private static <T extends IConfigBase> T cfg(T option)
    {
        if (option instanceof ConfigBase<?> base)
        {
            base.apply("xtweak.config");
        }

        return option;
    }
}
