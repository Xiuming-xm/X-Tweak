package ink.xiuming.xtweak.gui.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.config.XTweakConfigHandler;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.hud.AlignmentTargets;
import ink.xiuming.xtweak.hud.HudEditSession;
import ink.xiuming.xtweak.hud.HudElement;
import ink.xiuming.xtweak.hud.HudElementRegistry;
import ink.xiuming.xtweak.hud.HudHotkeys;
import ink.xiuming.xtweak.hud.HudLayout;
import ink.xiuming.xtweak.hud.HudRect;
import ink.xiuming.xtweak.hud.HudRenderer;
import ink.xiuming.xtweak.hud.HudSize;
import ink.xiuming.xtweak.hud.HudSnap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * HUD 位置 / 缩放的<b>全屏编辑界面</b>。
 *
 * <h2>交互</h2>
 * <ul>
 *   <li>拖组件主体 —— 移动，任意边 / 中线吸附；</li>
 *   <li>拖 8 个手柄 —— 等比缩放（对边固定，和 Windows 窗口缩放一致）；</li>
 *   <li>滚轮 —— 缩放；</li>
 *   <li>方向键 / Shift+方向键 —— 1px / 10px 微调；</li>
 *   <li>按住 Alt（可在「通用」页改键）—— 临时关闭吸附；</li>
 *   <li>R / Ctrl+Z / G / L / V —— 重置 / 撤销 / 网格 / 对齐线 / 原版参考框；</li>
 *   <li>ESC —— <b>保存并退出</b>（不可改键）。</li>
 * </ul>
 *
 * <p>不暂停游戏、不模糊背景、相机不跟随鼠标 —— 打开的是原版 Screen，
 * 鼠标自然脱离锁定，指针是独立的。</p>
 */
public final class HudEditScreen extends Screen
{
    private static final int COLOR_DIM = 0x33000000;
    private static final int COLOR_GRID = 0x14FFFFFF;
    private static final int COLOR_GRID_MAJOR = 0x28FFFFFF;
    private static final int COLOR_CENTER = 0x40FFFFFF;
    private static final int COLOR_SELECT = 0xFFFFD24A;
    private static final int COLOR_HANDLE = 0xFFFFFFFF;
    private static final int COLOR_HANDLE_HOVER = 0xFFFFF3B0;
    private static final int COLOR_HANDLE_BORDER = 0xFF202020;
    private static final int COLOR_VANILLA = 0x7000E5FF;
    private static final int COLOR_OTHER = 0x50FFFFFF;
    private static final int COLOR_GUIDE = 0xFFFF4FD8;
    private static final int COLOR_TEXT = 0xFFFFFFFF;
    private static final int COLOR_TEXT_DIM = 0xFFB0B0B0;

    private static final double HANDLE_HIT = 5.0;
    private static final int HANDLE_DRAW = 7;

    /**
     * 元素某一方向小于这个尺寸时，不画 / 不响应那一方向的两个「边中点」手柄。
     *
     * <p>比如 1 行文字的面板缩放后只有十几像素高，上中 / 下中两个手柄会把
     * 中间那条可拖动区域完全盖住，结果「拖不动」。只留四角即可。</p>
     */
    private static final double MIN_EDGE_HANDLE_SPAN = HANDLE_DRAW * 3.0;

    /** 当前正在编辑的元素 id；游戏内 HUD 渲染器据此让位，避免重影。 */
    private static String activeElementId;

    private enum DragMode
    {
        NONE,
        MOVE,
        SCALE
    }

    private enum Handle
    {
        NONE,
        N, S, W, E,
        NW, NE, SW, SE;

        boolean west()
        {
            return this == W || this == NW || this == SW;
        }

        boolean east()
        {
            return this == E || this == NE || this == SE;
        }

        boolean north()
        {
            return this == N || this == NW || this == NE;
        }

        boolean south()
        {
            return this == S || this == SW || this == SE;
        }

