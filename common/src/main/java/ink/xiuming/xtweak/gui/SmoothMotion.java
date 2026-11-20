package ink.xiuming.xtweak.gui;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.math.Curve;

/**
 * 界面动画。
 *
 * <p>只有两种基本动作，别的一律由它们组合：</p>
 *
 * <ol>
 *   <li><b>位移</b>（{@link #animate}）：内容一直存在，只是换了位置 —— 排序、让位、换页左侧滑入。</li>
 *   <li><b>揭示</b>（{@link #reveal}）：内容原来不存在 —— 展开出来的子项、换页后的整页内容。
 *       揭示用「扫掠线」表达：扫掠线以下的内容还没轮到，直接不画；扫掠线与下方行的位移严格同步，
 *       所以几何上不可能出现"子项压在父项上"或"下方行来不及避让"。</li>
 * </ol>
 *
 * <p>刻意不做的事：给还没出现的内容加位移。那样内容会先以终态画出来、再滑过去，
 * 看起来就是"功能已经在那了，只是晚一点动一下"。</p>
 *
 * <p>动画键：配置行 {@code row:<配置名>}，分类页 {@code tab:<分类名>}。</p>
 */
public final class SmoothMotion
{
    private static final double DEFAULT_DURATION_MS = 160.0D;

    private static final int MAX_ANIMATED_ROWS = 60;

    /** 换页时每行从左侧多远滑入。 */
    private static final double TAB_SLIDE_PX = 64.0D;

    /** 揭示轮到某一行时，它自己再下滑多少像素收尾（小于行首空白，不会压住上一行）。 */
    private static final double ENTER_SETTLE_PX = 3.0D;

    /** 纯排序时逐行错开最多占用动画时长的比例，剩下的时间留给正常位移。 */
    private static final double MAX_STAGGER_RATIO = 0.6D;

    private static final Map<String, Anim> ANIMS = new HashMap<>();

    private static final Set<String> ENTERING = new HashSet<>();

    private static Reveal reveal;

    private static long generation;

    /** 列表即将因切换分类页而整体重建：这次刷新改走「换页」动画。 */
    private static boolean tabSwitchPending;

    private static long lastTabSwitchNanos;

    /** 这次刷新不是结构变化（滚动、搜索、被动刷新）。 */
    public static final int CHANGE_NONE = 0;
    /** 展开分组：子项长出来、下方行让位。 */
    public static final int CHANGE_EXPAND = 1;
    /** 折叠分组：子项收回去、下方行上移。 */
    public static final int CHANGE_COLLAPSE = 2;
    /** 拖动排序：行整体换位置。 */
    public static final int CHANGE_REORDER = 3;

    /** 下一次刷新的类型；非结构变化时为 {@link #CHANGE_NONE}。 */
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

    /** 这一类结构变化是否开启了动画。 */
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

    // ---------- 位移 ----------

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

    /**
     * 展开/折叠（以及拖动排序）之前调用：只有这类刷新才允许补行位移动画。
     *
     * <p>滚动、搜索、拖动滚动造成的重建一律不做位移——滚动时每行的 y 本来就变了，
     * 再补一次动画就是"把行拉回旧位置再滑"，看起来就是选项乱跳。</p>
     */
    public static void markStructureChange(int kind)
    {
        structureChangePending = kind;
    }

    /** @return 这次刷新的类型（{@link #CHANGE_NONE} 表示不是结构变化） */
    public static int consumeStructureChange()
    {
        final int pending = structureChangePending;
        structureChangePending = CHANGE_NONE;
        return pending;
    }

    /**
     * 行渲染时调用：记录它这一帧是否在列表可视区内。
     *
     * <p>换页时只有当场渲染的几行会滑入，屏幕外那些行根本没被绘制；等玩家滚动/拖动到它们时，
     * 这里判定"刚刚进入可视区"，给它们补一次从行顶长出来的揭示。</p>
     */

    public static double rowOffsetX(String configName)
    {
        return configName == null ? 0.0D : offsetX("row:" + configName);
    }

