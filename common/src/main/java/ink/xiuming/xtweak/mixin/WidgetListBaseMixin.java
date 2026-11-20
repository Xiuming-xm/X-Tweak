package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.gui.GuiScrollBar;
import fi.dy.masa.malilib.gui.widgets.WidgetListBase;
import fi.dy.masa.malilib.gui.widgets.WidgetSearchBar;
import fi.dy.masa.malilib.render.GuiContext;
import ink.xiuming.xtweak.feature.FasterGuiScrolling;
import ink.xiuming.xtweak.feature.MalilibDragScroll;
import ink.xiuming.xtweak.feature.MalilibSmoothScroll;
import ink.xiuming.xtweak.options.CrossModEdit;
import ink.xiuming.xtweak.util.MouseButtons;

/**
 * malilib 列表的滚轮增强。
 *
 * <p>拖动滚动不在这里做：列表控件的鼠标事件在 1.21.11 下不一定派发到 onMouseDragged，
 * 现在由 {@code XTweakConfigGui} 在界面层按帧处理（见 beginDragScroll/updateDragScroll）。</p>
 */
@Mixin(value = WidgetListBase.class, remap = false)
public abstract class WidgetListBaseMixin
{
    @Shadow
    public abstract GuiScrollBar getScrollbar();

    @Shadow
    public abstract WidgetSearchBar getSearchBarWidget();

    @Shadow
    protected abstract void offsetSelectionOrScrollbar(int amount, boolean select);

    @Shadow
    protected abstract void reCreateListEntryWidgets();

    @Shadow
    protected int browserEntriesStartX;

    @Shadow
    protected int browserEntriesStartY;

    @Shadow
    protected int browserEntryWidth;

    @Shadow
    protected int browserHeight;

    @Shadow
    protected int entryHeight;

    @Unique
    private boolean xtweak$dragPending;

    @Unique
    private boolean xtweak$dragActive;

    @Unique
    private double xtweak$dragStartY;

    @Unique
    private int xtweak$dragStartValue;

    /** 记录按下位置；真正开始拖动要等鼠标移动超过阈值，避免吃掉普通点击。 */
    @Inject(method = "onMouseClicked", at = @At("HEAD"), require = 0)
    private void xtweak$beginDragScroll(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir)
    {
        this.xtweak$dragPending = false;
        this.xtweak$dragActive = false;

        if (event.button() != 0 || MalilibDragScroll.isEnabled() == false
                || CrossModEdit.isEditing() || this.getScrollbar().getMaxValue() <= 0)
        {
            return;
        }

        double mouseX = event.x();
        double mouseY = event.y();
        GuiScrollBar scrollbar = this.getScrollbar();

        if (this.getSearchBarWidget() != null
                && this.getSearchBarWidget().isMouseOver((int) mouseX, (int) mouseY))
        {
            return;
        }

        if (MalilibDragScroll.isDragArea(mouseX, mouseY, this.browserEntriesStartX, this.browserEntriesStartY,
                this.browserEntryWidth, this.browserHeight, false))
        {
            this.xtweak$dragPending = true;
            this.xtweak$dragStartY = mouseY;
            this.xtweak$dragStartValue = scrollbar.getValue();
        }
    }

    /**
     * malilib 的滚轮最终都会走到 offsetSelectionOrScrollbar(amount, false)。
     * 这里先保留原来的“快速滚动倍率”，再决定是否交给平滑滚动接管。
     */
    @Redirect(
            method = "onMouseScrolled",
            at = @At(value = "INVOKE",
                    target = "Lfi/dy/masa/malilib/gui/widgets/WidgetListBase;offsetSelectionOrScrollbar(IZ)V",
                    remap = false),
            require = 0)
    private void xtweak$smoothScroll(WidgetListBase self, int amount, boolean select)
    {
        final int scaled = amount * FasterGuiScrolling.getMalilibMultiplier();

        if (select == false && MalilibSmoothScroll.onWheel(self.getScrollbar(), scaled))
        {
            return;
        }

        this.offsetSelectionOrScrollbar(scaled, select);
    }

    /** 在绘制前推进一帧平滑动画；同时通知 malilib 重建可见条目。 */
    @Inject(method = "drawContents(Lfi/dy/masa/malilib/render/GuiContext;IIF)V", at = @At("HEAD"), require = 0)
    private void xtweak$drawSmoothScroll(GuiContext context, int mouseX, int mouseY,
            float partialTicks, CallbackInfo ci)
    {
        final WidgetListBase<?, ?> self = (WidgetListBase<?, ?>) (Object) this;
        this.xtweak$pollDragScroll(self, mouseY);
        final int next = MalilibSmoothScroll.nextValue(self.getScrollbar());

        if (next != MalilibSmoothScroll.NO_UPDATE)
        {
            self.getScrollbar().setValue(next);
            this.reCreateListEntryWidgets();
        }
    }

    /** 按住左键上下拖动换算成滚动条数值；丢开或切出列表立即结束。 */
    @Unique
    private void xtweak$pollDragScroll(WidgetListBase<?, ?> self, int mouseY)
    {
        if (this.xtweak$dragPending == false && this.xtweak$dragActive == false)
        {
            return;
        }

        if (MouseButtons.isLeftDown() == false || CrossModEdit.isEditing())
        {
            this.xtweak$dragPending = false;
            this.xtweak$dragActive = false;
            return;
        }

        if (this.xtweak$dragPending)
        {
            if (Math.abs(mouseY - this.xtweak$dragStartY) < 3.0D)
            {
                return;
            }

            this.xtweak$dragPending = false;
            this.xtweak$dragActive = true;
        }

        int next = MalilibDragScroll.dragValue(self.getScrollbar(), this.xtweak$dragStartValue,
                this.xtweak$dragStartY, mouseY, this.entryHeight);

        self.getScrollbar().setValue(next);
        this.reCreateListEntryWidgets();
    }
}
