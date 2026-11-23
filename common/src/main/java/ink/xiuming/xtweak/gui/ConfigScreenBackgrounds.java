package ink.xiuming.xtweak.gui;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import ink.xiuming.xtweak.api.ConfigBackgroundRenderer;
import ink.xiuming.xtweak.feature.XtweakLog;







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
