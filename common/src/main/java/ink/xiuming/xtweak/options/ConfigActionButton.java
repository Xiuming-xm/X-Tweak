package ink.xiuming.xtweak.options;

import java.util.List;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import fi.dy.masa.malilib.config.ConfigType;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;

/**
 * 配置行里的「动作按钮 + 可选子设置」。
 *
 * <p>malilib 0.27.x 没有 ConfigButton，所以这里用一个不保存值的
 * {@link ConfigBase} 子类占位；渲染侧会识别这个类型，单独画
 * 「标签 + 按钮 + 折叠箭头」，不走 malilib 的按值分派。</p>
 *
 * <p>按钮文字由 {@code labelKey} 决定，和配置项自己的名字/说明分开：
 * 同一套动作可以在不同页面复用（复制、验证、清空、设置角点……）。</p>
 */
public class ConfigActionButton extends ConfigBase<ConfigActionButton> implements IConfigWithSettings
{
    private final ImmutableList<IConfigBase> subSettings;
    private final String labelKey;
    private boolean expanded;
    private Runnable action = () -> { };

    public ConfigActionButton(String name, String comment, String labelKey, List<IConfigBase> subSettings)
    {
        super(ConfigType.BOOLEAN, name, comment);
        this.labelKey = labelKey;
        this.subSettings = ImmutableList.copyOf(subSettings);
    }

    public ConfigActionButton(String name, String comment, String labelKey)
    {
        this(name, comment, labelKey, List.of());
    }

    /** 按钮上显示的文字（语言键，由 GUI 翻译）。 */
    public String getButtonLabelKey()
    {
        return this.labelKey;
    }

    /** 设置点击动作；返回自身便于链式调用。 */
    public ConfigActionButton action(Runnable action)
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
    public ConfigActionButton apply(String translationPrefix)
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
    // 按钮没有值：保存 / 读取 / 重置都是空操作。
    // ------------------------------------------------------------------

    @Override
    public JsonElement getAsJsonElement()
    {
        return new JsonPrimitive(false);
    }

    @Override
    public void setValueFromJsonElement(JsonElement element)
    {
        // 按钮没有值
    }

    @Override
    public boolean isModified()
    {
        return false;
    }

    @Override
    public void resetToDefault()
    {
        // 按钮没有默认值
    }
}
