package ink.xiuming.xtweak.feature.particlenetwork;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import ink.xiuming.xtweak.api.PluginContext;
import ink.xiuming.xtweak.api.XtweakPlugin;
import ink.xiuming.xtweak.config.FeatureCategories;










public final class ParticleNetworkPlugin implements XtweakPlugin
{
    
    private static final Map<Screen, ParticleField> FIELDS =
            Collections.synchronizedMap(new WeakHashMap<>());

    @Override
    public void onLoad(PluginContext context) throws Exception
    {
        
        context.registerFeatureOption(FeatureCategories.Category.GENERAL, ParticleNetworkConfigs.ENABLED);
        context.registerConfigBackground(ParticleNetworkPlugin::renderBackground);
    }

    @Override
    public void onDisable()
    {
        synchronized (FIELDS)
        {
            FIELDS.clear();
        }
    }

    @Override
    public void onUnload()
    {
        onDisable();
    }

    private static void renderBackground(GuiGraphics graphics, Screen screen, int mouseX, int mouseY,
            float tickDelta)
    {
        
        if (ParticleNetworkConfigs.ENABLED.getBooleanValue() == false)
        {
            return;
        }

        if (graphics == null || screen == null || screen.width <= 0 || screen.height <= 0)
        {
            return;
        }

        
        if (screen instanceof ink.xiuming.xtweak.gui.XTweakConfigGui == false
                && ParticleNetworkConfigs.APPLY_ALL_MALILIB.getBooleanValue() == false)
        {
            return;
        }

        ParticleField field;

        synchronized (FIELDS)
        {
            field = FIELDS.get(screen);

            if (field == null)
            {
                field = new ParticleField();
                FIELDS.put(screen, field);
            }
        }

        field.render(graphics, screen.width, screen.height, mouseX, mouseY,
                ParticleNetworkConfigs.DENSITY.getIntegerValue(),
                ParticleNetworkConfigs.SPEED.getDoubleValue(),
                ParticleNetworkConfigs.LINK_DISTANCE.getIntegerValue(),
                ParticleNetworkConfigs.MOUSE_RADIUS.getIntegerValue(),
                ParticleNetworkConfigs.LINE_OPACITY.getIntegerValue(),
                ParticleNetworkConfigs.LINE_COLOR.getColor().toVanillaArgb(),
                ParticleNetworkConfigs.PARTICLE_COLOR.getColor().toVanillaArgb(),
                ParticleNetworkConfigs.MOUSE_INFLUENCE.getBooleanValue());
    }
}
