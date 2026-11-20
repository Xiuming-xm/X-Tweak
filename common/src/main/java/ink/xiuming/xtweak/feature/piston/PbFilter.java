package ink.xiuming.xtweak.feature.piston;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.core.BlockPos;

public final class PbFilter
{
    private static final int COORDINATE_LIMIT = 30000000;

    private PbFilter()
    {
    }

    public static boolean appliesTo(PbMode mode)
    {
        return mode != null && mode.isFilterMode();
    }

    public static PbFilterAxis axis()
    {
        Object value = PersonalConfig.PistonForceBreak.FILTER_AXIS.getOptionListValue();

        return value instanceof PbFilterAxis axis ? axis : PbFilterAxis.OFF;
    }

    public static PbFilterAdjust adjustTarget()
    {
        Object value = PersonalConfig.PistonForceBreak.FILTER_ADJUST.getOptionListValue();

        return value instanceof PbFilterAdjust adjust ? adjust : PbFilterAdjust.MAX;
    }

    public static int maxCoordinate()
    {
        return PersonalConfig.PistonForceBreak.FILTER_MAX_COORD.getIntegerValue();
    }

    public static int minCoordinate()
    {
        return PersonalConfig.PistonForceBreak.FILTER_MIN_COORD.getIntegerValue();
    }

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

        return value < max || value > min;
    }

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