        boolean horizontal()
        {
            return this.west() || this.east();
        }

        boolean vertical()
        {
            return this.north() || this.south();
        }
    }

    private final HudElement element;
    private final HudEditSession session;
    private final Screen parent;

    private final List<AlignmentTargets.Target> targets = new ArrayList<>();
    private final List<HudRect> targetRects = new ArrayList<>();

    private DragMode dragMode = DragMode.NONE;
    private Handle dragHandle = Handle.NONE;

    private double dragStartMouseX;
    private double dragStartMouseY;
    private HudRect dragStartRect = new HudRect(0, 0, 0, 0);
    private HudSize dragSize = HudSize.EMPTY;
    private double dragStartScale = 1.0;

    private double guideX = Double.NaN;
    private double guideY = Double.NaN;

    private double mouseX;
    private double mouseY;

    private long lastScrollPush;

    public HudEditScreen(HudElement element, Screen parent)
    {
        super(Component.translatable("xtweak.gui.hudEdit.title",
                Component.translatable(element.getNameKey())));

        this.element = element;
        this.session = new HudEditSession(element);
        this.parent = parent;

        activeElementId = element.getId();
    }

    /** 由配置行的 [编辑] 按钮调用。 */
    public static void open(String elementId)
    {
        HudElement element = HudElementRegistry.get(elementId);

        if (element == null)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Screen parent = minecraft.screen;

        minecraft.execute(() -> minecraft.setScreen(new HudEditScreen(element, parent)));
    }

    /** 游戏内 HUD 渲染器用：这个元素正被编辑界面接管时不要再画一遍。 */
    public static boolean isEditing(String elementId)
    {
        return elementId != null && elementId.equals(activeElementId);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks)
    {
        // 不糊背景：保持世界原样，只由 render() 画一层很淡的压暗
    }

    @Override
    public void init()
    {
        super.init();
        this.ensureReachable();
    }

    /**
     * 打开编辑界面时把手动改坏 / 换分辨率后跑到屏幕外的布局拉回来，
     * 否则玩家会看到一个点不到的选框。
     */
    private void ensureReachable()
    {
        HudRect rect = this.selectedRect();
        HudRect clamped = this.clamp(rect);

        if (Math.abs(rect.x() - clamped.x()) > 0.01 || Math.abs(rect.y() - clamped.y()) > 0.01)
        {
            this.element.getLayout().setFromRect(clamped, this.width, this.height);
            this.session.markDirty();
        }
    }

