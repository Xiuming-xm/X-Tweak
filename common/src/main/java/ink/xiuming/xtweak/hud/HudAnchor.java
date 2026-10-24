package ink.xiuming.xtweak.hud;

/**
 * HUD 元素的锚点 —— 决定「元素上的哪一个点」被钉在屏幕的比例位置上。
 *
 * <p>锚点不是给玩家看的装饰，它解决两件事：</p>
 * <ol>
 *   <li><b>换分辨率不跑偏</b>：{@code posX/posY} 存的是 0~1 的比例，乘以屏幕宽高得到像素；
 *       锚在右上角的元素永远贴着右上角，不会因为屏幕变宽而跑到中间。</li>
 *   <li><b>缩放方向正确</b>：锚在右边时，元素变大向左长、右边缘不动，和 Windows 窗口缩放一致。</li>
 * </ol>
 *
 * <p>九个取值就是「左上 / 上中 / 右上 / 左中 / 居中 / 右中 / 左下 / 下中 / 右下」。
 * 拖动结束后按元素中心离屏幕中心的方位自动选一个，不要求玩家理解这个概念。</p>
 */
public enum HudAnchor
{
    TOP_LEFT("top_left", 0.0, 0.0),
    TOP_CENTER("top_center", 0.5, 0.0),
    TOP_RIGHT("top_right", 1.0, 0.0),
    CENTER_LEFT("center_left", 0.0, 0.5),
    CENTER("center", 0.5, 0.5),
    CENTER_RIGHT("center_right", 1.0, 0.5),
    BOTTOM_LEFT("bottom_left", 0.0, 1.0),
    BOTTOM_CENTER("bottom_center", 0.5, 1.0),
    BOTTOM_RIGHT("bottom_right", 1.0, 1.0);

    private final String id;
    private final double xFactor;
    private final double yFactor;

    HudAnchor(String id, double xFactor, double yFactor)
    {
        this.id = id;
        this.xFactor = xFactor;
        this.yFactor = yFactor;
    }

    /** 存盘用的稳定字符串（小写下划线，不随语言变）。 */
    public String getId()
    {
        return this.id;
    }

    /** 0 = 左边，0.5 = 水平居中，1 = 右边。 */
    public double xFactor()
    {
        return this.xFactor;
    }

    /** 0 = 上边，0.5 = 垂直居中，1 = 下边。 */
    public double yFactor()
    {
        return this.yFactor;
    }

    public static HudAnchor fromId(String id, HudAnchor fallback)
    {
        if (id != null)
        {
            for (HudAnchor anchor : values())
            {
                if (anchor.id.equalsIgnoreCase(id))
                {
                    return anchor;
                }
            }
        }

        return fallback != null ? fallback : TOP_LEFT;
    }

    /**
     * 按元素中心在屏幕上的位置选锚点。
     *
     * <p>只有中心严格落在中线附近（±0）时才用 *_CENTER；实际拖动时中心很少正好在 0.5，
     * 所以绝大多数情况会落到四个角或四条边，符合直觉。</p>
     */
    public static HudAnchor forCenter(double centerX, double centerY, int screenWidth, int screenHeight)
    {
        double rx = centerX / Math.max(1, screenWidth);
        double ry = centerY / Math.max(1, screenHeight);
        int col = rx < 0.5 ? 0 : (rx > 0.5 ? 2 : 1);
        int row = ry < 0.5 ? 0 : (ry > 0.5 ? 2 : 1);

        return values()[row * 3 + col];
    }
}
