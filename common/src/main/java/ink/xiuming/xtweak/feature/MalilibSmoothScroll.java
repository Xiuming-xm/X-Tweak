package ink.xiuming.xtweak.feature;

import java.util.Map;
import java.util.WeakHashMap;

import fi.dy.masa.malilib.gui.GuiScrollBar;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;








public final class MalilibSmoothScroll
{
    
    public static final int NO_UPDATE = Integer.MIN_VALUE;

    private static final Map<GuiScrollBar, Animation> ANIMATIONS = new WeakHashMap<>();

    private MalilibSmoothScroll()
    {
    }

    
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.MALILIB_SMOOTH_SCROLL.getBooleanValue()
                && PersonalConfig.MalilibSmoothScroll.SCROLL_MODS.getBooleanValue()
                && PersonalConfig.MalilibSmoothScroll.SMOOTH_ENABLED.getBooleanValue();
    }

    



    public static boolean onWheel(GuiScrollBar scrollBar, int amount)
    {
        if (scrollBar == null || amount == 0 || isEnabled() == false)
        {
            return false;
        }

        final int current = scrollBar.getValue();
        final int max = Math.max(0, scrollBar.getMaxValue());
        Animation animation = ANIMATIONS.get(scrollBar);

        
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

        
        final double moveFraction = 1.0D - smoothness;
        int next = current + (int) Math.round((animation.target - current) * moveFraction);

        if (next == current)
        {
            next = current + Integer.signum(animation.target - current);
        }

        next = clamp(next, 0, Math.max(0, scrollBar.getMaxValue()));
        animation.lastValue = next;

        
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
