package ink.xiuming.xtweak.options;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import ink.xiuming.xtweak.gui.hud.HudEditScreen;
import ink.xiuming.xtweak.hud.HudLayout;

/**
 * 「HUD 布局」配置项 —— 一行标签 + 一个 <b>[编辑]</b> 按钮。
 *
 * <p>继承 {@link ConfigActionButton} 是为了复用配置界面已有的「标签 + 按钮 +
 * 折叠箭头」行渲染，不需要为它再加一个控件分支。它同时又是真正的数据项：
 * {@link #getAsJsonElement()} / {@link #setValueFromJsonElement} 会把
 * {@link HudLayout} 写进 / 读出 {@code config/xtweak.json}。</p>
 *
 * <p>配置行上<b>不显示任何坐标或摘要</b>，点按钮直接进全屏编辑界面拖动。</p>
 */
public class ConfigHudLayout extends ConfigActionButton
{
    /** 这个配置项对应的 {@link ink.xiuming.xtweak.hud.HudElement} id。 */
    private final String elementId;

    private final HudLayout defaultLayout;

    private HudLayout layout;

    public ConfigHudLayout(String name, String comment, String elementId, HudLayout defaultLayout)
    {
        super(name, comment, "xtweak.gui.button.hudEdit");

        this.elementId = elementId;
        this.defaultLayout = (defaultLayout != null ? defaultLayout : HudLayout.defaultTopLeft()).copy();
        this.layout = this.defaultLayout.copy();

        this.action(() -> HudEditScreen.open(this.elementId));
    }

    public String getElementId()
    {
        return this.elementId;
    }

    public HudLayout getLayout()
    {
        return this.layout;
    }

    public void setLayout(HudLayout layout)
    {
        this.layout = (layout != null ? layout : this.defaultLayout).copy();
    }

    public HudLayout getDefaultLayout()
    {
        return this.defaultLayout.copy();
    }

    @Override
    public ConfigHudLayout apply(String translationPrefix)
    {
        super.apply(translationPrefix);
        return this;
    }

    @Override
    public JsonElement getAsJsonElement()
    {
        JsonObject obj = this.layout.toJson();
        // 版本号留着以后做迁移；现在的读取逻辑不认识它也不会出错
        obj.addProperty("version", 1);

        return obj;
    }

    @Override
    public void setValueFromJsonElement(JsonElement element)
    {
        this.layout = HudLayout.fromJson(element, this.defaultLayout);
    }

    @Override
    public boolean isModified()
    {
        return this.layout.equals(this.defaultLayout) == false;
    }

    @Override
    public void resetToDefault()
    {
        this.layout = this.defaultLayout.copy();
    }
}
