package ink.xiuming.xtweak.options;

import com.google.gson.JsonElement;

import ink.xiuming.xtweak.math.Curve;

/** 曲线配置：显示一个“编辑曲线”按钮，点开后在曲线编辑器里拖动节点。 */
public class ConfigCurve extends ConfigActionButton
{
    private final Curve defaultCurve;

    private Curve curve;

    public ConfigCurve(String name, String comment, Curve defaultCurve)
    {
        super(name, comment, "xtweak.gui.button.curveEdit");

        this.defaultCurve = (defaultCurve != null ? defaultCurve : Curve.defaultWallSpeed()).copy();
        this.curve = this.defaultCurve;
        this.action(() -> { });
        this.setExpanded(true);
    }

    public void toggleExpanded()
    {
        this.setExpanded(this.isExpanded() == false);
    }

    public Curve getCurve()
    {
        return this.curve.copy();
    }

    public void setCurve(Curve curve)
    {
        this.curve = (curve != null ? curve : this.defaultCurve).copy();
    }

    public Curve getDefaultCurve()
    {
        return this.defaultCurve.copy();
    }

    @Override
    public ConfigCurve apply(String translationPrefix)
    {
        super.apply(translationPrefix);
        return this;
    }

    @Override
    public JsonElement getAsJsonElement()
    {
        return this.curve.toJson();
    }

    @Override
    public void setValueFromJsonElement(JsonElement element)
    {
        this.curve = Curve.fromJson(element, this.defaultCurve);
    }

    @Override
    public boolean isModified()
    {
        return this.curve.equals(this.defaultCurve) == false;
    }

    @Override
    public void resetToDefault()
    {
        this.curve = this.defaultCurve;
    }
}
