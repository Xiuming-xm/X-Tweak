package ink.xiuming.xtweak.feature;

import java.util.Map;
import java.util.WeakHashMap;

import fi.dy.masa.malilib.gui.GuiScrollBar;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * malilib 列表的平滑滚动。
 *
 * malilib 的 WidgetListBase 每次滚轮直接把 GuiScrollBar 的值加/减 3，
 * 这里把目标值先记下来，再在 drawContents 里逐帧逼近，形成平滑滚动。
 * 只改动 malilib 自己的列表控件，不影响原版界面。
 */
public final class MalilibSmoothScroll
{
    /** drawContents 没有可用的滚动值时返回这个哨兵；滚动值本身不会为负。 */
    public static final int NO_UPDATE = Integer.MIN_VALUE;

    private static final Map<GuiScrollBar, Animation> ANIMATIONS = new WeakHashMap<>();

    private MalilibSmoothScroll()
    {
    }

    /** 总开关（Malilib修改）与「平滑滚动」子项都打开时才接管滚轮。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.MALILIB_SMOOTH_SCROLL.getBooleanValue()
                && PersonalConfig.MalilibSmoothScroll.SCROLL_MODS.getBooleanValue()
                && PersonalConfig.MalilibSmoothScroll.SMOOTH_ENABLED.getBooleanValue();
    }

    /**
     * 滚轮事件：把 malilib 原本“立即跳 3 格”改成记录目标值。
     * 返回 true 表示这次滚轮由平滑滚动接管，不再调用 malilib 原来的逻辑。
     */
    public static boolean onWheel(GuiScrollBar scrollBar, int amount)
    {
        if (scrollBar == null || amount == 0 || isEnabled() == false)
        {
            return false;
        }

        final int current = scrollBar.getValue();
        final int max = Math.max(0, scrollBar.getMaxValue());
        Animation animation = ANIMATIONS.get(scrollBar);

        // 拖动滚动条、切换页签或恢复滚动记忆会直接改 value；这种情况下从新位置重新开始。
        if (animation == null || animation.lastValue != current)
        {
            animation = new Animation(current, current);
            ANIMATIONS.put(scrollBar, animation);
        }

        animation.target = clamp(animation.target + amount, 0, max);
        animation.lastValue = current;

        if (animation.target == current)
        {
            ANIMATIONS.remove(scrollBar);
        }

        return true;
    }

    /**
     * 每帧计算下一个滚动值。返回 NO_UPDATE 表示当前没有动画。
     * 这里只负责算值，真正 setValue 和刷新列表由 mixin 完成。
     */
    public static int nextValue(GuiScrollBar scrollBar)
    {
        if (isEnabled() == false)
        {
            ANIMATIONS.clear();
            return NO_UPDATE;
        }

        if (scrollBar == null)
        {
            return NO_UPDATE;
        }

        final Animation animation = ANIMATIONS.get(scrollBar);

        if (animation == null)
        {
            return NO_UPDATE;
        }

        final int current = scrollBar.getValue();

        // 外部代码（例如滚动记忆、拖动滚动条）改过 value，放弃这次动画。
        if (current != animation.lastValue)
        {
            ANIMATIONS.remove(scrollBar);
            return NO_UPDATE;
        }

        if (current == animation.target)
        {
            ANIMATIONS.remove(scrollBar);
            return NO_UPDATE;
        }

        final double smoothness = clampSmoothness(
                PersonalConfig.MalilibSmoothScroll.SMOOTHNESS.getDoubleValue());

        // smoothness = 0 时立即到位；越接近 0.95 每帧走得越少，观感越柔和。
        final double moveFraction = 1.0D - smoothness;
        int next = current + (int) Math.round((animation.target - current) * moveFraction);

        if (next == current)
        {
            next = current + Integer.signum(animation.target - current);
        }

        next = clamp(next, 0, Math.max(0, scrollBar.getMaxValue()));
        animation.lastValue = next;

        // 目标值可能因为列表过滤后 maxValue 变小而超出范围，到边界就结束动画。
        if (next == animation.target || next >= scrollBar.getMaxValue())
        {
            ANIMATIONS.remove(scrollBar);
        }

        return next;
    }

    private static double clampSmoothness(double value)
    {
        if (Double.isNaN(value))
        {
            return 0.6D;
        }

        return Math.max(0.0D, Math.min(0.95D, value));
    }

    private static int clamp(int value, int min, int max)
    {
        return Math.max(min, Math.min(max, value));
    }

    private static final class Animation
    {
        private int target;
        private int lastValue;

        private Animation(int target, int lastValue)
        {
            this.target = target;
            this.lastValue = lastValue;
        }
    }
}
