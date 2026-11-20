package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.gui.hud.HudEditScreen;
import ink.xiuming.xtweak.hud.HudRenderer;
import net.minecraft.client.gui.GuiGraphics;

public final class EyeStrongholdHudRenderer
{
    private EyeStrongholdHudRenderer()
    {
    }

    public static void render(GuiGraphics graphics)
    {
        if (graphics == null)
        {
            return;
        }

        if (PersonalConfig.EyeStrongholdFinder.HUD.getBooleanValue() == false)
        {
            return;
        }

        if (HudEditScreen.isEditing(EyeStrongholdHudElement.ID))
        {
            return;
        }

        FeatureGuard.run(EyeStrongholdTracker.FEATURE_ID, "绘制要塞定位 HUD",
                () -> HudRenderer.render(graphics, EyeStrongholdHudElement.INSTANCE));
    }
}
