package ink.xiuming.xtweak.hud;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 一次编辑会话的状态：撤销栈、初始快照、显示开关。
 *
 * <p>只活在 {@code HudEditScreen} 打开期间；关闭界面即丢弃，不写配置。</p>
 */
public final class HudEditSession
{
    private static final int MAX_UNDO = 64;

    private final HudElement element;
    private final HudLayout original;
    private final Deque<HudLayout> undo = new ArrayDeque<>();

    private boolean showGrid;
    private boolean showGuides = true;
    private boolean showVanilla = true;
    private boolean dirty;

    public HudEditSession(HudElement element)
    {
        this.element = element;
        this.original = element.getLayout().copy();
    }

    public HudElement getElement()
    {
        return this.element;
    }

    public void pushUndo()
    {
        this.undo.push(this.element.getLayout().copy());

        while (this.undo.size() > MAX_UNDO)
        {
            this.undo.removeLast();
        }
    }

    /** 撤销一步；没有历史时返回 false。 */
    public boolean undo()
    {
        if (this.undo.isEmpty())
        {
            return false;
        }

        this.element.setLayout(this.undo.pop());
        this.dirty = true;

        return true;
    }

    public void reset()
    {
        this.pushUndo();
        this.element.setLayout(this.element.createDefaultLayout());
        this.dirty = true;
    }

    /** 恢复打开编辑界面时的布局。 */
    public void restoreOriginal()
    {
        this.element.setLayout(this.original.copy());
    }

    public HudLayout getOriginal()
    {
        return this.original.copy();
    }

    public void markDirty()
    {
        this.dirty = true;
    }

    public boolean isDirty()
    {
        return this.dirty;
    }

    public boolean isShowGrid()
    {
        return this.showGrid;
    }

    public void toggleGrid()
    {
        this.showGrid = !this.showGrid;
    }

    public boolean isShowGuides()
    {
        return this.showGuides;
    }

    public void toggleGuides()
    {
        this.showGuides = !this.showGuides;
    }

    public boolean isShowVanilla()
    {
        return this.showVanilla;
    }

    public void toggleVanilla()
    {
        this.showVanilla = !this.showVanilla;
    }
}
