package ink.xiuming.xtweak.hud;

public record HudSize(double width, double height)
{
    public static final HudSize EMPTY = new HudSize(0.0, 0.0);

    public boolean isEmpty()
    {
        return this.width <= 0.0 || this.height <= 0.0;
    }
}
