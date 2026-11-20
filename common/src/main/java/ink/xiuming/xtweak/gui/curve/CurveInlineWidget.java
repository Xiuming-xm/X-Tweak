package ink.xiuming.xtweak.gui.curve;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

import fi.dy.masa.malilib.render.GuiContext;
import ink.xiuming.xtweak.math.Curve;
import net.minecraft.client.Minecraft;
import ink.xiuming.xtweak.options.ConfigCurve;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import fi.dy.masa.malilib.gui.widgets.WidgetBase;

/** 内嵌在配置行里的曲线编辑器：约占 3 行高度，可折叠。 */
public class CurveInlineWidget extends WidgetBase
{
    private static final int COLOR_BG = 0xFF181818;
    private static final int COLOR_GRID = 0x22FFFFFF;
    private static final int COLOR_CURVE = 0xFFFFD24A;
    private static final int COLOR_POINT = 0xFFFFFFFF;
    private static final int COLOR_POINT_SELECTED = 0xFFFFD24A;
    private static final int COLOR_TEXT = 0xFFE0E0E0;
    private static final int COLOR_TEXT_DIM = 0xFF909090;
    private static final int COLOR_BUTTON = 0xFF303030;
    private static final int COLOR_BUTTON_HOVER = 0xFF505050;
    private static final int COLOR_BORDER = 0xFF505050;

    private static final int POINT_HIT = 6;

    private final ConfigCurve config;
    private final Deque<List<Curve.Point>> undo = new ArrayDeque<>();
    private final Deque<List<Curve.Point>> redo = new ArrayDeque<>();
    private List<Curve.Point> points;

    private int selected = -1;
    private List<Curve.Point> dragStart;
    private boolean dragging;

    private int graphX;
    private int graphY;
    private int graphW;
    private int graphH;

    public CurveInlineWidget(int x, int y, int width, int height, ConfigCurve config)
    {
        super(x, y, width, height);

        this.config = config;
        this.points = new ArrayList<>(config.getCurve().points());
        this.recalculateGraph();
    }

    private void recalculateGraph()
    {
        this.graphX = this.x + 4;
        this.graphY = this.y + 18;
        this.graphW = Math.max(20, this.width - 8);
        this.graphH = Math.max(10, this.height - 30);
    }

    @Override
    public void render(GuiContext ctx, int mouseX, int mouseY, boolean selected)
    {
        this.recalculateGraph();
        this.updateDragFromMouse(mouseX, mouseY);
        ctx.fill(this.x, this.y, this.x + this.width, this.y + this.height, COLOR_BG);
        this.drawBorder(ctx, this.x, this.y, this.x + this.width, this.y + this.height, COLOR_BORDER);

        this.drawButton(ctx, this.x + 4, this.y + 2, 34, 12,
                Component.translatable("xtweak.gui.curveEdit.undo").getString(), this.isMouseOverButton(mouseX, mouseY, 4));
        this.drawButton(ctx, this.x + 40, this.y + 2, 34, 12,
                Component.translatable("xtweak.gui.curveEdit.redo").getString(), this.isMouseOverButton(mouseX, mouseY, 40));
        this.drawButton(ctx, this.x + 76, this.y + 2, 34, 12,
                Component.translatable("xtweak.gui.curveEdit.resetShort").getString(), this.isMouseOverButton(mouseX, mouseY, 76));

        final String info = String.format(Locale.ROOT, "%s  %.2f/%.2f",
                Component.translatable("xtweak.gui.curveEdit.points").getString(),
                this.selected >= 0 && this.selected < this.points.size() ? this.points.get(this.selected).x() : 0.0D,
                this.selected >= 0 && this.selected < this.points.size() ? this.points.get(this.selected).y() : 0.0D);
        ctx.drawString(this.textRenderer, info, this.x + this.width - 96, this.y + 4, COLOR_TEXT_DIM);

        this.drawGraph(ctx);

        final String hint = Component.translatable("xtweak.gui.curveEdit.inlineHint").getString();
        ctx.drawString(this.textRenderer, hint, this.x + 4, this.y + this.height - 10, COLOR_TEXT_DIM);
    }

