package ink.xiuming.xtweak.hud;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

public final class HudLayout
{
    public static final double MIN_SCALE = 0.5;

    public static final double MAX_SCALE = 4.0;

    private HudAnchor anchor;
    private double posX;
    private double posY;
    private double scale;

    public HudLayout(HudAnchor anchor, double posX, double posY, double scale)
    {
        this.anchor = anchor != null ? anchor : HudAnchor.TOP_LEFT;
        this.posX = clamp01(posX);
        this.posY = clamp01(posY);
        this.scale = clampScale(scale);
    }

    public static HudLayout defaultTopLeft()
    {
        return new HudLayout(HudAnchor.TOP_LEFT, 4.0 / 1920.0, 4.0 / 1080.0, 1.0);
    }

    public HudAnchor getAnchor()
    {
        return this.anchor;
    }

    public void setAnchor(HudAnchor anchor)
    {
        this.anchor = anchor != null ? anchor : HudAnchor.TOP_LEFT;
    }

    public double getPosX()
    {
        return this.posX;
    }

    public double getPosY()
    {
        return this.posY;
    }

    public double getScale()
    {
        return this.scale;
    }

    public void setScale(double scale)
    {
        this.scale = clampScale(scale);
    }

    public void setPosition(double posX, double posY)
    {
        this.posX = clamp01(posX);
        this.posY = clamp01(posY);
    }

    public void setFromRect(HudRect rect, int screenWidth, int screenHeight)
    {
        double sw = Math.max(1, screenWidth);
        double sh = Math.max(1, screenHeight);

        HudAnchor next = HudAnchor.forCenter(rect.centerX(), rect.centerY(), screenWidth, screenHeight);
        this.anchor = next;
        this.posX = clamp01((rect.x() + next.xFactor() * rect.width()) / sw);
        this.posY = clamp01((rect.y() + next.yFactor() * rect.height()) / sh);
    }

    public HudRect resolve(HudSize size, int screenWidth, int screenHeight)
    {
        double w = Math.max(0.0, size.width()) * this.scale;
        double h = Math.max(0.0, size.height()) * this.scale;
        double cx = this.posX * Math.max(1, screenWidth);
        double cy = this.posY * Math.max(1, screenHeight);

        return new HudRect(
                cx - this.anchor.xFactor() * w,
                cy - this.anchor.yFactor() * h,
                w,
                h);
    }

    public HudLayout copy()
    {
        return new HudLayout(this.anchor, this.posX, this.posY, this.scale);
    }

    public JsonObject toJson()
    {
        JsonObject obj = new JsonObject();
        obj.add("anchor", new JsonPrimitive(this.anchor.getId()));
        obj.add("posX", new JsonPrimitive(this.posX));
        obj.add("posY", new JsonPrimitive(this.posY));
        obj.add("scale", new JsonPrimitive(this.scale));

        return obj;
    }

    public static HudLayout fromJson(JsonElement element, HudLayout fallback)
    {
        HudLayout base = fallback != null ? fallback : defaultTopLeft();

        if (element == null || element.isJsonObject() == false)
        {
            return base.copy();
        }

        JsonObject obj = element.getAsJsonObject();
        HudAnchor anchor = HudAnchor.fromId(string(obj, "anchor"), base.anchor);
        double posX = number(obj, "posX", base.posX);
        double posY = number(obj, "posY", base.posY);
        double scale = number(obj, "scale", base.scale);

        return new HudLayout(anchor, posX, posY, scale);
    }

    private static String string(JsonObject obj, String key)
    {
        try
        {
            return obj.has(key) && obj.get(key).isJsonPrimitive()
                    ? obj.get(key).getAsString() : null;
        }
        catch (Exception ignored)
        {
            return null;
        }
    }

    private static double number(JsonObject obj, String key, double fallback)
    {
        try
        {
            return obj.has(key) && obj.get(key).isJsonPrimitive()
                    ? obj.get(key).getAsDouble() : fallback;
        }
        catch (Exception ignored)
        {
            return fallback;
        }
    }

    public static double clampScale(double scale)
    {
        if (Double.isNaN(scale))
        {
            return 1.0;
        }

        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
    }

    public static double clamp01(double value)
    {
        if (Double.isNaN(value))
        {
            return 0.0;
        }

        return Math.max(0.0, Math.min(1.0, value));
    }

    @Override
    public boolean equals(Object other)
    {
        if (this == other)
        {
            return true;
        }

        if (!(other instanceof HudLayout layout))
        {
            return false;
        }

        return this.anchor == layout.anchor
                && Double.compare(this.posX, layout.posX) == 0
                && Double.compare(this.posY, layout.posY) == 0
                && Double.compare(this.scale, layout.scale) == 0;
    }

    @Override
    public int hashCode()
    {
        int result = this.anchor.hashCode();
        result = 31 * result + Double.hashCode(this.posX);
        result = 31 * result + Double.hashCode(this.posY);
        result = 31 * result + Double.hashCode(this.scale);

        return result;
    }

    @Override
    public String toString()
    {
        return "HudLayout[" + this.anchor.getId()
                + ", " + String.format(java.util.Locale.ROOT, "%.4f/%.4f", this.posX, this.posY)
                + ", " + String.format(java.util.Locale.ROOT, "%.2fx", this.scale) + "]";
    }
}
