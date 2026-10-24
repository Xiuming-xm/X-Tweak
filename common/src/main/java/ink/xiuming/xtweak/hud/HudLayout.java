package ink.xiuming.xtweak.hud;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * 一个 HUD 元素的位置 / 缩放配置。
 *
 * <h2>只存四样东西</h2>
 * <ul>
 *   <li>{@link HudAnchor} —— 元素上的哪个点被钉在屏幕比例位置上；</li>
 *   <li>{@code posX / posY} —— 这个点在屏幕上的位置，<b>0.0 ~ 1.0 的比例</b>；</li>
 *   <li>{@code scale} —— 整体缩放，1.0 = 100%。</li>
 * </ul>
 *
 * <p><b>不存像素，也不存宽高。</b>换分辨率时比例乘出来就是新像素，
 * 而尺寸永远由「内容实测大小 × scale」得到，所以同一份配置在 1920×1080、
 * 2560×1440、3440×1440 上相对位置一致，也不会出现「盒子变大了字没变」。</p>
 *
 * <p>锚点的实际作用有两个：换分辨率不跑偏，以及缩放时固定对边 ——
 * 例如锚在右上角的面板放大时向左长、右边缘不动，和 Windows 窗口缩放一致。</p>
 */
public final class HudLayout
{
    /** 缩放下限。 */
    public static final double MIN_SCALE = 0.5;

    /** 缩放上限。 */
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

    /**
     * 默认位置：左上角留一点点边距。
     *
     * <p>比例按 1080p 下约 4px 取（4 / 1920、4 / 1080），所以老用户升级后
     * 面板看起来还在原来的左上角附近，只是换分辨率时会跟着比例走。</p>
     */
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

    /**
     * 把「屏幕像素矩形」反算成「锚点 + 比例 + 缩放」。
     *
     * <p>拖动 / 缩放手柄结束后用这个把结果写回配置。锚点按元素中心相对屏幕中心
     * 的方位自动选择，所以下次缩放时「远离屏幕中心的那条边」保持不动。</p>
     *
     * <p>{@code rect} 的宽高必须已经包含 scale，否则反算出来的位置会对不上。</p>
     */
    public void setFromRect(HudRect rect, int screenWidth, int screenHeight)
    {
        double sw = Math.max(1, screenWidth);
        double sh = Math.max(1, screenHeight);

        HudAnchor next = HudAnchor.forCenter(rect.centerX(), rect.centerY(), screenWidth, screenHeight);
        this.anchor = next;
        this.posX = clamp01((rect.x() + next.xFactor() * rect.width()) / sw);
        this.posY = clamp01((rect.y() + next.yFactor() * rect.height()) / sh);
    }

    /**
     * 算出元素在屏幕上的像素矩形。
     */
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
