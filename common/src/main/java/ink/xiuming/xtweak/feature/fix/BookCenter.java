package ink.xiuming.xtweak.feature.fix;

import fi.dy.masa.malilib.config.options.ConfigInteger;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookSignScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.input.MouseButtonEvent;

import org.joml.Matrix3x2fStack;

public final class BookCenter
{
    private static final int BOOK_SIZE = 192;

    public static final int VANILLA_TOP = 2;

    private static final int MENU_RESERVE = 214;

    private static final int MENU_WIDTH = 200;

    private static final int BOTTOM_MARGIN = 2;

    private static final int MIN_PERCENT = 50;
    private static final int MAX_PERCENT = 200;

    public static final ConfigInteger SCALE_PERCENT = new ConfigInteger(
            "bookCenterScale", 100, MIN_PERCENT, MAX_PERCENT,
            "")
            .apply("xtweak.config");

    private static MouseButtonEvent lastRemapped;

    private BookCenter()
    {
    }


    private static Object loggedScreen;

    public static void logLayoutOnce()
    {
        Minecraft minecraft = Minecraft.getInstance();
        Object screen = minecraft == null ? null : minecraft.screen;

        if (screen == null || screen == loggedScreen)
        {
            return;
        }

        loggedScreen = screen;
        Layout layout = layout();
        XtweakLog.info("bookCenter", "layout",
                "书本界面 {}: enabled={} percent={} originLeft={} left={} top={} size={} scale={}",
                screen.getClass().getSimpleName(), isEnabled(), scalePercent(),
                layout.originLeft(), layout.left(), layout.top(), layout.size(), layout.scale());
    }

    public static boolean isEnabled()
    {
        try
        {
            return XTweakConfigs.Features.BOOK_CENTER.getBooleanValue();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return false;
        }
    }

    public static int scalePercent()
    {
        try
        {
            int value = SCALE_PERCENT.getIntegerValue();
            return Math.max(MIN_PERCENT, Math.min(MAX_PERCENT, value));
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return 100;
        }
    }

    public static Layout layout()
    {
        Minecraft minecraft = Minecraft.getInstance();
        int guiWidth = 0;
        int guiHeight = 0;

        if (minecraft != null && minecraft.getWindow() != null)
        {
            guiWidth = minecraft.getWindow().getGuiScaledWidth();
            guiHeight = minecraft.getWindow().getGuiScaledHeight();
        }

        int originLeft = guiWidth > 0 ? (guiWidth - BOOK_SIZE) / 2 : 0;

        if (isEnabled() == false || guiWidth <= 0 || guiHeight <= 0)
        {
            return new Layout(originLeft, originLeft, VANILLA_TOP, BOOK_SIZE, 1.0F);
        }

        int size = Math.max(1, Math.round(BOOK_SIZE * effectiveScale(guiWidth, guiHeight)));

        float scale = size / (float) BOOK_SIZE;
        int top = (guiHeight - size) / 2;
        int maxTop = guiHeight - Math.round(MENU_RESERVE * scale) - BOTTOM_MARGIN;

        if (top > maxTop)
        {
            top = maxTop;
        }

        if (top < VANILLA_TOP)
        {
            top = VANILLA_TOP;
        }

        return new Layout(originLeft, (guiWidth - size) / 2, top, size, scale);
    }

    private static float effectiveScale(int guiWidth, int guiHeight)
    {
        float wanted = scalePercent() / 100.0F;
        float fits = Math.min(
                (guiHeight - 2.0F * BOTTOM_MARGIN) / MENU_RESERVE,
                (guiWidth - 2.0F * BOTTOM_MARGIN) / MENU_WIDTH);
        float limit = Math.max(1.0F, fits);

        return Math.max(0.01F, Math.min(wanted, limit));
    }

    public static void pushPose(GuiGraphics graphics)
    {
        Layout layout = layout();
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        logLayoutOnce();

        if (layout.isVanilla())
        {
            return;
        }

        pose.translate(layout.left(), layout.top());
        pose.scale(layout.scale(), layout.scale());
        pose.translate(-layout.originLeft(), -VANILLA_TOP);
    }

    public static void popPose(GuiGraphics graphics)
    {
        graphics.pose().popMatrix();
    }

    public static int unscaleX(int screenX)
    {
        Layout layout = layout();

        if (layout.isVanilla())
        {
            return screenX;
        }

        return Math.round(layout.originLeft() + (screenX - layout.left()) / layout.scale());
    }

    public static int unscaleY(int screenY)
    {
        Layout layout = layout();

        if (layout.isVanilla())
        {
            return screenY;
        }

        return Math.round(VANILLA_TOP + (screenY - layout.top()) / layout.scale());
    }

    public static MouseButtonEvent remapMouse(Object screen, MouseButtonEvent event)
    {
        if (event == lastRemapped)
        {
            return event;
        }

        if (isBookScreen(screen) == false)
        {
            return event;
        }

        Layout layout = layout();

        if (layout.isVanilla())
        {
            return event;
        }

        double x = layout.originLeft() + (event.x() - layout.left()) / layout.scale();
        double y = VANILLA_TOP + (event.y() - layout.top()) / layout.scale();
        MouseButtonEvent remapped = new MouseButtonEvent(x, y, event.buttonInfo());
        lastRemapped = remapped;

        return remapped;
    }

    public static boolean isBookScreen(Object candidate)
    {
        return candidate instanceof BookViewScreen
                || candidate instanceof BookEditScreen
                || candidate instanceof BookSignScreen;
    }

    public record Layout(int originLeft, int left, int top, int size, float scale)
    {
        public boolean isVanilla()
        {
            return scale == 1.0F && top == VANILLA_TOP;
        }
    }
}
