package ink.xiuming.xtweak.hud;

/**
 * HUD 元素在屏幕上的矩形（GUI 坐标，double 精度）。
 *
 * <p>用 double 而不是 int，是为了让缩放和吸附计算不产生累计误差；
 * 真正画到屏幕上时再取整。</p>
 */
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
