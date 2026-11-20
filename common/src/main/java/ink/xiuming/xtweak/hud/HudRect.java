package ink.xiuming.xtweak.hud;

public record HudRect(double x, double y, double width, double height)
{
    public double right()
    {
        return this.x + this.width;
    }

    public double bottom()
    {
        return this.y + this.height;
    }

    public double centerX()
    {
        return this.x + this.width / 2.0;
    }

    public double centerY()
    {
        return this.y + this.height / 2.0;
    }

    public boolean contains(double px, double py)
    {
        return px >= this.x && px <= this.right() && py >= this.y && py <= this.bottom();
    }
}
