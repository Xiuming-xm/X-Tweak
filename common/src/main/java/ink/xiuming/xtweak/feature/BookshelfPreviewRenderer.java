package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.gui.hud.HudEditScreen;
import ink.xiuming.xtweak.hud.HudRenderer;
import net.minecraft.client.gui.GuiGraphics;

public final class BookshelfPreviewRenderer
{
    private static final String FEATURE_ID = "bookshelfPreview";

    private BookshelfPreviewRenderer()
    {
    }

    public static void render(GuiGraphics graphics)
    {
        if (graphics == null)
        {
            return;
        }

        if (PersonalConfig.BookshelfPreview.ONLY_SNEAKING.getBooleanValue()
                && net.minecraft.client.Minecraft.getInstance().player != null
                && net.minecraft.client.Minecraft.getInstance().player.isShiftKeyDown() == false)
        {
            return;
        }

        if (HudEditScreen.isEditing(BookshelfPreviewHudElement.ID))
        {
            return;
        }

        FeatureGuard.run(FEATURE_ID, "绘制雕纹书架预览 HUD",
                () -> HudRenderer.render(graphics, BookshelfPreviewHudElement.INSTANCE));
    }
}
