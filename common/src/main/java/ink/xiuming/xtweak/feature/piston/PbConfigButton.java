package ink.xiuming.xtweak.feature.piston;

import java.util.List;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import fi.dy.masa.malilib.config.ConfigType;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;
import ink.xiuming.xtweak.options.IConfigWithSettings;

/**
 * 配置行里的「按钮 + 可折叠子设置」。
 *
 * <h2>为什么需要自己造一个配置类型</h2>
 *
 * <p>malilib 0.27.20 的配置项里<b>没有</b> {@code ConfigButton}：只有布尔 / 整数 /
 * 字符串 / 下拉 / 热键等「带值」的类型。而「设置角点 1 为玩家位置」这种行需要一个
 * <b>点一下就执行</b>的按钮，同时它还要能像分组一样挂 X / Y / Z 三个子项
 * （{@link IConfigWithSettings} 的折叠展开由本工程的 GUI 统一处理）。</p>
 *
 * <p>所以这里做最小实现：继承 {@link ConfigBase}（这样保存 / 读取 / 缩进 / 分类 /
 * 故障标黄等既有链路都能把它当成普通配置项），不存任何值（按钮没有值），
 * 展开状态由 {@link IConfigWithSettings} 的字段保存。</p>
 *
 * <p>渲染侧在 {@code gui/XTweakWidgetConfigOption} 里按类型拦截：给本类单独画
 * 「标签 + 按钮 + 折叠箭头」，不再走 malilib 的按值类型分派。</p>
 */
public class PbConfigButton extends ConfigBase<PbConfigButton> implements IConfigWithSettings
{
    private final ImmutableList<IConfigBase> subSettings;
    private boolean expanded;
    private Runnable action = () -> { };

    public PbConfigButton(String name, String comment, List<IConfigBase> subSettings)
    {
        super(ConfigType.BOOLEAN, name, comment);
        this.subSettings = ImmutableList.copyOf(subSettings);
    }

    /** 设置「点击时执行什么」；返回自身便于链式调用。 */
    public PbConfigButton action(Runnable action)
    {
        if (action != null)
        {
            this.action = action;
        }

        return this;
    }

    /** 执行点击动作（由 GUI 的按钮回调调用）。 */
    public void runAction()
    {
        this.action.run();
    }

    @Override
    public PbConfigButton apply(String translationPrefix)
    {
        super.apply(translationPrefix);

        return this;
    }

    @Override
    public List<IConfigBase> getSubSettings()
    {
        return this.subSettings;
    }

    @Override
    public boolean isExpanded()
    {
        return this.expanded;
    }

    @Override
    public void setExpanded(boolean expanded)
    {
        this.expanded = expanded;
    }

    // ------------------------------------------------------------------
    // 按钮没有值：保存 / 读取 / 重置都是空操作，避免在配置里落一个无意义的值。
    // 展开状态不在这里保存（配置处理器统一用 expandedGroups 存）。
    // ------------------------------------------------------------------

    @Override
    public JsonElement getAsJsonElement()
    {
        return new JsonPrimitive(false);
    }

    @Override
    public void setValueFromJsonElement(JsonElement element)
    {
        // 按钮没有值，旧配置里即使有这一项也直接忽略。
    }

    @Override
    public boolean isModified()
    {
        return false;
    }

    @Override
    public void resetToDefault()
    {
        // 按钮没有默认值可重置
    }
}
