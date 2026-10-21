package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.interfaces.IGuiIcon;
import net.minecraft.resources.Identifier;

/**
 * 图标按钮 —— 修掉 malilib 默认按钮“鼠标悬停时闪一圈白框”的问题。
 *
 * <p>原因（源码对照）：{@code ButtonBase.getTexture(boolean hovered)} 在悬停时返回
 * {@code Identifier.withDefaultNamespace("widget/button_highlighted")}，
 * 而这张贴图的实际内容是“<b>灰底 + 亮白色 3px 边框</b>”（九宫格 border = 3），
 * 平时那张 {@code widget/button} 只有很淡的边框。于是悬停时整颗按钮会突然出现一圈亮白边，
 * 在 20×20 的小图标按钮上特别显眼。</p>
 *
 * <p>这里重写 {@code getTexture(boolean)}：无论是否悬停都用普通按钮贴图，
 * 按钮外观保留（不损失背景贴图），但不再闪白框；
 * 图标本身的悬停高亮（箭头变蓝）仍由 {@code getTextureOffset(hovered)} 决定，保持不变。</p>
 */
public class XTweakIconButton extends ButtonGeneric
{
    public XTweakIconButton(int x, int y, int width, int height, IGuiIcon icon, String... hoverStrings)
    {
        super(x, y, width, height, "", icon, hoverStrings);
    }

    @Override
    protected Identifier getTexture(boolean hovered)
    {
        return super.getTexture(false);
    }
}
