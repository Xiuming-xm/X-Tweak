package ink.xiuming.xtweak.options;

import java.util.List;

import fi.dy.masa.malilib.config.IConfigBase;

/**
 * 「需要前置模组」的开关 + 热键 + 子设置。
 *
 * <p>行为（对应需求：<i>某些依赖模组的不能写强依赖，没有模组就变红且不允许开启</i>）：</p>
 * <ol>
 *   <li><b>变红</b>：{@link #getConfigGuiDisplayName()} 前置缺失时前缀 {@code §c}
 *       （malilib 的 {@code WidgetConfigOption.addConfigOption()} 直接把这个字符串交给
 *       {@code addLabel(...)} 渲染，原版字体渲染器会解析格式码）。</li>
 *   <li><b>禁止开启</b>：{@link #setBooleanValue(boolean)} 在前置缺失时把任何 {@code true}
 *       都压成 {@code false}。malilib 的按钮走 {@code ConfigButtonBoolean.toggleBooleanValue()}
 *       → {@code IConfigBoolean.toggleBooleanValue()} 默认实现
 *       → {@code setBooleanValue(!getBooleanValue())}，热键走 {@code KeyCallbackToggleBoolean}
 *       → 同样走 {@code toggleBooleanValue()}，所以这一个覆写就能同时管住界面按钮和热键。</li>
 *   <li><b>兜底不生效</b>：{@link #getBooleanValue()} 前置缺失时恒返回 {@code false} ——
 *       即使用户先开启、之后卸载了前置，功能也不会再跑。</li>
 *   <li><b>说明原因</b>：{@link #getComment()} 追加一行红字告诉用户缺哪个模组
 *       （malilib 悬停提示用的就是 {@code config.getComment()}，见
 *       {@code WidgetConfigOption.addConfigOption()} 第 140-155 行）。</li>
 * </ol>
 */
public class ConfigBooleanHotkeyedRequired extends ConfigBooleanHotkeyedWithSettings
{
    private final String[] requiredMods;

    public ConfigBooleanHotkeyedRequired(String name, boolean defaultValue, String defaultHotkey,
            List<IConfigBase> subSettings, String comment, String... requiredMods)
    {
        super(name, defaultValue, defaultHotkey, subSettings, comment);
        this.requiredMods = requiredMods != null ? requiredMods.clone() : new String[0];
    }

    public String[] getRequiredMods()
    {
        return this.requiredMods.clone();
    }

    public boolean isRequirementSatisfied()
    {
        return ModRequirements.areAllLoaded(this.requiredMods);
    }

    public String getMissingModsString()
    {
        return ModRequirements.joinMissing(this.requiredMods);
    }

    @Override
    public boolean getBooleanValue()
    {
        return this.isRequirementSatisfied() && super.getBooleanValue();
    }

    @Override
    public void setBooleanValue(boolean value)
    {
        // 前置缺失时任何“开启”请求都压成 false，界面按钮会自己弹回去
        super.setBooleanValue(value && this.isRequirementSatisfied());
    }

    @Override
    public String getConfigGuiDisplayName()
    {
        String name = super.getConfigGuiDisplayName();

        if (this.isRequirementSatisfied())
        {
            return name;
        }

        // §c = 红色；字体渲染器会跳过格式码，所以不会影响标签宽度计算
        return "§c" + name;
    }

    @Override
    public String getComment()
    {
        String comment = super.getComment();

        if (this.isRequirementSatisfied())
        {
            return comment;
        }

        String warning = "§c⚠ 缺少前置模组：" + this.getMissingModsString() + "，安装后才能开启此项";

        return (comment == null || comment.isEmpty()) ? warning : comment + "\n" + warning;
    }
}
