package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.gui.hud.HudEditScreen;
import ink.xiuming.xtweak.hud.HudRenderer;
import net.minecraft.client.gui.GuiGraphics;

public final class PerformanceHudRenderer
{
    private static final String FEATURE_ID = "performanceHud";

    private PerformanceHudRenderer()
    {
    }

    public static void render(GuiGraphics graphics)
    {
        if (graphics == null)
        {
            return;
        }

        PerformanceStats.onFrame();

        if (HudEditScreen.isEditing(PerformanceHudElement.ID))
        {
            return;
        }

        FeatureGuard.run(FEATURE_ID, "绘制性能统计 HUD",
                () -> HudRenderer.render(graphics, PerformanceHudElement.INSTANCE));
    }
}