    /**
     * 行位移（只用于"内容一直在、只是换位置"的情况）。
     *
     * @param rowY 这一行在布局里的 y：折叠动画要据此判断它是否在折叠块下方
     */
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
            // 折叠块下方的行跟着折叠进度一起上移，与子项被裁掉的速度严格同步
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

    // ---------- 揭示 ----------

    /**
     * 展开/折叠或换页之后的"扫掠线"。
     *
     * <p>{@code originY} 是扫掠起点（父行底边 / 列表首行上缘），{@code span} 是要揭示的总高度。
     * 扫掠线 = originY + e(t) * span；一行只有在扫掠线越过它底边之后才画出来。</p>
     */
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

    /**
     * 这一行当前应该露出多少像素（配合渲染时裁剪到本行范围）。
     *
     * <ul>
     *   <li>{@code -1}：不在揭示中，正常绘制；</li>
     *   <li>{@code 0}：扫掠线还没到，整行不画；</li>
     *   <li>{@code >0}：露出下面这么多像素（从行顶开始），看起来就是"内容一点点长出来"。</li>
     * </ul>
     */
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
            // 动画结束后彻底清掉，避免残留状态影响后续刷新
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

    // ---------- 折叠 ----------

    /**
     * 折叠动画：子项从下往上被裁掉，下方行同步上移；动画结束才真正把分组收起来。
     *
     * <p>折叠和展开不能用同一套：展开时子项是"新出现的"，可以先渲染再揭示；折叠时子项即将从列表里
     * 消失，只能趁着它们还在的时候先动画，再刷新。</p>
     */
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

    /** 每帧调用：折叠动画结束后执行真正的折叠与刷新。 */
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
            // 折叠收尾失败就保持原状，不要让界面崩掉
        }

    }

    /**
     * 这一行当前应该露出多少像素。
     *
     * <ul>
     *   <li>{@code -1}：不裁剪，正常绘制；</li>
     *   <li>{@code 0}：完全不可见；</li>
     *   <li>{@code >0}：从行顶露出这么多像素。</li>
     * </ul>
     */
    public static int rowClip(String configName)
    {
        final Collapse current = collapse;

        if (current != null && configName != null && current.tops.containsKey(configName))
        {
            // 整块底部随进度往上收：每个子项只显示"块底还没越过的部分"，
            // 这样块底与下方行的位移完全同步，不会互相压住。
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

    /** 切换分类页前调用：本次列表刷新改走「换页」动画。 */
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

    // ---------- 刷新前后的差分 ----------

    /**
     * 对比刷新前后的行位置。
     *
     * <p>展开/折叠：新出现的子项交给「揭示」，下方行用同一条时间轴让位 —— 两者严格同步，不会重叠。
     * 纯排序：所有行本来就存在，按行依次滑到新位置。</p>
     */
    public static void animateRows(Map<String, Double> before, Map<String, Double> after, double rowHeight)
    {
        generation++;
        clearReveal();

        // 折叠动画的收尾刷新：布局刚刚变过，但视觉上已经到位，不能再补一次位移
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

        // 行数大幅变化（搜索过滤、切分类页）说明是整页重建，逐行滑入会眼花，直接不做。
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
            // 子项：由扫掠线逐个揭示；下方行：与扫掠线同一条曲线同步让位。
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

        // 纯排序 / 折叠：内容一直存在，逐行错开滑到新位置（不设上限，长列表把步长摊薄，不会"后面同时动"）。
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

    /** 行集合变化、或位移不是单行高度的整数倍（说明某行高度变了，如展开分组/曲线），都按"结构变化"处理。 */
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

    /** 对比刷新前后的分类页位置（x、y 都可能变：换行重排）。 */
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

    /**
     * 切换分类页：整页内容都是新内容，所以走「揭示」而不是位移。
     *
     * <ul>
     *   <li>「切换分类滑入」开启：逐行从左侧滑入（从列表外面进来，本身就是"由无到有"）；</li>
     *   <li>关闭：自上而下逐行揭示（竖向展开），而不是直接出现、也不是整页平移。</li>
     * </ul>
     */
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

        // 整页内容自上而下逐行"长出来"（可单独关闭）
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
            // 左侧滑入 + 逐行揭示叠加：滑进来的同时"显影"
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
