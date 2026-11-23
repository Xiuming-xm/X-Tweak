package ink.xiuming.xtweak.feature;

import fi.dy.masa.malilib.gui.GuiScrollBar;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;









public final class MalilibDragScroll
{
    
    private static final int DEFAULT_ROW_HEIGHT = 12;

    private MalilibDragScroll()
    {
    }

    
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.MALILIB_SMOOTH_SCROLL.getBooleanValue()
                && PersonalConfig.MalilibSmoothScroll.SCROLL_MODS.getBooleanValue()
                && PersonalConfig.MalilibSmoothScroll.DRAG_SCROLL.getBooleanValue();
    }

    
    public static boolean canStartDrag(GuiScrollBar scrollBar)
    {
        return isEnabled() && scrollBar != null && scrollBar.getMaxValue() > 0;
    }

    














    public static boolean isDragArea(double mouseX, double mouseY,
            int startX, int startY, int entryWidth, int browserHeight,
            boolean mouseOverScrollbar)
    {
        if (mouseOverScrollbar)
        {
            return false;
        }

        if (mouseX < startX || mouseX >= startX + entryWidth)
        {
            return false;
        }

        final int localY = (int) mouseY - startY;

        return localY >= 0 && localY < browserHeight;
    }

    





    public static int dragValue(GuiScrollBar scrollBar, int startValue, double startY, double mouseY, int rowHeight)
    {
        if (scrollBar == null)
        {
            return startValue;
        }

        final int pixelsPerUnit = rowHeight > 0 ? rowHeight : DEFAULT_ROW_HEIGHT;
        final int deltaUnits = (int) Math.round((startY - mouseY) / pixelsPerUnit);

        return clamp(startValue + deltaUnits, 0, Math.max(0, scrollBar.getMaxValue()));
    }

    private static int clamp(int value, int min, int max)
    {
        return Math.max(min, Math.min(max, value));
    }
}
