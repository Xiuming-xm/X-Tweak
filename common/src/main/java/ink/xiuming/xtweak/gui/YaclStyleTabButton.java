package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.render.GuiContext;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * <b>YACL 风格页签按钮</b> —— 移植自 Lucidity 的 {@code YaclLikeConfigTab}。
 *
 * <p>开启「使用 YACL 风格界面」时，把本模组配置界面的页签画成原版创造模式物品栏
 * 那种贴在顶部的页签：未选中用 {@code widget/tab}，选中用 {@code widget/tab_selected}，
 * 悬停还有高亮贴图。关闭时完全退化成普通 {@link ButtonGeneric}（画 malilib 自己的
 * 按钮底图），所以同一个类在两种样式下都能用。</p>
 *
 * <h2>为什么样式要在这里读配置</h2>
 *
 * <p>Lucidity 原版把样式判断放在 {@code GuiBase#addButton} 的 mixin 里，
 * 结果是<b>开关切换那一刻已经建好的按钮不会变</b>，必须关掉界面重开。
 * 这里改成渲染时现读 {@link XTweakConfigs.Features#YACL_STYLE}，
 * 再加上 {@code XTweakConfigGui} 在开关变化时重建界面（布局要从折行变成单行滚动，
 * 光靠渲染时换贴图不够），两处合起来就是「切了就立刻变」。</p>
 *
 * <p>只用原版自带的 {@code widget/tab*} 贴图，不新增任何资源文件。</p>
 */
public class YaclStyleTabButton extends ButtonGeneric
{
    private static final WidgetSprites SPRITES = new WidgetSprites(
            Identifier.withDefaultNamespace("widget/tab_selected"),
            Identifier.withDefaultNamespace("widget/tab"),
            Identifier.withDefaultNamespace("widget/tab_selected_highlighted"),
            Identifier.withDefaultNamespace("widget/tab_highlighted"));

    /** 当前是不是「选中」的那个页签（由界面在切换页签时设置）。 */
    private boolean selected;

    public YaclStyleTabButton(int x, int y, int width, int height, String text)
    {
        super(x, y, width, height, text);
    }

    public void setSelected(boolean selected)
    {
        this.selected = selected;
    }

    @SuppressWarnings("unused")
    public boolean isSelected()
    {
        return this.selected;
    }

    @Override
    public void render(GuiContext context, int mouseX, int mouseY, boolean hovered)
    {
        boolean yaclStyle = XTweakConfigs.Features.YACL_STYLE.getBooleanValue();

        // YACL 样式下不要 malilib 的按钮底图，否则会在页签贴图下面露出一个方框
        this.renderDefaultBackground = yaclStyle == false;
        // 原版页签的文字是居中的；经典样式保持 malilib 的左对齐不变
        this.textCentered = yaclStyle;

        if (yaclStyle && this.visible)
        {
            // super.render() 里才更新 hovered，这里先算一次，避免贴图比鼠标慢一帧
            this.hovered = this.isMouseOver(mouseX, mouseY);

            // 和原版 TabButton 一样上移 2 像素，让页签底边与列表顶部的分隔线接上
            context.blitSprite(RenderPipelines.GUI_TEXTURED,
                    SPRITES.get(this.selected, this.hovered),
                    this.getX(), this.getY() - 2, this.getWidth(), this.getHeight());
        }

        super.render(context, mouseX, mouseY, hovered);
    }
}
