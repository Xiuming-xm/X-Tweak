package ink.xiuming.xtweak.feature.piston;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * 「自动活塞强制破坏」的<b>选区模式</b>（配置项 {@code pistonForceBreakMode}）。
 *
 * <p>手动单格已经是<b>独立功能</b>（{@code manualPistonForceBreak}），不再出现在这里的
 * 下拉里 —— 它只有「准星指着的那一格」一种行为，没有区域可选。</p>
 *
 * <h2>三个模式各自解决什么问题</h2>
 *
 * <ul>
 *   <li>{@link #CORNER}（默认）—— <b>角点</b>：用两个角点框出一个长方体。
 *       不依赖任何别的模组，是唯一「装好本模组就能用」的批量选区。</li>
 *   <li>{@link #MINIHUD} —— <b>MiniHUD 形状</b>：只认名字以 {@code PB} 开头的形状。
 *       没装 MiniHUD 时该模式不可用（见 {@link PbCompat}）。</li>
 *   <li>{@link #LITEMATICA} —— <b>投影当前选区</b>：取 Litematica 当前选区的子区域盒。
 *       没装 Litematica 时该模式不可用。</li>
 * </ul>
 *
 * <h2>为什么把「不可用」直接体现在显示名里</h2>
 *
 * <p>malilib 的下拉框没有「某一档置灰」的公开能力（{@code ConfigVisibility} 只能整行显隐、
 * {@code ConfigAvailability} 只能整行禁用），而模式下拉本身必须保持可切换 ——
 * 否则玩家在没装 MiniHUD 的机器上选中了 MiniHUD，就再也切不回角点模式了。
 * 所以这里用最小侵入的做法：<b>不可用的模式在显示名后面缀一个「未安装」</b>，
 * 下拉框展开时一眼能看出来；真正的执行层再兜一道（{@link PbRegions} 返回「无区域」）。</p>
 *
 * <p>显示名走语言文件 {@code xtweak.config.value.pistonForceBreakMode.*}（中英各一份），
 * 存储值保持小写下划线。</p>
 */
public enum PbMode implements IConfigOptionListEntry
{
    CORNER("corner", "xtweak.config.value.pistonForceBreakMode.corner"),
    LITEMATICA("litematica", "xtweak.config.value.pistonForceBreakMode.litematica");

    /** 显示名后面的「未安装」后缀（只在当前模式依赖的模组不在场时出现）。 */
    private static final String UNAVAILABLE_SUFFIX_KEY =
            "xtweak.config.value.pistonForceBreakMode.unavailableSuffix";

    private final String value;
    private final String translationKey;

    PbMode(String value, String translationKey)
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
        String name = StringUtils.translate(this.translationKey);

        if (this.isAvailable() == false)
        {
            return name + StringUtils.translate(UNAVAILABLE_SUFFIX_KEY);
        }

        return name;
    }

    @Override
    public IConfigOptionListEntry cycle(boolean forward)
    {
        int id = this.ordinal();
        int next = forward ? id + 1 : id - 1;
        PbMode[] values = values();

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
        for (PbMode mode : values())
        {
            if (mode.value.equals(value))
            {
                return mode;
            }
        }

        return this;
    }

    /**
     * 本模式是不是「坐标过滤」适用的模式。
     *
     * <p>坐标过滤是在别人给的选区上再切一刀的辅助工具，只有
     * {@link #MINIHUD} / {@link #LITEMATICA} 用得到；角点本来就是自己框出来的。</p>
     */
    public boolean isFilterMode()
    {
        return this == LITEMATICA;
    }

    /** 本模式当前是否可用（只对两个软依赖模式有判断，角点恒为可用）。 */
    public boolean isAvailable()
    {
        return switch (this)
        {
            case LITEMATICA -> PbCompat.hasLitematica();
            case CORNER -> true;
        };
    }
}
