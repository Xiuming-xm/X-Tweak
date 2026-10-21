package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;

/**
 * 快速界面滚动（参考 half 的 {@code feature/.java}）。
 *
 * <pre>
 * public static int getMultiplier() {
 *     if (!Configs.FAST_SCROLLING.getBooleanValue()) return 1;
 *     if (isSecondaryActive()) return Configs.FAST_SCROLLING_SECONDARY_MULTIPLIER.getIntegerValue();
 *     if (isPrimaryActive()) return Configs.FAST_SCROLLING_PRIMARY_MULTIPLIER.getIntegerValue();
 *     return 1;
 * }
 * </pre>
 *
 * <p>区别：half 用两个“按住才加速”的键；这里一个开关 + 一个可留空的加速键 ——
 * 加速键留空时始终生效，绑定了键则按住才生效。</p>
 *
 * <h2>三层注入的分工（重要）</h2>
 *
 * <ol>
 *   <li>{@code mixin/MouseHandlerScrollMixin} —— <b>滚轮增量本身</b>（
 *       {@code MouseHandler.onScroll} 的两个入参）。覆盖<b>所有</b>界面，
 *       对应  /
 *       的思路（改滚动量）；同时用「只在有界面时生效」把快捷栏 / 旁观者飞行那一条
 *       互斥分支排除在外。</li>
 *   <li>{@code mixin/AbstractScrollAreaMixin} —— 原版列表控件
 *       （{@code AbstractSelectionList → AbstractContainerWidget → AbstractScrollArea}）
 *       自己的 {@code mouseScrolled(DDDD)Z} 入参。</li>
 *   <li>{@code mixin/WidgetListBaseMixin} —— malilib 列表控件，改的是写死的 ±3 行常量。</li>
 * </ol>
 *
 * <h2>为什么需要 {@link #getMultiplier()} 与 {@link #getMalilibMultiplier()} 两个入口</h2>
 *
 * <p>第 1 层与第 2 层会<b>消费同一个滚轮增量</b>：{@code MouseHandler.onScroll} 拿到增量后
 * 派发给当前 {@code Screen.mouseScrolled}，而原版列表控件会在自己的
 * {@code mouseScrolled} 里再读一次倍率。若两层都乘，同一个增量会被放大两次（倍率平方）。</p>
 *
 * <p>所以：</p>
 * <ul>
 *   <li>{@link #scaleWheelDelta(double)} 真正放大时记下时间戳；</li>
 *   <li>{@link #getMultiplier()}（<b>列表层</b>用，即 {@code AbstractScrollAreaMixin}）
 *       在「这个滚轮事件刚刚已经被第 1 层放大过」时返回 1，避免双重加速；</li>
 *   <li>{@link #getMalilibMultiplier()}（<b>malilib 层</b>用）永远返回真实倍率 ——
 *       因为 malilib 的 {@code WidgetListBase.onMouseScrolled} <b>把滚轮增量丢掉了、
 *       改用写死的 ±3</b>（javap 见 {@code WidgetListBaseMixin}），
 *       所以它必须自己乘倍率，与第 1 层不构成双重放大。</li>
 * </ul>
 *
 * <p>判定用「同一个滚轮事件」的时间窗（{@value #WHEEL_EVENT_WINDOW_NANOS} ns ≈ 5 ms）：
 * {@code MouseHandler.onScroll → Screen.mouseScrolled → 列表控件} 全在同一次调用栈里完成
 * （微秒级），而两次滚轮事件之间通常有几十毫秒，所以窗口内判定既不会漏、也不会误伤。
 * 之所以不用「布尔开关 + 下一个事件清零」是因为那依赖 Mixin 对同一注入点上
 * 多个注入器的应用顺序（{@code @Inject} 与 {@code @ModifyVariable} 谁先），
 * 而时间戳判定与应用顺序无关。</p>
 */
public final class FasterGuiScrolling
{
    /** 「同一个滚轮事件」的判定窗口（纳秒）：5 ms。 */
    private static final long WHEEL_EVENT_WINDOW_NANOS = 5_000_000L;

