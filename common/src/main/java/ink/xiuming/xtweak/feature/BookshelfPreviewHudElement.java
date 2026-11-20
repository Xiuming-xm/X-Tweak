package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.hud.HudAnchor;
import ink.xiuming.xtweak.hud.HudElement;
import ink.xiuming.xtweak.hud.HudLayout;
import ink.xiuming.xtweak.hud.HudSize;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class BookshelfPreviewHudElement implements HudElement
{
    public static final String ID = "bookshelfPreview";

    public static final BookshelfPreviewHudElement INSTANCE = new BookshelfPreviewHudElement();

    private static final int PADDING = 3;
    private static final int LINE_HEIGHT = 11;
    private static final int ICON_SIZE = 16;
    private static final int BACKGROUND = 0xA0000000;

    private BookshelfPreviewHudElement()
    {
    }

    @Override
    public String getId()
    {
        return ID;
    }

    @Override
    public String getNameKey()
    {
        return "xtweak.config.name.bookshelfPreview";
    }

    @Override
    public HudLayout getLayout()
    {
        return PersonalConfig.BookshelfPreview.HUD_LAYOUT.getLayout();
    }

    @Override
    public void setLayout(HudLayout layout)
    {
        PersonalConfig.BookshelfPreview.HUD_LAYOUT.setLayout(layout);
    }

    @Override
    public HudLayout createDefaultLayout()
    {
        return new HudLayout(HudAnchor.CENTER_RIGHT, 0.68D, 0.5D, 1.0D);
    }

    @Override
    public HudSize measure(Minecraft minecraft)
    {
        Content content = content(minecraft);

        if (content == null)
        {
            content = placeholder();
        }

        int width = PADDING * 2;
        int height = PADDING * 2 + LINE_HEIGHT + (content.detail().isEmpty() ? 0 : LINE_HEIGHT);

        if (content.icon().isEmpty() == false)
        {
            width += ICON_SIZE;
        }

        width += minecraft.font.width(content.title());

        if (content.detail().isEmpty() == false)
        {
            width = Math.max(width, PADDING * 2 + minecraft.font.width(content.detail()));
        }

        return new HudSize(width, height);
    }

    @Override
    public void render(GuiGraphics graphics, Minecraft minecraft, int width, int height, boolean editing)
    {
        Content content = content(minecraft);

        if (content == null)
        {
            if (editing == false)
            {
                return;
            }

            content = placeholder();
        }

        graphics.fill(0, 0, width, height, BACKGROUND);

        int textX = PADDING;
        int textY = PADDING;

        if (content.icon().isEmpty() == false)
        {
            graphics.renderItem(content.icon(), PADDING, PADDING);
            textX += ICON_SIZE;
            textY += 4;
        }

        graphics.drawString(minecraft.font, content.title(), textX, textY, 0xFFFFFFFF, true);

        if (content.detail().isEmpty() == false)
        {
            graphics.drawString(minecraft.font, content.detail(), textX, textY + LINE_HEIGHT, 0xFF9ACFE8, true);
        }
    }

    @Override
    public boolean isVisible()
    {
        return XTweakConfigs.Features.BOOKSHELF_PREVIEW.getBooleanValue();
    }

    private static Content content(Minecraft minecraft)
    {
        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            return null;
        }

        if (BookshelfPreview.onlySneaking() && minecraft.player.isShiftKeyDown() == false)
        {
            return null;
        }

        BookshelfPreview.Slot slot = BookshelfPreview.targeted(minecraft);

        if (slot == null)
        {
            return null;
        }

        if (slot.stack().isEmpty())
        {
            String title = slot.occupied()
                    ? Component.translatable("xtweak.hud.bookshelfPreview.occupied").getString()
                    : Component.translatable("xtweak.hud.bookshelfPreview.empty").getString();

            return new Content(ItemStack.EMPTY, title, slot.occupied()
                    ? Component.translatable("xtweak.hud.bookshelfPreview.unsynced").getString() : "");
        }

        String detail = BookshelfPreview.showEnchants()
                ? BookshelfPreview.enchantSummary(slot.stack()) : "";

        return new Content(slot.stack(), slot.stack().getHoverName().getString(), detail);
    }

    private static Content placeholder()
    {
        return new Content(ItemStack.EMPTY,
                Component.translatable("xtweak.hud.bookshelfPreview.placeholder").getString(),
                Component.translatable("xtweak.hud.bookshelfPreview.placeholderHint").getString());
    }

    private record Content(ItemStack icon, String title, String detail)
    {
    }
}