    private void drawGraph(GuiContext ctx)
    {
        for (int i = 0; i <= 4; i++)
        {
            final int gx = this.graphX + this.graphW * i / 4;
            final int gy = this.graphY + this.graphH * i / 4;
            ctx.fill(gx, this.graphY, gx + 1, this.graphY + this.graphH, COLOR_GRID);
            ctx.fill(this.graphX, gy, this.graphX + this.graphW, gy + 1, COLOR_GRID);
        }

        final Curve curve = new Curve(this.points);
        float px = Float.NaN;
        float py = Float.NaN;
        // 采样密度跟着控件像素宽度走：太稀会看到折线，太密会产生大量长度 <1px 的碎段。
        final int steps = Math.max(32, Math.min(240, this.graphW * 2));

        for (int i = 0; i <= steps; i++)
        {
            final double x = i / (double) steps;
            // 用浮点屏幕坐标画线：整数坐标 + 逐像素直线会形成像素台阶（波浪感）。
            final float sx = this.graphX + (float) (x * this.graphW);
            final float sy = this.graphY + this.graphH - (float) (curve.evaluate(x) * this.graphH);

            if (Float.isNaN(px) == false)
            {
                this.drawLine(ctx, px, py, sx, sy, 1, COLOR_CURVE);
            }

            px = sx;
            py = sy;
        }

        for (int i = 0; i < this.points.size(); i++)
        {
            final Curve.Point point = this.points.get(i);
            final int sx = this.toScreenX(point.x());
            final int sy = this.toScreenY(point.y());
            final int color = i == this.selected ? COLOR_POINT_SELECTED : COLOR_POINT;
            ctx.fill(sx - 3, sy - 3, sx + 4, sy + 4, 0xFF000000);
            ctx.fill(sx - 2, sy - 2, sx + 3, sy + 3, color);
        }
    }

    private void drawButton(GuiContext ctx, int x, int y, int width, int height, String label, boolean hover)
    {
        ctx.fill(x, y, x + width, y + height, hover ? COLOR_BUTTON_HOVER : COLOR_BUTTON);
        ctx.drawString(this.textRenderer, label, x + 3, y + 2, COLOR_TEXT);
    }

    private boolean isMouseOverButton(int mouseX, int mouseY, int offsetX)
    {
        return mouseX >= this.x + offsetX && mouseX <= this.x + offsetX + 34
                && mouseY >= this.y + 2 && mouseY <= this.y + 14;
    }

    private void drawBorder(GuiContext ctx, int left, int top, int right, int bottom, int color)
    {
        ctx.fill(left, top, right, top + 1, color);
        ctx.fill(left, bottom - 1, right, bottom, color);
        ctx.fill(left, top, left + 1, bottom, color);
        ctx.fill(right - 1, top, right, bottom, color);
    }

    /**
     * 一次 fill 画一条任意角度的直线（旋转矩形），并在两侧各叠一条半透明细线做柔化，
     * 减少 1px 斜线在无抗锯齿 GUI 里的“像素台阶”观感。
     */
    private void drawLine(GuiContext ctx, float x0, float y0, float x1, float y1, int thickness, int color)
    {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float length = (float) Math.sqrt(dx * dx + dy * dy);

        if (length < 0.01F)
        {
            return;
        }

        int pixels = Math.max(1, (int) Math.ceil(length));
        org.joml.Matrix3x2fStack pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(x0, y0);
        pose.rotate((float) Math.atan2(dy, dx));
        ctx.fill(0, 0, pixels, thickness, color);

        if (thickness <= 1)
        {
            int halo = withAlpha(color, 0.35F);
            ctx.fill(0, -1, pixels, 0, halo);
            ctx.fill(0, 1, pixels, 2, halo);
        }

        pose.popMatrix();
    }

    private static int withAlpha(int color, float factor)
    {
        int alpha = (color >>> 24) & 0xFF;
        alpha = Math.max(0, Math.min(255, (int) (alpha * factor)));

        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private int toScreenX(double value)
    {
        return this.graphX + (int) Math.round(value * this.graphW);
    }

    private int toScreenY(double value)
    {
        return this.graphY + this.graphH - (int) Math.round(value * this.graphH);
    }

    private double toCurveX(double screenX)
    {
        return Math.max(0.0D, Math.min(1.0D, (screenX - this.graphX) / (double) this.graphW));
    }

    private double toCurveY(double screenY)
    {
        return Math.max(0.0D, Math.min(1.0D,
                (this.graphY + this.graphH - screenY) / (double) this.graphH));
    }

    /**
     * 拖动兜底：内嵌控件的 onMouseDragged/onMouseReleased 不一定会被 malilib 的列表派发到，
     * 所以每帧用当前鼠标位置 + 左键状态直接移动选中的节点，保证「按住节点拖动」一定生效。
     */
    private void updateDragFromMouse(int mouseX, int mouseY)
    {
        final Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null)
        {
            return;
        }

        if (this.dragging == false)
        {
            if (ink.xiuming.xtweak.util.MouseButtons.isLeftDown() == false || this.inGraph(mouseX, mouseY) == false)
            {
                return;
            }

            final int hit = this.pointAt(mouseX, mouseY);

            if (hit < 0)
            {
                return;
            }

            this.selected = hit;
            this.dragStart = this.copyPoints();
            this.dragging = true;
        }
        else if (ink.xiuming.xtweak.util.MouseButtons.isLeftDown() == false)
        {
            this.dragging = false;

            if (this.dragStart != null && this.dragStart.equals(this.points) == false)
            {
                this.undo.push(this.dragStart);
                this.redo.clear();
            }

            this.dragStart = null;
            return;
        }

        if (this.selected < 0 || this.selected >= this.points.size())
        {
            return;
        }

        final Curve.Point moved = new Curve.Point(this.toCurveX(mouseX), this.toCurveY(mouseY));
        final Curve.Point current = this.points.get(this.selected);

        if (moved.x() == current.x() && moved.y() == current.y())
        {
            return;
        }

        this.points.set(this.selected, moved);
        this.sortPoints();
        this.selected = this.indexOfClosest(moved.x(), moved.y());
        this.commit();
    }

