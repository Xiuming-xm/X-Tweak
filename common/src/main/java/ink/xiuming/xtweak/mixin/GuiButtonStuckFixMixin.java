package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ButtonFix;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.MouseButtonInfo;

/**
 * 按钮黏连修复（MC-259387）。
 *
 * <h2>为什么不在 {@code ContainerEventHandler} 上注入（第一版就是崩在这）</h2>
 *
 * <p>另一条路子是用 Fabric API 的 {@code ScreenMouseEvents.afterMouseClick / afterMouseRelease}，
 * 它们由 Fabric 注入到 {@code Screen#mouseClicked/mouseReleased}。而 1.21.11 里
 * <b>{@code Screen} 根本没有声明这两个方法</b> —— 它们是接口 {@code ContainerEventHandler}
 * 的 <b>default 方法</b>（{@code Screen} 继承的 {@code AbstractContainerEventHandler}
 * 只实现了 {@code getFocused/setFocused/isDragging/setDragging}）。</p>
 *
 * <p>于是很自然地想直接注入 {@code ContainerEventHandler}，但那会 <b>启动即崩</b>（实测日志）：</p>
 * <pre>
 * MixinApplyError: Mixin [xtweak-common.mixins.json:GuiButtonStuckFixMixin] FAILED during PREPARE
 * Caused by: InvalidMixinException: &#64;Mixin target type mismatch:
 *            net.minecraft.class_4069 is an interface
 * </pre>
 * <p>Mixin 的规则是：<b>目标是接口时，mixin 自身也必须是接口</b>。接口 mixin 在本工程没有先例、
 * 也无法本地起游戏验证，所以改为注入<b>调用方</b>。</p>
 *
 * <h2>现在的注入点：{@code MouseHandler.onButton} 的两个调用点之后</h2>
 *
 * <p>javap 实测 {@code MouseHandler.onButton(JLnet/minecraft/client/input/MouseButtonInfo;I)V}
 * 按鼠标状态分两路，各调用一次界面处理：</p>
 * <pre>
 * 337: invokevirtual  // Screen.mouseClicked:(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z   ← 按下
 * 436: invokevirtual  // Screen.mouseReleased:(Lnet/minecraft/client/input/MouseButtonEvent;)Z  ← 松开
 * </pre>
 * <p>在这两处用 {@code shift = At.Shift.AFTER} 注入，语义与既有口径一致
 * （<b>界面已经处理完这次交互之后</b>），而且 {@code MouseHandler} 是普通类，没有接口限制。
 * 覆盖面还更广：所有走 {@code Screen} 派发的界面都包含在内。</p>
 *
 * <h2>按钮与滑块时机必须不同</h2>
 * 
 *
 * <p>开关关闭时本 mixin 什么都不做（{@link ButtonFix#clearFocusIfFocusedIs} 内部先判开关）。</p>
 */
@Mixin(MouseHandler.class)
public abstract class GuiButtonStuckFixMixin
{
    @Inject(
            method = "onButton",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z",
                    shift = At.Shift.AFTER)
    )
    private void xtweak$clearButtonFocusAfterClick(long window, MouseButtonInfo buttonInfo, int action,
            CallbackInfo ci)
    {
        ButtonFix.clearFocusIfFocusedIs(AbstractButton.class);
    }

    @Inject(
            method = "onButton",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screens/Screen;mouseReleased(Lnet/minecraft/client/input/MouseButtonEvent;)Z",
                    shift = At.Shift.AFTER)
    )
    private void xtweak$clearSliderFocusAfterRelease(long window, MouseButtonInfo buttonInfo, int action,
            CallbackInfo ci)
    {
        ButtonFix.clearFocusIfFocusedIs(AbstractSliderButton.class);
    }
}
