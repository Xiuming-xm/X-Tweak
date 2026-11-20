package ink.xiuming.xtweak.options;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import ink.xiuming.xtweak.gui.hud.HudEditScreen;
import ink.xiuming.xtweak.hud.HudLayout;

public class ConfigHudLayout extends ConfigActionButton
{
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