    /** 上一次由 {@link #scaleWheelDelta(double)} 真正放大滚轮增量的时刻。 */
    private static volatile long lastScaledWheelNanos;

    private FasterGuiScrolling()
    {
    }

    /**
     * 列表层（{@code AbstractScrollAreaMixin}）用的倍率。
     *
     * <p>如果本次滚轮事件已经在 {@code MouseHandler.onScroll} 那一层放大过增量，
     * 这里返回 1 —— 否则同一个增量会被放大两次。</p>
     *
     * <p>本方法被<b>本工程之外的新代码</b>复用时请注意这个语义：
     * 如果你处理的是「滚轮增量」，用这个；如果你处理的是与增量无关的常量，
     * 用 {@link #getMalilibMultiplier()}。</p>
     *
     * @return 本次应当使用的倍率；1 表示不要再放大
     */
    public static int getMultiplier()
    {
        if (isWheelDeltaAlreadyScaled())
        {
            return 1;
        }

        return getMalilibMultiplier();
    }

    /**
     * 真实倍率，不受「本次滚轮事件已放大」影响 —— 给 malilib 列表层
     * （{@code mixin/WidgetListBaseMixin}）用，它乘的是与滚轮增量无关的写死常量 ±3。
     *
     * @return 1 表示不加速
     */
    public static int getMalilibMultiplier()
    {
        if (XTweakConfigs.Features.FAST_SCROLLING.getBooleanValue() == false)
        {
            return 1;
        }

        var hotkey = PersonalConfig.FasterGuiScrolling.HOTKEY.getKeybind();

        // 留空 = 始终生效；绑定了键 = 按住才生效
        if (hotkey.getKeys().isEmpty() == false && hotkey.isKeybindHeld() == false)
        {
            return 1;
        }

        return Math.max(1, PersonalConfig.FasterGuiScrolling.MULTIPLIER.getIntegerValue());
    }

    /**
     * 放大「滚轮增量」—— 给 {@code MouseHandler.onScroll} 的入参用（见
     * {@code mixin/MouseHandlerScrollMixin}）。
     *
     * <p><b>只在打开界面时生效</b>：{@code MouseHandler.onScroll} 里
     * 「界面滚动」与「快捷栏滚动 / 旁观者飞行速度」是两个互斥分支
     * （javap 偏移 118 {@code screen != null} / 偏移 186 {@code player != null}），
     * 这里用同一个条件把自己限制在前者，于是快捷栏一次仍然只换一格 ——
     * 与 half 文档里「加速当前界面滚轮，<b>不影响快捷栏</b>」的口径一致，
     * 也避免了那种“改 {@code mouseWheelSensitivity}”方案会顺带把
     * 快捷栏与旁观者飞行速度一起放大的副作用。</p>
     *
     * @param delta 原始滚轮增量（可能带倍率符号、可能不足 1，例如平滑滚动模组的小步长）
     * @return 放大后的增量；不生效时原样返回
     */
    public static double scaleWheelDelta(double delta)
    {
        if (delta == 0.0D)
        {
            return delta;
        }

        int multiplier = getMalilibMultiplier();

        if (multiplier <= 1)
        {
            return delta;
        }

        Minecraft minecraft = Minecraft.getInstance();

        // 没有界面时 = 快捷栏 / 旁观者飞行速度那一条分支，一律不动
        if (minecraft == null || minecraft.screen == null)
        {
            return delta;
        }

        // 先记时间戳再返回：同一事件内后续的列表层会据此跳过自己的放大
        lastScaledWheelNanos = System.nanoTime();

        return delta * multiplier;
    }

    /** 本次滚轮事件是否刚刚被 {@link #scaleWheelDelta(double)} 放大过。 */
    private static boolean isWheelDeltaAlreadyScaled()
    {
        long last = lastScaledWheelNanos;

        return last != 0L && (System.nanoTime() - last) < WHEEL_EVENT_WINDOW_NANOS;
    }
}
