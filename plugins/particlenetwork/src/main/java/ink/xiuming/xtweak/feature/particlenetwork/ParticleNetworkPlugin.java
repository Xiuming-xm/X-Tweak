package ink.xiuming.xtweak.feature.particlenetwork;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import ink.xiuming.xtweak.api.PluginContext;
import ink.xiuming.xtweak.api.XtweakPlugin;
import ink.xiuming.xtweak.config.FeatureCategories;

/**
 * 粒子网络背景插件（热加载通道，无 mixin）。
 *
 * <p>通过 {@code PluginContext.registerConfigBackground} 挂在 X-Tweak 配置界面的背景层：
 * 背景画完之后、标题与控件画之前，因此不会盖住文字、按钮与列表，符合「低干扰」。</p>
 *
 * <p>性能：总开关关闭时，回调第一行就返回，不跑模拟、不分配对象；模拟数据按界面缓存，
 * 只在粒子数 / 界面尺寸变化时分配数组。</p>
 */
public final class ParticleNetworkPlugin implements XtweakPlugin
{
    /** 每个界面的粒子状态；渲染线程读写，加锁保证卸载清空是安全的。 */
    private static final Map<Screen, ParticleField> FIELDS =
            Collections.synchronizedMap(new WeakHashMap<>());

    @Override
    public void onLoad(PluginContext context) throws Exception
    {
        // 背景粒子网络属于界面通用效果，放在「通用」分类里（用户反馈原来跑到「显示」分类不对）。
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
        // 关闭时零开销：一次配置项读取后直接返回，不跑模拟、不分配对象。
        if (ParticleNetworkConfigs.ENABLED.getBooleanValue() == false)
        {
            return;
        }

        if (graphics == null || screen == null || screen.width <= 0 || screen.height <= 0)
        {
            return;
        }

        // X-Tweak 自己的界面始终画；其他 Malilib 页面由「应用到所有 Malilib 界面」控制。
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
