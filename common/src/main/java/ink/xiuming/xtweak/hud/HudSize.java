package ink.xiuming.xtweak.hud;

/**
 * HUD 元素在<b>未缩放</b>时的内容尺寸（GUI 像素）。
 *
 * <p>面板的尺寸完全由内容算出来，不存配置 —— 这是「整体缩放」方案的前提：
 * 先量出内容多大，再乘 {@link HudLayout#getScale()}，字号、行距、底板一起变。</p>
 */
public record HudSize(double width, double height)
{
    public static final HudSize EMPTY = new HudSize(0.0, 0.0);

    public boolean isEmpty()
    {
        return this.width <= 0.0 || this.height <= 0.0;
    }
}
