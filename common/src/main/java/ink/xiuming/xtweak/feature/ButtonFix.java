package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.screens.Screen;

/**
 * 按钮黏连修复（1.1.0 版）。
 *
 * <h2>什么是「黏连」</h2>
 *
 * <p>指的是原版自 <b>1.19.4</b> 起就存在的 <b>MC-259387</b>：GUI 里的按钮 / 滑块被点击后
 * <b>会一直保持 focused（获得焦点）状态不放</b>，直到玩家点了别的控件才肯松手。</p>
 *
 * <p>表现是两层叠加的：</p>
 * <ul>
 *   <li><b>视觉上</b> —— 按钮画成「被选中」的样子（{@code AbstractButton} 渲染时会给
 *       focus 中的按钮描一圈白边），点完鼠标移开也不消失，看着就像鼠标「粘」在按钮上。</li>
 *   <li><b>行为上</b> —— 焦点控件是键盘导航（Tab / 方向键）与 <b>鼠标释放事件的唯一投递目标</b>：
 *       原版 {@code ContainerEventHandler.mouseReleased} 只把 release 转发给
 *       {@code getFocused()}，而不是鼠标底下那个控件。于是按钮抢到焦点之后，
 *       你在别的控件上按下、在按钮上松手，这次 release 会投给按钮而不是你按下的那个控件。</li>
 * </ul>
 *
 * <h2>为什么会黏连（原版逻辑）</h2>
 *
 * <p>看 1.21.11 官方映射 jar 里 {@code ContainerEventHandler.mouseClicked} 的字节码
 * （{@code javap -p -c} 实测，偏移 45~78）：子控件吃掉这次点击后，只要它有焦点资格，
 * 父容器就无条件 {@code setFocused(子控件)}，而<b>整个方法里没有任何一处会把焦点收回去</b>。</p>
 *
 * <h2>修法</h2>
 *
 * <p>在「交互已经处理完」的位置手动清焦点。时机对按钮和滑块<b>必须不同</b>：
 * 按钮在按下处理完后清，滑块<b>只能</b>在释放后清（否则它收不到 release，拖动直接失灵）。
 * 注入点与原因详见 {@code mixin/GuiButtonStuckFixMixin.java} ——
 * 注意那里<b>不是</b>注入 {@code ContainerEventHandler}（那是接口，会导致 mixin 启动即崩），
 * 而是注入调用方 {@code MouseHandler.onButton} 的两个调用点之后。</p>
 */
public final class ButtonFix
{
    private ButtonFix()
    {
    }

    /** 开关是否打开（默认 false，按需求默认不改变原版行为）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.BUTTON_FIX.getBooleanValue();
    }

    /**
     * 若当前焦点所在的最内层控件是指定类型，就把它取消焦点。
     *
     * <p>等价于 {@code Screen.clearFocus()} —— 后者的实现就是「取 {@code getCurrentFocusPath()}，
     * 非空则 {@code applyFocus(false)}」。这里直接对已经拿到的 path 调用，
     * 语义一致且省一次遍历。</p>
     *
     * @param widgetType 关心的控件类型（按钮 / 滑块）
     */
    public static void clearFocusIfFocusedIs(Class<?> widgetType)
    {
        if (isEnabled() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Screen screen = minecraft.screen;

        if (screen == null)
        {
            return;
        }

        ComponentPath path = screen.getCurrentFocusPath();

        // ⚠️ 必须先判空：当前没有任何控件拥有焦点时这里就是 null，而那是**最常见**的情况
        // （点空白处、刚点完按钮之后……）。漏掉这一判会让每次点击/松开都抛一次 NPE，
        // 日志刷屏并可能连锁导致后续崩溃（1.21.11 + 本工程实测踩过）。
        if (path == null)
        {
            return;
        }

        // 下钻到最内层：ComponentPath.Path 表示"容器 → 子"的一层，Leaf 才是终点
        while (path instanceof ComponentPath.Path parent)
        {
            path = parent.childPath();

            if (path == null)
            {
                return;
            }
        }

        if (widgetType.isInstance(path.component()))
        {
            path.applyFocus(false);
        }
    }
}

