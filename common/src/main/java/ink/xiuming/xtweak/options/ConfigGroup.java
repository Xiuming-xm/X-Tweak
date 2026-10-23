package ink.xiuming.xtweak.options;

import java.util.List;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import fi.dy.masa.malilib.config.ConfigType;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;

/**
 * 纯分组行：只显示标题和折叠箭头，<b>没有开关</b>。
 *
 * <p>用于「采集类型」这类只是把若干独立开关收在一起的场景：
 * 它不应该再额外提供一个总开关，否则用户会以为关掉分组就等于关掉所有子项。</p>
 */
public class ConfigGroup extends ConfigBase<ConfigGroup> implements IConfigWithSettings
{
    private final ImmutableList<IConfigBase> subSettings;
    private boolean expanded;

    public ConfigGroup(String name, String comment, List<IConfigBase> subSettings)
    {
        super(ConfigType.BOOLEAN, name, comment);
        this.subSettings = ImmutableList.copyOf(subSettings);
    }

    @Override
    public ConfigGroup apply(String translationPrefix)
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
    // 分组没有值：保存 / 读取 / 重置都是空操作。
    // ------------------------------------------------------------------

    @Override
    public JsonElement getAsJsonElement()
    {
        return new JsonPrimitive(false);
    }

    @Override
    public void setValueFromJsonElement(JsonElement element)
    {
        // 分组没有值
    }

    @Override
    public boolean isModified()
    {
        return false;
    }

    @Override
    public void resetToDefault()
    {
        // 分组没有默认值
    }
}
