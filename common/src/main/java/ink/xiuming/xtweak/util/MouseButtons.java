package ink.xiuming.xtweak.util;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * GUI 里的鼠标按键状态查询。
 *
 * <p>重要：{@code Minecraft.mouseHandler.isLeftPressed()} 只在「没有打开任何界面」时才更新
 * （MouseHandler.onButton 里那个分支要求 screen == null），所以界面里永远读到 false。
 * 之前曲线拖动、列表拖动滚动都栽在这上面。这里直接问 GLFW，界面内外都准确。
 */
public final class MouseButtons
{
    private MouseButtons()
    {
    }

    public static boolean isLeftDown()
    {
        final Minecraft mc = Minecraft.getInstance();

        if (mc == null || mc.getWindow() == null)
        {
            return false;
        }

        final long window = mc.getWindow().handle();

        return window != 0L
                && GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
    }
}
