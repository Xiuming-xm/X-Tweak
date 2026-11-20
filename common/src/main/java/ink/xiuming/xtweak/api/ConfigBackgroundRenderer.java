package ink.xiuming.xtweak.api;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/**
 * X-Tweak 配置界面的背景渲染回调。
 *
 * <p>在界面自己的背景绘制完成之后、标题与控件绘制之前调用，因此画出来的是真正的"背景层"：
 * 不会盖住文字、按钮与列表，也不会拦截鼠标事件。</p>
 *
 * <p>只对 X-Tweak 的配置界面（{@link ink.xiuming.xtweak.gui.XTweakConfigGui}）生效。
 * 回调在渲染线程执行，每帧一次；插件被禁用后回调自动停止。</p>
 */
@FunctionalInterface
public interface ConfigBackgroundRenderer
{
    /**
     * @param graphics    当前帧的绘制上下文
     * @param screen      正在渲染的配置界面
     * @param mouseX      鼠标 X（游戏窗口逻辑坐标）
     * @param mouseY      鼠标 Y
     * @param tickDelta   部分帧时间
     */
    void renderConfigBackground(GuiGraphics graphics, Screen screen, int mouseX, int mouseY, float tickDelta);
}