    @Override
    public boolean onMouseClicked(MouseButtonEvent click, boolean doubleClick)
    {
        final int mx = (int) click.x();
        final int my = (int) click.y();

        if (this.inGraph(mx, my) == false)
        {
            return false;
        }

        if (this.isMouseOverButton(mx, my, 4))
        {
            this.undo();
            return true;
        }

        if (this.isMouseOverButton(mx, my, 40))
        {
            this.redo();
            return true;
        }

        if (this.isMouseOverButton(mx, my, 76))
        {
            this.reset();
            return true;
        }

        final int hit = this.pointAt(mx, my);

        if (click.button() == 1)
        {
            if (hit >= 0 && this.points.size() > 2)
            {
                this.snapshot();
                this.points.remove(hit);
                this.selected = -1;
                this.commit();
            }

            return true;
        }

        if (hit >= 0)
        {
            this.selected = hit;
            this.dragStart = this.copyPoints();
            this.dragging = true;
        }
        else
        {
            this.snapshot();
            this.points.add(new Curve.Point(this.toCurveX(mx), this.toCurveY(my)));
            this.sortPoints();
            this.selected = this.indexOfClosest(this.toCurveX(mx), this.toCurveY(my));
            this.commit();
        }

        return true;
    }

    @Override
    public boolean onMouseDragged(MouseButtonEvent click, double dragX, double dragY)
    {
        if (this.dragging == false || this.selected < 0 || this.selected >= this.points.size())
        {
            return false;
        }

        this.points.set(this.selected, new Curve.Point(this.toCurveX(click.x()), this.toCurveY(click.y())));
        this.sortPoints();
        this.selected = this.indexOfClosest(this.toCurveX(click.x()), this.toCurveY(click.y()));
        this.commit();
        return true;
    }

    @Override
    public void onMouseReleased(MouseButtonEvent click)
    {
        if (this.dragging)
        {
            this.dragging = false;

            if (this.dragStart != null && this.dragStart.equals(this.points) == false)
            {
                this.undo.push(this.dragStart);
                this.redo.clear();
            }

            this.dragStart = null;
        }
    }

    private boolean inGraph(int mx, int my)
    {
        return mx >= this.graphX - 2 && mx <= this.graphX + this.graphW + 2
                && my >= this.y && my <= this.y + this.height;
    }

    private int pointAt(int mx, int my)
    {
        for (int i = 0; i < this.points.size(); i++)
        {
            final Curve.Point point = this.points.get(i);
            final int dx = this.toScreenX(point.x()) - mx;
            final int dy = this.toScreenY(point.y()) - my;

            if (dx * dx + dy * dy <= POINT_HIT * POINT_HIT)
            {
                return i;
            }
        }

        return -1;
    }

    private void sortPoints()
    {
        this.points.sort(Comparator.comparingDouble(Curve.Point::x));
    }

    private int indexOfClosest(double x, double y)
    {
        int best = 0;
        double bestDistance = Double.MAX_VALUE;

        for (int i = 0; i < this.points.size(); i++)
        {
            final Curve.Point point = this.points.get(i);
            final double dx = point.x() - x;
            final double dy = point.y() - y;
            final double distance = dx * dx + dy * dy;

            if (distance < bestDistance)
            {
                bestDistance = distance;
                best = i;
            }
        }

        return best;
    }

    private List<Curve.Point> copyPoints()
    {
        return new ArrayList<>(this.points);
    }

    private void snapshot()
    {
        this.undo.push(this.copyPoints());
        this.redo.clear();

        while (this.undo.size() > 64)
        {
            this.undo.removeLast();
        }
    }

    private void undo()
    {
        if (this.undo.isEmpty())
        {
            return;
        }

        this.redo.push(this.copyPoints());
        this.points = new ArrayList<>(this.undo.pop());
        this.selected = -1;
        this.commit();
    }

    private void redo()
    {
        if (this.redo.isEmpty())
        {
            return;
        }

        this.undo.push(this.copyPoints());
        this.points = new ArrayList<>(this.redo.pop());
        this.selected = -1;
        this.commit();
    }

    private void reset()
    {
        this.snapshot();
        this.points = new ArrayList<>(this.config.getDefaultCurve().points());
        this.selected = -1;
        this.commit();
    }

    private void commit()
    {
        this.config.setCurve(new Curve(this.points));
    }
}
