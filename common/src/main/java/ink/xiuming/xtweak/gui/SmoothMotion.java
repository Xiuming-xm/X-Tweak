package ink.xiuming.xtweak.gui;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.math.Curve;


















public final class SmoothMotion
{
    private static final double DEFAULT_DURATION_MS = 160.0D;

    private static final int MAX_ANIMATED_ROWS = 60;

    
    private static final double TAB_SLIDE_PX = 64.0D;

    
    private static final double ENTER_SETTLE_PX = 3.0D;

    
    private static final double MAX_STAGGER_RATIO = 0.6D;

    private static final Map<String, Anim> ANIMS = new HashMap<>();

    private static final Set<String> ENTERING = new HashSet<>();

    private static Reveal reveal;

    private static long generation;

    
    private static boolean tabSwitchPending;

    private static long lastTabSwitchNanos;

    
    public static final int CHANGE_NONE = 0;
    
    public static final int CHANGE_EXPAND = 1;
    
    public static final int CHANGE_COLLAPSE = 2;
    
    public static final int CHANGE_REORDER = 3;

    
    private static int structureChangePending = CHANGE_NONE;

    private SmoothMotion()
    {
    }

    public static boolean enabled()
    {
        try
        {
            return XTweakConfigs.Generic.SMOOTH_UI_MOTION.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    private static boolean expandEnabled()
    {
        try
        {
            return XTweakConfigs.Generic.SMOOTH_UI_MOTION_EXPAND.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            return true;
        }
    }

    private static boolean tabSlideEnabled()
    {
        try
        {
            return XTweakConfigs.Generic.UI_MOTION_TAB_SLIDE.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            return true;
        }
    }

    private static boolean tabRevealEnabled()
    {
        try
        {
            return XTweakConfigs.Generic.UI_MOTION_TAB_REVEAL.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            return true;
        }
    }

    private static boolean collapseEnabled()
    {
        try
        {
            return XTweakConfigs.Generic.UI_MOTION_COLLAPSE.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            return true;
        }
    }

    private static boolean reorderEnabled()
    {
        try
        {
            return XTweakConfigs.Generic.UI_MOTION_REORDER.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            return true;
        }
    }

    
    public static boolean animates(int change)
    {
        if (change == CHANGE_NONE || enabled() == false)
        {
            return false;
        }

        return change == CHANGE_EXPAND ? expandEnabled()
                : change == CHANGE_COLLAPSE ? collapseEnabled()
                : change == CHANGE_REORDER ? reorderEnabled() : false;
    }

    public static long generation()
    {
        return generation;
    }

    private static double durationMs()
    {
        try
        {
            return Math.max(1, XTweakConfigs.Generic.UI_MOTION_MS.getIntegerValue());
        }
        catch (Throwable ignored)
        {
            return DEFAULT_DURATION_MS;
        }
    }

    private static double staggerMs()
    {
        try
        {
            return Math.max(0, XTweakConfigs.Generic.UI_MOTION_STAGGER_MS.getIntegerValue());
        }
        catch (Throwable ignored)
        {
            return 0.0D;
        }
    }

    private static Curve curve()
    {
        try
        {
            final Curve curve = XTweakConfigs.Generic.UI_MOTION_CURVE.getCurve();
            return curve == null ? Curve.defaultUiEase() : curve;
        }
        catch (Throwable ignored)
        {
            return Curve.defaultUiEase();
        }
    }

    

    public static void animate(String key, double deltaX, double deltaY)
    {
        animate(key, deltaX, deltaY, 0.0D, durationMs());
    }

    public static void animate(String key, double deltaX, double deltaY, double delayMs)
    {
        animate(key, deltaX, deltaY, delayMs, durationMs());
    }

    public static void animate(String key, double deltaX, double deltaY, double delayMs, double durationMs)
    {
        if (enabled() == false || (deltaX == 0.0D && deltaY == 0.0D) || key == null)
        {
            return;
        }

        final long now = System.nanoTime();
        final Anim anim = ANIMS.computeIfAbsent(key, k -> new Anim());

        anim.fromX = anim.currentX(now) + deltaX;
        anim.fromY = anim.currentY(now) + deltaY;
        anim.startNanos = now + (long) (Math.max(0.0D, delayMs) * 1_000_000.0D);
        anim.durationMs = Math.max(1.0D, durationMs);
        anim.curve = curve();

        prune();
    }

    public static double offsetX(String key)
    {
        final Anim anim = key == null ? null : ANIMS.get(key);
        return anim == null ? 0.0D : anim.currentX(System.nanoTime());
    }

    public static double offsetY(String key)
    {
        final Anim anim = key == null ? null : ANIMS.get(key);
        return anim == null ? 0.0D : anim.currentY(System.nanoTime());
    }

    





    public static void markStructureChange(int kind)
    {
        structureChangePending = kind;
    }

    
    public static int consumeStructureChange()
    {
        final int pending = structureChangePending;
        structureChangePending = CHANGE_NONE;
        return pending;
    }

    






    public static double rowOffsetX(String configName)
    {
        return configName == null ? 0.0D : offsetX("row:" + configName);
    }

    




    public static double rowOffsetY(String configName, double rowY)
    {
        if (configName == null)
        {
            return 0.0D;
        }

        double offset = offsetY("row:" + configName);
        final Collapse current = collapse;

        if (current != null && current.tops.containsKey(configName) == false
                && rowY >= current.blockBottom - 0.5D)
        {
            
            offset -= current.height * current.curve.evaluate(current.progress(System.nanoTime()));
        }

        return offset;
    }

    public static double tabOffsetX(String tabName)
    {
        return tabName == null ? 0.0D : offsetX("tab:" + tabName);
    }

    public static double tabOffsetY(String tabName)
    {
        return tabName == null ? 0.0D : offsetY("tab:" + tabName);
    }

    

    





    private static final class Reveal
    {
        private final long startNanos;
        private final double durationMs;
        private final Curve curve;
        private final double originY;
        private final double span;

        private Reveal(long startNanos, double durationMs, Curve curve, double originY, double span)
        {
            this.startNanos = startNanos;
            this.durationMs = durationMs;
            this.curve = curve;
            this.originY = originY;
            this.span = Math.max(1.0D, span);
        }

        private double sweep(long now)
        {
            final double progress = Math.max(0.0D,
                    (now - this.startNanos) / 1_000_000.0D / Math.max(1.0D, this.durationMs));

            return this.originY + this.span * (progress >= 1.0D ? 1.0D : this.curve.evaluate(progress));
        }

        private boolean finished(long now)
        {
            return (now - this.startNanos) / 1_000_000.0D >= this.durationMs;
        }
    }

    








    public static int revealClip(String configName)
    {
        final Reveal current = reveal;

        if (current == null || configName == null || ENTERING.contains(configName) == false)
        {
            return -1;
        }

        final long now = System.nanoTime();

        if (current.finished(now))
        {
            
            clearReveal();
            return -1;
        }

        final Double top = ROW_TOP.get(configName);
        final Double bottom = ROW_BOTTOM.get(configName);

        if (top == null || bottom == null)
        {
            return -1;
        }

        final double sweep = current.sweep(now);

        if (sweep <= top.doubleValue())
        {
            return 0;
        }

        if (sweep >= bottom.doubleValue())
        {
            return -1;
        }

        return (int) Math.ceil(sweep - top.doubleValue());
    }

    

    





    private static final class Collapse
    {
        private final long startNanos;
        private final double durationMs;
        private final Curve curve;
        private final Map<String, Double> tops;
        private final Map<String, Double> bottoms;
        private final double blockTop;
        private final double blockBottom;
        private final double height;
        private final Runnable onFinish;

        private Collapse(long startNanos, double durationMs, Curve curve, Map<String, Double> tops,
                Map<String, Double> bottoms, double blockTop, double blockBottom, double height, Runnable onFinish)
        {
            this.startNanos = startNanos;
            this.durationMs = durationMs;
            this.curve = curve;
            this.tops = tops;
            this.bottoms = bottoms;
            this.blockTop = blockTop;
            this.blockBottom = blockBottom;
            this.height = height;
            this.onFinish = onFinish;
        }

        private double progress(long now)
        {
            final double raw = (now - this.startNanos) / 1_000_000.0D / Math.max(1.0D, this.durationMs);
            return Math.min(1.0D, Math.max(0.0D, raw));
        }
    }

    private static Collapse collapse;

    private static boolean suppressNextAnimation;

    public static void beginCollapse(Map<String, Double> positions, Set<String> children,
            double blockBottom, double height, Runnable onFinish)
    {
        collapse = null;

        if (positions == null || children == null || children.isEmpty() || enabled() == false)
        {
            return;
        }

        final Map<String, Double> tops = new HashMap<>();
        final Map<String, Double> bottoms = new HashMap<>();

        for (String name : children)
        {
            final Double top = positions.get(name);

            if (top != null)
            {
                tops.put(name, top);
                bottoms.put(name, top + ROW_HEIGHT_FOR_COLLAPSE);
            }
        }

        if (tops.isEmpty())
        {
            return;
        }

        double top = Double.MAX_VALUE;

        for (double value : tops.values())
        {
            top = Math.min(top, value);
        }

        collapse = new Collapse(System.nanoTime(), durationMs(), curve(), tops, bottoms,
                top, blockBottom, Math.max(1.0D, height), onFinish);
    }

    private static double ROW_HEIGHT_FOR_COLLAPSE = 12.0D;

    public static void setCollapseRowHeight(double rowHeight)
    {
        ROW_HEIGHT_FOR_COLLAPSE = Math.max(1.0D, rowHeight);
    }

    
    public static void tick()
    {
        final Collapse current = collapse;

        if (current == null || current.progress(System.nanoTime()) < 1.0D)
        {
            return;
        }

        collapse = null;
        suppressNextAnimation = true;

        try
        {
            if (current.onFinish != null)
            {
                current.onFinish.run();
            }
        }
        catch (Throwable ignored)
        {
            
        }

    }

    








    public static int rowClip(String configName)
    {
        final Collapse current = collapse;

        if (current != null && configName != null && current.tops.containsKey(configName))
        {
            
            
            final double progress = current.progress(System.nanoTime());
            final double visibleBlock = current.height * (1.0D - current.curve.evaluate(progress));
            final double clipBottom = current.blockTop + visibleBlock;
            final double top = current.tops.get(configName).doubleValue();
            final double height = current.bottoms.get(configName).doubleValue() - top;
            final double visible = Math.min(height, clipBottom - top);

            return visible <= 0.0D ? 0 : (int) Math.ceil(visible);
        }

        return revealClip(configName);
    }

    private static final Map<String, Double> ROW_TOP = new HashMap<>();

    private static final Map<String, Double> ROW_BOTTOM = new HashMap<>();

    private static void beginReveal(Map<String, Double> rows, Set<String> entering, double rowHeight)
    {
        clearReveal();

        if (rows == null || rows.isEmpty())
        {
            return;
        }

        double top = Double.MAX_VALUE;
        double bottom = -Double.MAX_VALUE;

        for (Map.Entry<String, Double> entry : rows.entrySet())
        {
            if (entering != null && entering.contains(entry.getKey()) == false)
            {
                continue;
            }

            final double rowTop = entry.getValue().doubleValue();
            final double rowEnd = rowTop + rowHeight;

            top = Math.min(top, rowTop);
            bottom = Math.max(bottom, rowEnd);
            ROW_TOP.put(entry.getKey(), rowTop);
            ROW_BOTTOM.put(entry.getKey(), rowEnd);
            ENTERING.add(entry.getKey());
        }

        if (ROW_BOTTOM.isEmpty() || bottom <= top)
        {
            return;
        }

        reveal = new Reveal(System.nanoTime(), durationMs(), curve(), top, bottom - top);
    }

    private static void clearReveal()
    {
        reveal = null;
        ENTERING.clear();
        ROW_TOP.clear();
        ROW_BOTTOM.clear();
    }

    
    public static void markTabSwitch()
    {
        tabSwitchPending = true;
        lastTabSwitchNanos = System.nanoTime();
        structureChangePending = CHANGE_NONE;
    }

    public static boolean consumeTabSwitch()
    {
        final boolean pending = tabSwitchPending;
        tabSwitchPending = false;
        return pending;
    }

    

    





    public static void animateRows(Map<String, Double> before, Map<String, Double> after, double rowHeight)
    {
        generation++;
        clearReveal();

        
        if (suppressNextAnimation)
        {
            suppressNextAnimation = false;
            return;
        }

        if (before == null || after == null || enabled() == false)
        {
            return;
        }

        final double height = Math.max(1.0D, rowHeight);
        final boolean structural = isStructuralChange(before, after, height);

        
        if (structural && Math.abs(after.size() - before.size()) > 30)
        {
            return;
        }

        final Set<String> entering = new HashSet<>();

        for (String name : after.keySet())
        {
            if (before.containsKey(name) == false)
            {
                entering.add(name);
            }
        }

        final double duration = durationMs();

        if (structural && entering.isEmpty() == false)
        {
            
            beginReveal(after, entering, height);

            for (Map.Entry<String, Double> entry : after.entrySet())
            {
                final Double previous = before.get(entry.getKey());

                if (previous == null)
                {
                    continue;
                }

                final double delta = previous.doubleValue() - entry.getValue().doubleValue();

                if (delta != 0.0D)
                {
                    animate("row:" + entry.getKey(), 0.0D, delta, 0.0D, duration);
                }
            }

            return;
        }

        
        final int count = Math.max(1, after.size());
        double step = staggerMs();

        if (step * count > duration * MAX_STAGGER_RATIO)
        {
            step = duration * MAX_STAGGER_RATIO / count;
        }

        if (structural)
        {
            step = 0.0D;
        }

        int index = 0;
        int animated = 0;

        for (Map.Entry<String, Double> entry : after.entrySet())
        {
            final Double previous = before.get(entry.getKey());

            if (previous != null)
            {
                final double delta = previous.doubleValue() - entry.getValue().doubleValue();

                if (delta != 0.0D)
                {
                    animate("row:" + entry.getKey(), 0.0D, delta, step * index, duration);
                    animated++;
                }
            }

            index++;
        }

        if (animated > MAX_ANIMATED_ROWS)
        {
            ANIMS.clear();
        }
    }

    
    private static boolean isStructuralChange(Map<String, Double> before, Map<String, Double> after, double rowHeight)
    {
        if (before.keySet().equals(after.keySet()) == false)
        {
            return true;
        }

        for (Map.Entry<String, Double> entry : after.entrySet())
        {
            final Double previous = before.get(entry.getKey());

            if (previous == null)
            {
                return true;
            }

            final double delta = previous.doubleValue() - entry.getValue().doubleValue();

            if (delta == 0.0D)
            {
                continue;
            }

            final double rows = Math.round(delta / rowHeight);

            if (Math.abs(delta - rows * rowHeight) > 0.5D)
            {
                return true;
            }
        }

        return false;
    }

    
    public static void animateTabs(Map<String, double[]> before, Map<String, double[]> after)
    {
        if (enabled() == false || before == null || after == null)
        {
            return;
        }

        for (Map.Entry<String, double[]> entry : after.entrySet())
        {
            final double[] previous = before.get(entry.getKey());

            if (previous == null)
            {
                continue;
            }

            animate("tab:" + entry.getKey(), previous[0] - entry.getValue()[0], previous[1] - entry.getValue()[1]);
        }
    }

    







    public static void animateTabEnter(Map<String, Double> rows, double rowHeight)
    {
        generation++;
        ANIMS.clear();
        clearReveal();

        if (enabled() == false || rows == null || rows.isEmpty())
        {
            return;
        }

        final double height = Math.max(1.0D, rowHeight);
        final double duration = durationMs();

        
        if (tabRevealEnabled())
        {
            beginReveal(rows, null, height);
        }

        if (tabSlideEnabled() == false)
        {
            return;
        }

        final int count = Math.max(1, rows.size());
        double step = staggerMs();

        if (step * count > duration * MAX_STAGGER_RATIO)
        {
            step = duration * MAX_STAGGER_RATIO / count;
        }

        int index = 0;

        for (String name : rows.keySet())
        {
            
            animate("row:" + name, -TAB_SLIDE_PX, 0.0D, step * index, duration);
            index++;
        }
    }

    private static void prune()
    {
        if (ANIMS.size() < 256)
        {
            return;
        }

        final long now = System.nanoTime();
        final Iterator<Map.Entry<String, Anim>> iterator = ANIMS.entrySet().iterator();

        while (iterator.hasNext())
        {
            if (iterator.next().getValue().finished(now))
            {
                iterator.remove();
            }
        }
    }

    private static final class Anim
    {
        private double fromX;
        private double fromY;
        private long startNanos;
        private double durationMs = DEFAULT_DURATION_MS;
        private Curve curve = Curve.defaultUiEase();

        private double progress(long now)
        {
            final double elapsedMs = (now - this.startNanos) / 1_000_000.0D;
            final double progress = elapsedMs / Math.max(1.0D, this.durationMs);

            return progress >= 1.0D ? 1.0D : Math.max(0.0D, progress);
        }

        private boolean finished(long now)
        {
            return progress(now) >= 1.0D;
        }

        private double currentX(long now)
        {
            final double progress = progress(now);
            return progress >= 1.0D ? 0.0D : this.fromX * (1.0D - this.curve.evaluate(progress));
        }

        private double currentY(long now)
        {
            final double progress = progress(now);
            return progress >= 1.0D ? 0.0D : this.fromY * (1.0D - this.curve.evaluate(progress));
        }
    }
}
