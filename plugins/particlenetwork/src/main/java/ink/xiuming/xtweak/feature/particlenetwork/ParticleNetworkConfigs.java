package ink.xiuming.xtweak.feature.particlenetwork;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigColor;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigInteger;

import ink.xiuming.xtweak.options.ConfigBooleanHotkeyedWithSettings;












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

    
    public static final ConfigBooleanHotkeyedWithSettings ENABLED = cfg(new ConfigBooleanHotkeyedWithSettings(
            "particleNetwork", false, "", SETTINGS, ""));

    private ParticleNetworkConfigs()
    {
    }

    
    private static <T extends IConfigBase> T cfg(T option)
    {
        if (option instanceof ConfigBase<?> base)
        {
            base.apply("xtweak.config");
        }

        return option;
    }
}
