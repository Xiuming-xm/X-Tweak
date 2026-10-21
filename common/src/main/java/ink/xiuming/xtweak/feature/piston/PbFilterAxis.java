package ink.xiuming.xtweak.feature.piston;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * 「活塞强制破坏」的<b>坐标过滤轴</b>（配置项 {@code pistonForceBreakFilterAxis}）。
 *
 * <p>坐标过滤是在别人给的选区（MiniHUD 形状 / 投影当前选区）之上再切一刀：
 * 只处理某个坐标区间内的方块。它只有四个状态：关闭、X、Y、Z —— 轴本身不再分正负，
 * 正负含义交给「最大值 / 最小值」两个坐标表达：</p>
 *
 * <ul>
 *   <li>{@code 最小值 <= 最大值}：保留两者之间的方块（普通区间）；</li>
 *   <li>{@code 最小值 > 最大值}：<b>反选</b>，只保留两者之外的方块。</li>
 * </ul>
 *
 * <p>例如「最大值 = -1、最小值 = 1」会保留 {@code v < -1 || v > 1}，中间的 -1~1 全部不要。</p>
 */
public enum PbFilterAxis implements IConfigOptionListEntry
{
    OFF("off", "xtweak.config.value.pistonForceBreakFilterAxis.off"),
    X("x", "xtweak.config.value.pistonForceBreakFilterAxis.x"),
    Y("y", "xtweak.config.value.pistonForceBreakFilterAxis.y"),
    Z("z", "xtweak.config.value.pistonForceBreakFilterAxis.z");

    private final String value;
    private final String translationKey;

    PbFilterAxis(String value, String translationKey)
    {
        this.value = value;
        this.translationKey = translationKey;
    }

    @Override
    public String getStringValue()
    {
        return this.value;
    }

    @Override
    public String getDisplayName()
    {
        return StringUtils.translate(this.translationKey);
    }

    @Override
    public IConfigOptionListEntry cycle(boolean forward)
    {
        int id = this.ordinal();
        int next = forward ? id + 1 : id - 1;
        PbFilterAxis[] values = values();

        if (next >= values.length)
        {
            next = 0;
        }

        if (next < 0)
        {
            next = values.length - 1;
        }

        return values[next];
    }

    @Override
    public IConfigOptionListEntry fromString(String value)
    {
        for (PbFilterAxis axis : values())
        {
            if (axis.value.equals(value))
            {
                return axis;
            }
        }

        return this;
    }

    /** 坐标过滤是不是关着的（关着 = 不过滤，选区里所有方块都算通过）。 */
    public boolean isOff()
    {
        return this == OFF;
    }
}
