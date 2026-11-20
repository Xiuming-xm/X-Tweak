package ink.xiuming.xtweak.hud;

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

    public String getId()
    {
        return this.id;
    }

    public double xFactor()
    {
        return this.xFactor;
    }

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

    public static HudAnchor forCenter(double centerX, double centerY, int screenWidth, int screenHeight)
    {
        double rx = centerX / Math.max(1, screenWidth);
        double ry = centerY / Math.max(1, screenHeight);
        int col = rx < 0.5 ? 0 : (rx > 0.5 ? 2 : 1);
        int row = ry < 0.5 ? 0 : (ry > 0.5 ? 2 : 1);

        return values()[row * 3 + col];
    }
}