    @Override
    public void removed()
    {
        super.removed();

        if (this.element.getId().equals(activeElementId))
        {
            activeElementId = null;
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks)
    {
        this.mouseX = mouseX;
        this.mouseY = mouseY;

        Minecraft minecraft = Minecraft.getInstance();
        this.refreshTargets();

        HudSize size = this.safeSize(minecraft);
        HudRect rect = this.element.getLayout().resolve(size, this.width, this.height);

        // 压暗背景（不模糊），让选中框和手柄更清楚
        graphics.fill(0, 0, this.width, this.height, COLOR_DIM);

        if (this.session.isShowGrid())
        {
            this.drawGrid(graphics);
        }

        this.drawTargets(graphics, minecraft);

        // 元素本身（编辑态：没有数据也画占位，保证能看见 / 点中）
        HudRenderer.renderAt(graphics, this.element, minecraft, size, rect,
                this.element.getLayout().getScale(), true);

        this.drawSelection(graphics, rect);
        this.drawGuides(graphics);
        this.drawChrome(graphics, rect);
    }

    // ------------------------------------------------------------------
    // 绘制辅助
    // ------------------------------------------------------------------

    private void drawGrid(GuiGraphics graphics)
    {
        for (int x = 0; x < this.width; x += 8)
        {
            int color = x % 64 == 0 ? COLOR_GRID_MAJOR : COLOR_GRID;
            graphics.fill(x, 0, x + 1, this.height, color);
        }

        for (int y = 0; y < this.height; y += 8)
        {
            int color = y % 64 == 0 ? COLOR_GRID_MAJOR : COLOR_GRID;
            graphics.fill(0, y, this.width, y + 1, color);
        }

        // 屏幕中线永远淡淡地画一条，方便判断居中
        graphics.fill(this.width / 2, 0, this.width / 2 + 1, this.height, COLOR_CENTER);
        graphics.fill(0, this.height / 2, this.width, this.height / 2 + 1, COLOR_CENTER);
    }

    private void drawTargets(GuiGraphics graphics, Minecraft minecraft)
    {
        for (AlignmentTargets.Target target : this.targets)
        {
            if (target.vanilla())
            {
                if (this.session.isShowVanilla() == false)
                {
                    continue;
                }

                this.drawDashedOutline(graphics, target.rect(), COLOR_VANILLA);

                if (target.rect().y() > 12)
                {
                    graphics.drawString(minecraft.font, target.label(),
                            (int) Math.round(target.rect().x()),
                            (int) Math.round(target.rect().y()) - 9,
                            0x9000E5FF, false);
                }
            }
            else if (this.session.isShowGuides())
            {
                this.drawDashedOutline(graphics, target.rect(), COLOR_OTHER);
            }
        }
    }

    private void drawSelection(GuiGraphics graphics, HudRect rect)
    {
        this.drawOutline(graphics, rect, COLOR_SELECT);

        double cx = rect.centerX();
        double cy = rect.centerY();
        double[][] points = {
                { rect.x(), rect.y() },
                { cx, rect.y() },
                { rect.right(), rect.y() },
                { rect.x(), cy },
                { rect.right(), cy },
                { rect.x(), rect.bottom() },
                { cx, rect.bottom() },
                { rect.right(), rect.bottom() }
        };

        Handle hover = this.dragMode == DragMode.SCALE
                ? this.dragHandle : this.handleAt(rect, this.mouseX, this.mouseY);

        boolean showVerticalEdges = rect.height() >= MIN_EDGE_HANDLE_SPAN;
        boolean showHorizontalEdges = rect.width() >= MIN_EDGE_HANDLE_SPAN;

        for (int i = 0; i < points.length; i++)
        {
            // 太扁 / 太窄时隐藏边中点手柄，否则会把拖动区域整个盖住
            if ((i == 1 || i == 6) && showVerticalEdges == false)
            {
                continue;
            }

            if ((i == 3 || i == 4) && showHorizontalEdges == false)
            {
                continue;
            }

            double[] point = points[i];
            boolean isHover = this.handleAtPoint(rect, point[0], point[1], hover);
            int fill = isHover ? COLOR_HANDLE_HOVER : COLOR_HANDLE;

            int x = (int) Math.round(point[0]) - HANDLE_DRAW / 2;
            int y = (int) Math.round(point[1]) - HANDLE_DRAW / 2;

            graphics.fill(x - 1, y - 1, x + HANDLE_DRAW + 1, y + HANDLE_DRAW + 1, COLOR_HANDLE_BORDER);
            graphics.fill(x, y, x + HANDLE_DRAW, y + HANDLE_DRAW, fill);
        }
    }

    private void drawGuides(GuiGraphics graphics)
    {
        if (this.session.isShowGuides() == false)
        {
            return;
        }

        if (Double.isNaN(this.guideX) == false)
        {
            int x = (int) Math.round(this.guideX);
            graphics.fill(x, 0, x + 1, this.height, COLOR_GUIDE);
        }

        if (Double.isNaN(this.guideY) == false)
        {
            int y = (int) Math.round(this.guideY);
            graphics.fill(0, y, this.width, y + 1, COLOR_GUIDE);
        }
    }

    private void drawChrome(GuiGraphics graphics, HudRect rect)
    {
        Minecraft minecraft = Minecraft.getInstance();
        int barHeight = 22;

        graphics.fill(0, 0, this.width, barHeight, 0x99000000);
        graphics.drawString(minecraft.font, this.title, 8, 7, COLOR_TEXT, true);

        String scale = String.format(Locale.ROOT, "%.2f×", this.element.getLayout().getScale());
        String status = (this.session.isDirty() ? "● " : "") + scale;
        int statusWidth = minecraft.font.width(status);
        graphics.drawString(minecraft.font, status, this.width - statusWidth - 8, 7,
                this.session.isDirty() ? 0xFFFFD24A : COLOR_TEXT, true);

        int footerHeight = 46;
        int top = this.height - footerHeight;
        graphics.fill(0, top, this.width, this.height, 0x99000000);

        graphics.drawString(minecraft.font,
                Component.translatable("xtweak.gui.hudEdit.hint.move"),
                8, top + 6, COLOR_TEXT_DIM, false);

        graphics.drawString(minecraft.font,
                Component.translatable("xtweak.gui.hudEdit.hint.snap",
                        display(XTweakConfigs.HudEditing.SNAP_OFF, "Alt"),
                        onOff(this.session.isShowGrid()),
                        onOff(this.session.isShowGuides()),
                        onOff(this.session.isShowVanilla())),
                8, top + 17, COLOR_TEXT_DIM, false);

        graphics.drawString(minecraft.font,
                Component.translatable("xtweak.gui.hudEdit.hint.keys",
                        display(XTweakConfigs.HudEditing.RESET, "R"),
                        display(XTweakConfigs.HudEditing.UNDO, "Ctrl+Z"),
                        display(XTweakConfigs.HudEditing.TOGGLE_GRID, "G"),
                        display(XTweakConfigs.HudEditing.TOGGLE_GUIDES, "L"),
                        display(XTweakConfigs.HudEditing.TOGGLE_VANILLA, "V")),
                8, top + 28, COLOR_TEXT_DIM, false);
    }

    private static String onOff(boolean value)
    {
        return StringUtils.translate(value
                ? "xtweak.gui.hudEdit.on" : "xtweak.gui.hudEdit.off");
    }

    private static String display(fi.dy.masa.malilib.config.options.ConfigHotkey hotkey, String fallback)
    {
        try
        {
            String value = hotkey.getKeybind().getKeysDisplayString();
            return value == null || value.isBlank() ? fallback : value;
        }
        catch (Throwable ignored)
        {
            return fallback;
        }
    }

    private void drawOutline(GuiGraphics graphics, HudRect rect, int color)
    {
        int x1 = (int) Math.round(rect.x());
        int y1 = (int) Math.round(rect.y());
        int x2 = (int) Math.round(rect.right());
        int y2 = (int) Math.round(rect.bottom());

        graphics.fill(x1, y1, x2, y1 + 1, color);
        graphics.fill(x1, y2 - 1, x2, y2, color);
        graphics.fill(x1, y1, x1 + 1, y2, color);
        graphics.fill(x2 - 1, y1, x2, y2, color);
    }

    private void drawDashedOutline(GuiGraphics graphics, HudRect rect, int color)
    {
        int x1 = (int) Math.round(rect.x());
        int y1 = (int) Math.round(rect.y());
        int x2 = (int) Math.round(rect.right());
        int y2 = (int) Math.round(rect.bottom());

        dashedLine(graphics, x1, y1, x2, 1, true, color);
        dashedLine(graphics, x1, y2 - 1, x2, 1, true, color);
        dashedLine(graphics, x1, y1, y2, 1, false, color);
        dashedLine(graphics, x2 - 1, y1, y2, 1, false, color);
    }

    private static void dashedLine(GuiGraphics graphics, int x, int y, int length,
            int thickness, boolean horizontal, int color)
    {
        for (int i = 0; i < length; i += 6)
        {
            int end = Math.min(length, i + 3);

            if (horizontal)
            {
                graphics.fill(x + i, y, x + end, y + thickness, color);
            }
            else
            {
                graphics.fill(x, y + i, x + thickness, y + end, color);
            }
        }
    }

    // ------------------------------------------------------------------
    // 鼠标
    // ------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubleClick)
    {
        if (click.button() != 0)
        {
            return super.mouseClicked(click, doubleClick);
        }

        double mouseX = click.x();
        double mouseY = click.y();
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        HudRect rect = this.selectedRect();

        Handle handle = this.handleAt(rect, mouseX, mouseY);

        if (handle != Handle.NONE)
        {
            this.beginDrag(DragMode.SCALE);
            this.dragHandle = handle;
            return true;
        }

        if (rect.contains(mouseX, mouseY))
        {
            this.beginDrag(DragMode.MOVE);
            return true;
        }

        // 点空白：不取消选中（只有一个元素时取消选中反而看不见它在哪）
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double dragX, double dragY)
    {
        if (this.dragMode == DragMode.NONE)
        {
            return super.mouseDragged(click, dragX, dragY);
        }

        this.mouseX = click.x();
        this.mouseY = click.y();
        this.guideX = Double.NaN;
        this.guideY = Double.NaN;

        boolean snapEnabled = this.session.isShowGuides()
                && HudHotkeys.isHeld(XTweakConfigs.HudEditing.SNAP_OFF) == false;

        if (this.dragMode == DragMode.MOVE)
        {
            this.dragMove(snapEnabled);
        }
        else
        {
            this.dragScale(snapEnabled);
        }

        this.session.markDirty();

        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click)
    {
        if (this.dragMode == DragMode.NONE)
        {
            return super.mouseReleased(click);
        }

        this.dragMode = DragMode.NONE;
        this.dragHandle = Handle.NONE;
        this.guideX = Double.NaN;
        this.guideY = Double.NaN;

        this.persist();

        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount)
    {
        HudRect rect = this.selectedRect();

        if (rect.contains(mouseX, mouseY) == false || verticalAmount == 0.0)
        {
            return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        }

        long now = System.currentTimeMillis();

        if (now - this.lastScrollPush > 500L)
        {
            this.session.pushUndo();
            this.lastScrollPush = now;
        }

        double factor = Math.pow(1.12, verticalAmount);
        this.scaleAround(rect, this.element.getLayout().getScale() * factor);
        this.session.markDirty();

        return true;
    }

    // ------------------------------------------------------------------
    // 键盘
    // ------------------------------------------------------------------

    @Override
    public boolean keyPressed(KeyEvent event)
    {
        int key = event.key();

        // ESC 永远是「保存并退出」，不可改键
        if (key == GLFW.GLFW_KEY_ESCAPE)
        {
            this.saveAndClose();
            return true;
        }

        if (HudHotkeys.matches(XTweakConfigs.HudEditing.SAVE_AND_EXIT, key))
        {
            this.saveAndClose();
            return true;
        }

        if (HudHotkeys.matches(XTweakConfigs.HudEditing.CANCEL, key))
        {
            this.cancelAndClose();
            return true;
        }

        if (HudHotkeys.matches(XTweakConfigs.HudEditing.RESET, key))
        {
            this.session.reset();
            this.persist();
            return true;
        }

        if (HudHotkeys.matches(XTweakConfigs.HudEditing.UNDO, key))
        {
            if (this.session.undo())
            {
                this.persist();
            }

            return true;
        }

        if (HudHotkeys.matches(XTweakConfigs.HudEditing.TOGGLE_GRID, key))
        {
            this.session.toggleGrid();
            return true;
        }

        if (HudHotkeys.matches(XTweakConfigs.HudEditing.TOGGLE_GUIDES, key))
        {
            this.session.toggleGuides();
            return true;
        }

        if (HudHotkeys.matches(XTweakConfigs.HudEditing.TOGGLE_VANILLA, key))
        {
            this.session.toggleVanilla();
            return true;
        }

        int step = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0 ? 10 : 1;
        int dx = 0;
        int dy = 0;

        switch (key)
        {
            case GLFW.GLFW_KEY_LEFT -> dx = -step;
            case GLFW.GLFW_KEY_RIGHT -> dx = step;
            case GLFW.GLFW_KEY_UP -> dy = -step;
            case GLFW.GLFW_KEY_DOWN -> dy = step;
            default -> { }
        }

        if (dx != 0 || dy != 0)
        {
            this.session.pushUndo();
            HudRect rect = this.selectedRect();
            HudRect moved = this.clamp(new HudRect(rect.x() + dx, rect.y() + dy,
                    rect.width(), rect.height()));
            this.element.getLayout().setFromRect(moved, this.width, this.height);
            this.session.markDirty();

            return true;
        }

        return super.keyPressed(event);
    }

    @Override
    public void onClose()
    {
        this.saveAndClose();
    }

    // ------------------------------------------------------------------
    // 拖拽计算
    // ------------------------------------------------------------------

    private void beginDrag(DragMode mode)
    {
        this.session.pushUndo();
        this.dragMode = mode;
        this.dragHandle = Handle.NONE;
        this.dragStartMouseX = this.mouseX;
        this.dragStartMouseY = this.mouseY;
        this.dragStartRect = this.selectedRect();
        this.dragSize = this.safeSize(Minecraft.getInstance());
        this.dragStartScale = this.element.getLayout().getScale();
    }

    private void dragMove(boolean snapEnabled)
    {
        double dx = this.mouseX - this.dragStartMouseX;
        double dy = this.mouseY - this.dragStartMouseY;

        HudRect moved = new HudRect(this.dragStartRect.x() + dx, this.dragStartRect.y() + dy,
                this.dragStartRect.width(), this.dragStartRect.height());

        if (snapEnabled)
        {
            HudSnap.Axis axisX = HudSnap.snapMoveX(moved, this.targetRects, this.width);
            HudSnap.Axis axisY = HudSnap.snapMoveY(moved, this.targetRects, this.height);

            if (axisX.hit())
            {
                moved = new HudRect(moved.x() + axisX.delta(), moved.y(), moved.width(), moved.height());
                this.guideX = axisX.guide();
            }

            if (axisY.hit())
            {
                moved = new HudRect(moved.x(), moved.y() + axisY.delta(), moved.width(), moved.height());
                this.guideY = axisY.guide();
            }
        }

        moved = this.clamp(moved);
        this.element.getLayout().setFromRect(moved, this.width, this.height);
    }

    private void dragScale(boolean snapEnabled)
    {
        double baseWidth = Math.max(1.0, this.dragSize.width());
        double baseHeight = Math.max(1.0, this.dragSize.height());
        double dx = this.mouseX - this.dragStartMouseX;
        double dy = this.mouseY - this.dragStartMouseY;

        double scaleDeltaX = 0.0;
        double scaleDeltaY = 0.0;

        if (this.dragHandle.east())
        {
            scaleDeltaX = dx / baseWidth;
        }
        else if (this.dragHandle.west())
        {
            scaleDeltaX = -dx / baseWidth;
        }

        if (this.dragHandle.south())
        {
            scaleDeltaY = dy / baseHeight;
        }
        else if (this.dragHandle.north())
        {
            scaleDeltaY = -dy / baseHeight;
        }

        double delta;

        if (this.dragHandle.horizontal() && this.dragHandle.vertical())
        {
            // 角手柄：取两个方向里变化更大的一边，保证等比
            delta = Math.abs(scaleDeltaX) >= Math.abs(scaleDeltaY) ? scaleDeltaX : scaleDeltaY;
        }
        else if (this.dragHandle.horizontal())
        {
            delta = scaleDeltaX;
        }
        else
        {
            delta = scaleDeltaY;
        }

        double newScale = HudLayout.clampScale(this.dragStartScale + delta);
        HudRect rect = this.rectForScale(newScale);

        if (snapEnabled)
        {
            if (this.dragHandle.horizontal())
            {
                double edge = this.dragHandle.east() ? rect.right() : rect.x();
                HudSnap.Axis axis = HudSnap.snapEdge(edge, this.targetRects, true, this.width);

                if (axis.hit())
                {
                    double desiredWidth = this.dragHandle.east()
                            ? edge + axis.delta() - rect.x()
                            : rect.right() - (edge + axis.delta());
                    newScale = HudLayout.clampScale(desiredWidth / baseWidth);
                    rect = this.rectForScale(newScale);
                    this.guideX = axis.guide();
                }
            }

            if (this.dragHandle.vertical())
            {
                double edge = this.dragHandle.south() ? rect.bottom() : rect.y();
                HudSnap.Axis axis = HudSnap.snapEdge(edge, this.targetRects, false, this.height);

                if (axis.hit())
                {
                    double desiredHeight = this.dragHandle.south()
                            ? edge + axis.delta() - rect.y()
                            : rect.bottom() - (edge + axis.delta());
                    double candidateScale = HudLayout.clampScale(desiredHeight / baseHeight);

                    // 角手柄两个方向都中时，取缩放变化较小的一次，避免跳变
                    if (this.dragHandle.horizontal() == false
                            || Math.abs(candidateScale - newScale) < 0.15)
                    {
                        newScale = candidateScale;
                        rect = this.rectForScale(newScale);
                        this.guideY = axis.guide();
                    }
                }
            }
        }

        rect = this.clamp(rect);
        this.element.getLayout().setScale(newScale);
        this.element.getLayout().setFromRect(rect, this.width, this.height);
    }

    /**
     * 按当前手柄和起始矩形，算出某个缩放下的新矩形。
     *
     * <p>固定规则：拖角固定对角；拖左右边固定对边、纵向<b>中心</b>不动；
     * 拖上下边固定对边、横向中心不动。这样统一缩放时元素不会莫名其妙往一边偏。</p>
     */
    private HudRect rectForScale(double scale)
    {
        double baseWidth = Math.max(1.0, this.dragSize.width());
        double baseHeight = Math.max(1.0, this.dragSize.height());
        double width = baseWidth * scale;
        double height = baseHeight * scale;

        double x;

        if (this.dragHandle.west())
        {
            x = this.dragStartRect.right() - width;
        }
        else if (this.dragHandle.east())
        {
            x = this.dragStartRect.x();
        }
        else
        {
            x = this.dragStartRect.centerX() - width / 2.0;
        }

        double y;

        if (this.dragHandle.north())
        {
            y = this.dragStartRect.bottom() - height;
        }
        else if (this.dragHandle.south())
        {
            y = this.dragStartRect.y();
        }
        else
        {
            y = this.dragStartRect.centerY() - height / 2.0;
        }

        return new HudRect(x, y, width, height);
    }

    private void scaleAround(HudRect rect, double newScale)
    {
        double scale = HudLayout.clampScale(newScale);
        double centerX = rect.centerX();
        double centerY = rect.centerY();
        HudSize size = this.safeSize(Minecraft.getInstance());
        double width = size.width() * scale;
        double height = size.height() * scale;

        HudRect scaled = this.clamp(new HudRect(centerX - width / 2.0, centerY - height / 2.0,
                width, height));

        this.element.getLayout().setScale(scale);
        this.element.getLayout().setFromRect(scaled, this.width, this.height);
    }

    private HudRect clamp(HudRect rect)
    {
        double maxX = Math.max(0.0, this.width - rect.width());
        double maxY = Math.max(0.0, this.height - rect.height());
        double x = Math.max(0.0, Math.min(maxX, rect.x()));
        double y = Math.max(0.0, Math.min(maxY, rect.y()));

        return new HudRect(x, y, rect.width(), rect.height());
    }

    // ------------------------------------------------------------------
    // 杂项
    // ------------------------------------------------------------------

    private void refreshTargets()
    {
        this.targets.clear();
        this.targets.addAll(AlignmentTargets.collect(this.element, this.width, this.height));

        this.targetRects.clear();

        for (AlignmentTargets.Target target : this.targets)
        {
            this.targetRects.add(target.rect());
        }
    }

    private HudSize safeSize(Minecraft minecraft)
    {
        HudSize size = this.element.measure(minecraft);

        if (size.isEmpty())
        {
            return new HudSize(1.0, 1.0);
        }

        return size;
    }

    private HudRect selectedRect()
    {
        HudSize size = this.safeSize(Minecraft.getInstance());
        return this.element.getLayout().resolve(size, this.width, this.height);
    }

    private Handle handleAt(HudRect rect, double x, double y)
    {
        double radius = this.hitRadius(rect);
        boolean verticalEdges = rect.height() >= MIN_EDGE_HANDLE_SPAN;
        boolean horizontalEdges = rect.width() >= MIN_EDGE_HANDLE_SPAN;

        if (this.handleNear(x, y, rect.x(), rect.y(), radius))
        {
            return Handle.NW;
        }

        if (verticalEdges && this.handleNear(x, y, rect.centerX(), rect.y(), radius))
        {
            return Handle.N;
        }

        if (this.handleNear(x, y, rect.right(), rect.y(), radius))
        {
            return Handle.NE;
        }

        if (horizontalEdges && this.handleNear(x, y, rect.x(), rect.centerY(), radius))
        {
            return Handle.W;
        }

        if (horizontalEdges && this.handleNear(x, y, rect.right(), rect.centerY(), radius))
        {
            return Handle.E;
        }

        if (this.handleNear(x, y, rect.x(), rect.bottom(), radius))
        {
            return Handle.SW;
        }

        if (verticalEdges && this.handleNear(x, y, rect.centerX(), rect.bottom(), radius))
        {
            return Handle.S;
        }

        if (this.handleNear(x, y, rect.right(), rect.bottom(), radius))
        {
            return Handle.SE;
        }

        return Handle.NONE;
    }

    /**
     * 手柄命中半径。
     *
     * <p>元素越小，命中范围越窄 —— 保证「正中心」永远是一条能拖动主体的路，
     * 不会被四角 / 四边的手柄吃掉。最小 2px，避免小元素完全点不中手柄。</p>
     */
    private double hitRadius(HudRect rect)
    {
        double half = Math.min(rect.width(), rect.height()) / 4.0;

        return Math.max(2.0, Math.min(HANDLE_HIT, half));
    }

    private boolean handleNear(double mouseX, double mouseY, double x, double y, double radius)
    {
        return Math.abs(mouseX - x) <= radius && Math.abs(mouseY - y) <= radius;
    }

    private boolean handleAtPoint(HudRect rect, double x, double y, Handle hover)
    {
        double radius = this.hitRadius(rect);

        return switch (hover)
        {
            case NW -> this.handleNear(x, y, rect.x(), rect.y(), radius);
            case N -> this.handleNear(x, y, rect.centerX(), rect.y(), radius);
            case NE -> this.handleNear(x, y, rect.right(), rect.y(), radius);
            case W -> this.handleNear(x, y, rect.x(), rect.centerY(), radius);
            case E -> this.handleNear(x, y, rect.right(), rect.centerY(), radius);
            case SW -> this.handleNear(x, y, rect.x(), rect.bottom(), radius);
            case S -> this.handleNear(x, y, rect.centerX(), rect.bottom(), radius);
            case SE -> this.handleNear(x, y, rect.right(), rect.bottom(), radius);
            default -> false;
        };
    }

    private void persist()
    {
        XTweakConfigHandler.saveNow();
    }

    private void saveAndClose()
    {
        this.persist();
        this.minecraft.setScreen(this.parent);
    }

    private void cancelAndClose()
    {
        this.session.restoreOriginal();
        this.persist();
        this.minecraft.setScreen(this.parent);
    }
}
