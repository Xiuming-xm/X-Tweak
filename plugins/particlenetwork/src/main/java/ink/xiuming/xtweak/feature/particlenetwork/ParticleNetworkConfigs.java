package ink.xiuming.xtweak.feature.particlenetwork;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigColor;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigInteger;

import ink.xiuming.xtweak.options.ConfigBooleanHotkeyedWithSettings;

/**
 * 粒子网络背景的配置项。
 *
 * <p>总开关 {@link #ENABLED} 注册到 X-Tweak 配置界面（通用分类），其余设置作为它的
 * 「子设置」展开；插件独立配置（{@code plugins/xtweak_particle_network/config.json}）
 * 会递归保存子设置，所以只注册总开关即可。</p>
 *
 * <p>显示名 / 说明全部走插件自带语言文件（{@code assets/xtweak/lang/*.json}），
 * 由 {@code HotPluginLanguage} 在插件加载后并入当前语言表；配置名（JSON 键）保持稳定，
 * 改显示文字不会丢配置。</p>
 */
public final class ParticleNetworkConfigs
{
    public static final ConfigInteger DENSITY = cfg(new ConfigInteger("particleNetworkDensity", 90, 10, 260, ""));

    public static final ConfigDouble SPEED = cfg(new ConfigDouble(
            "particleNetworkSpeed", 14.0D, 1.0D, 120.0D, ""));

    public static final ConfigInteger LINK_DISTANCE = cfg(new ConfigInteger(
            "particleNetworkLinkDistance", 110, 20, 400, ""));

    public static final ConfigInteger MOUSE_RADIUS = cfg(new ConfigInteger(
            "particleNetworkMouseRadius", 170, 0, 600, ""));

    public static final ConfigInteger LINE_OPACITY = cfg(new ConfigInteger(
            "particleNetworkLineOpacity", 55, 0, 100, ""));

    public static final ConfigColor LINE_COLOR = cfg(new ConfigColor(
            "particleNetworkLineColor", "#FFAADDFF", ""));

    public static final ConfigColor PARTICLE_COLOR = cfg(new ConfigColor(
            "particleNetworkParticleColor", "#FFDFF6FF", ""));

    public static final ConfigBoolean MOUSE_INFLUENCE = cfg(new ConfigBoolean(
            "particleNetworkMouseInfluence", true, ""));

    /** 其他 Malilib 配置页是否也画粒子背景。 */
    public static final ConfigBoolean APPLY_ALL_MALILIB = cfg(new ConfigBoolean(
            "particleNetworkApplyAllMalilib", true, ""));

    public static final ImmutableList<IConfigBase> SETTINGS = ImmutableList.of(
            DENSITY,
            SPEED,
            LINK_DISTANCE,
            MOUSE_RADIUS,
            MOUSE_INFLUENCE,
            APPLY_ALL_MALILIB,
            LINE_OPACITY,
            LINE_COLOR,
            PARTICLE_COLOR);

    /** 功能总开关；由插件在 onLoad 里注册到配置界面。 */
    public static final ConfigBooleanHotkeyedWithSettings ENABLED = cfg(new ConfigBooleanHotkeyedWithSettings(
            "particleNetwork", false, "", SETTINGS, ""));

    private ParticleNetworkConfigs()
    {
    }

    /** 套上 {@code xtweak.config} 翻译前缀，文本由插件语言文件提供。 */
    private static <T extends IConfigBase> T cfg(T option)
    {
        if (option instanceof ConfigBase<?> base)
        {
            base.apply("xtweak.config");
        }

        return option;
    }
}
