package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.gui.hud.HudEditScreen;
import ink.xiuming.xtweak.hud.HudRenderer;
import net.minecraft.client.gui.GuiGraphics;

public final class EntityCountHudRenderer
{
    private EntityCountHudRenderer()
    {
    }

    public static void render(GuiGraphics graphics)
    {
        if (graphics == null)
        {
            return;
        }

        if (EntityCountHudElement.INSTANCE.isVisible() == false)
        {
            return;
        }

        if (HudEditScreen.isEditing(EntityCountHudElement.ID))
        {
            return;
        }

        FeatureGuard.run(EntityCountTracker.FEATURE_ID, "绘制实体数量 HUD",
                () -> HudRenderer.render(graphics, EntityCountHudElement.INSTANCE));
    }
}
