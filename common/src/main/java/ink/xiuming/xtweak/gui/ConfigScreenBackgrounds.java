package ink.xiuming.xtweak.gui;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import ink.xiuming.xtweak.api.ConfigBackgroundRenderer;
import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * 配置界面背景渲染回调的全局注册表。
 *
 * <p>插件通过 {@code PluginContext.registerConfigBackground} 注册，渲染时有异常会被隔离：
 * 抛异常的渲染器会被摘掉并记一条日志，不会每帧刷屏，也不会影响界面本身。</p>
 */
public final class ConfigScreenBackgrounds
{
    private static final String TAG = "配置背景";
    private static final List<ConfigBackgroundRenderer> RENDERERS = new CopyOnWriteArrayList<>();

    private ConfigScreenBackgrounds()
    {
    }

    public static void register(ConfigBackgroundRenderer renderer)
    {
        if (renderer != null)
        {
            RENDERERS.add(renderer);
        }
    }

    public static void unregister(ConfigBackgroundRenderer renderer)
    {
        if (renderer != null)
        {
            RENDERERS.remove(renderer);
        }
    }

    /** 由配置界面在背景绘制完成后调用。 */
    public static void render(GuiGraphics graphics, Screen screen, int mouseX, int mouseY, float tickDelta)
    {
        if (graphics == null || screen == null || RENDERERS.isEmpty())
        {
            return;
        }

        for (ConfigBackgroundRenderer renderer : RENDERERS)
        {
            try
            {
                renderer.renderConfigBackground(graphics, screen, mouseX, mouseY, tickDelta);
            }
            catch (Throwable throwable)
            {
                RENDERERS.remove(renderer);
                XtweakLog.warn(TAG, "渲染", "背景渲染回调抛异常，已摘除该回调：{}", String.valueOf(throwable));
            }
        }
    }
}
