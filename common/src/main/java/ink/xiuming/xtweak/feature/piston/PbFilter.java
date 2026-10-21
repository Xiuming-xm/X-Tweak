package ink.xiuming.xtweak.feature.piston;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.core.BlockPos;

/**
 * 「活塞强制破坏」的<b>坐标过滤</b> —— 在选区之上按某个坐标轴再切一刀。
 *
 * <h2>过滤语义（允许反选）</h2>
 *
 * <p>只看 {@link PbFilterAxis} 选中的那一根轴上的坐标 {@code v}，再比较
 * 「过滤坐标最大值」与「过滤坐标最小值」：</p>
 *
 * <ul>
 *   <li>{@code 最小值 <= 最大值}：保留 {@code v >= 最小值 && v <= 最大值}；</li>
 *   <li>{@code 最小值 > 最大值}：<b>反选</b>，保留 {@code v < 最大值 || v > 最小值}。</li>
 * </ul>
 *
 * <p>反选是给「先破外围、留中间」这种用法准备的：例如最大值 = -1、最小值 = 1，
 * 等价于保留 {@code v < -1 || v > 1}，中间 -1~1 全部跳过。</p>
 *
 * <h2>只对两个模式生效</h2>
 *
 * <p>坐标过滤是「在别人给的选区上再切一刀」的辅助工具，只在 MiniHUD / 投影模式下有意义；
 * 角点模式本来就是自己框出来的。是否适用由 {@link #appliesTo(PbMode)} 判断。</p>
 *
 * <h2>为什么平移用两个热键、作用于「当前调整目标」</h2>
 *
 * <p>最大值 / 最小值各有一个坐标，如果各配一对键就是四个热键。现在收敛成两个：
 * 「增加过滤坐标 / 降低过滤坐标」只作用于 {@link PbFilterAdjust} 选中的那一端，
 * 热键显示名固定，行为跟着下拉走。</p>
 */
public final class PbFilter
{
    /** 过滤坐标的允许范围（与配置项的区间一致）。 */
    private static final int COORDINATE_LIMIT = 30000000;

    private PbFilter()
    {
    }

    /** 坐标过滤是否适用于这个模式（只有 MiniHUD / 投影模式适用）。 */
    public static boolean appliesTo(PbMode mode)
    {
        return mode != null && mode.isFilterMode();
    }

    /** 当前选中的过滤轴（配置值异常时按「关闭」处理，绝不让过滤逻辑抛异常）。 */
    public static PbFilterAxis axis()
    {
        Object value = PersonalConfig.PistonForceBreak.FILTER_AXIS.getOptionListValue();

        return value instanceof PbFilterAxis axis ? axis : PbFilterAxis.OFF;
    }

    /** 当前「增加 / 降低过滤坐标」作用于哪一端（配置值异常时按最大值处理）。 */
    public static PbFilterAdjust adjustTarget()
    {
        Object value = PersonalConfig.PistonForceBreak.FILTER_ADJUST.getOptionListValue();

        return value instanceof PbFilterAdjust adjust ? adjust : PbFilterAdjust.MAX;
    }

    /** 过滤坐标最大值（世界坐标）。 */
    public static int maxCoordinate()
    {
        return PersonalConfig.PistonForceBreak.FILTER_MAX_COORD.getIntegerValue();
    }

    /** 过滤坐标最小值（世界坐标）。 */
    public static int minCoordinate()
    {
        return PersonalConfig.PistonForceBreak.FILTER_MIN_COORD.getIntegerValue();
    }

    /**
     * 这一格是否通过坐标过滤。
     *
     * <p>轴为「关闭」时恒为 true（不裁任何东西）。</p>
     */
    public static boolean passes(BlockPos pos)
    {
        if (pos == null)
        {
            return false;
        }

        PbFilterAxis axis = axis();

        if (axis.isOff())
        {
            return true;
        }

        int value = switch (axis)
        {
            case X -> pos.getX();
            case Y -> pos.getY();
            case Z -> pos.getZ();
            case OFF -> 0;
        };

        int max = maxCoordinate();
        int min = minCoordinate();

        if (min <= max)
        {
            return value >= min && value <= max;
        }

        // 反选：最小值大于最大值时只保留区间外
        return value < max || value > min;
    }

    /**
     * 把「当前调整目标」的坐标加 / 减 {@code delta} 格（热键 ±1 用）。
     *
     * <p>轴为「关闭」时不做任何事并记一条一次性日志：玩家绑了键却没选轴，
     * 按下去「没反应」是最难排查的体验。</p>
     *
     * @return true = 真的改了一个坐标；false = 当前没有选过滤轴
     */
    public static boolean move(int delta)
    {
        PbFilterAxis axis = axis();

        if (axis.isOff())
        {
            XtweakLog.once("pistonForceBreak.filter.off", "活塞强制破坏", "坐标过滤",
                    "坐标过滤轴是「关闭」，调整热键不生效；先选 X / Y / Z 其中一个轴");

            return false;
        }

        if (adjustTarget() == PbFilterAdjust.MAX)
        {
            setMaxCoordinate(clamp(maxCoordinate() + delta));
        }
        else
        {
            setMinCoordinate(clamp(minCoordinate() + delta));
        }

        return true;
    }

    private static void setMaxCoordinate(int value)
    {
        PersonalConfig.PistonForceBreak.FILTER_MAX_COORD.setIntegerValue(value);
    }

    private static void setMinCoordinate(int value)
    {
        PersonalConfig.PistonForceBreak.FILTER_MIN_COORD.setIntegerValue(value);
    }

    private static int clamp(int value)
    {
        return Math.max(-COORDINATE_LIMIT, Math.min(COORDINATE_LIMIT, value));
    }
}
