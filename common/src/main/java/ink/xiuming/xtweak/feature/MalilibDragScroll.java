package ink.xiuming.xtweak.feature;

import fi.dy.masa.malilib.gui.GuiScrollBar;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * malilib 列表的「拖动滚动」。
 *
 * <p>在 malilib 列表的空白处（不在任何条目上、也不在滚动条上）按住左键上下拖动，
 * 鼠标的 Y 位移按行高折算成 {@link GuiScrollBar} 的数值：往上拖翻到后面的条目、往下拖回到前面的条目。
 * 拖动状态（是否拖动中、按下的位置、按下时的滚动值）放在 {@code WidgetListBaseMixin}
 * 的 @Unique 字段里，所以每个列表实例各存各的、互不影响。</p>
 */
public final class MalilibDragScroll
{
    /** 拿不到行高时的折算基准：每 12 像素折算 1 个滚动单位。 */
    private static final int DEFAULT_ROW_HEIGHT = 12;

    private MalilibDragScroll()
    {
    }

    /** 总开关（malilibTweaks）与「拖动滚动」子项都打开时才生效。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.MALILIB_SMOOTH_SCROLL.getBooleanValue()
                && PersonalConfig.MalilibSmoothScroll.SCROLL_MODS.getBooleanValue()
                && PersonalConfig.MalilibSmoothScroll.DRAG_SCROLL.getBooleanValue();
    }

    /** 列表内容不足一屏（maxValue 为 0）时没有可滚动的余地，不接管点击。 */
    public static boolean canStartDrag(GuiScrollBar scrollBar)
    {
        return isEnabled() && scrollBar != null && scrollBar.getMaxValue() > 0;
    }

    /**
     * 判断按下位置是否在列表的拖动区：搜索栏下方的列表内容区即可，不要求点在「空白」上。
     *
     * <p>用户要求「只要是搜索栏下方且不是可交互处都可以拖动」，所以条目行本身也算拖动区；
     * 可交互控件（开关、按钮、滑条等）由点击阈值保护：按下时先不拦截，拖动超过阈值才接管，
     * 普通点击仍然照常落到控件上。</p>
     *
     * @param mouseX 鼠标 X 坐标
     * @param mouseY 鼠标 Y 坐标
     * @param startX 条目区左上角 X（browserEntriesStartX）
     * @param startY 条目区左上角 Y（browserEntriesStartY）
     * @param entryWidth 条目区宽度（browserEntryWidth，已经扣掉滚动条）
     * @param browserHeight 条目区可见高度（browserHeight）
     * @param mouseOverScrollbar 鼠标是否在滚动条上（滚动条保留原生拖动）
     */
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

    /**
     * 按鼠标 Y 位移算出新的滚动条数值。
     * 往上拖 = 内容往上走 = 翻到后面的条目（值变大）；往下拖反之。
     *
     * @param rowHeight 一行条目的像素高度；拿不到时退化为默认值
     */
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
