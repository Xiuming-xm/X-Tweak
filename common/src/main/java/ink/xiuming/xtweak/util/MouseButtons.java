package ink.xiuming.xtweak.util;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;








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
