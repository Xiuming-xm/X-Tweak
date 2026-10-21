package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import ink.xiuming.xtweak.feature.FasterGuiScrolling;
import net.minecraft.client.MouseHandler;

/**
 * 「界面快速滚动」的<b>通用层</b> —— 放大滚轮增量本身，覆盖所有界面（不只是 malilib 列表）。
 *
 * <h2>目标类型</h2>
 *
 * <p>{@code javap -p} 核对 1.21.11 官方映射 jar：
 * {@code public class net.minecraft.client.MouseHandler extends Object}
 * —— <b>是 class</b>，所以本 mixin 写成 class（不是 interface）。</p>
 *
 * <h2>为什么需要这一层（旧实现为什么「按了没感觉」）</h2>
 *
 * <p>旧的 {@code WidgetListBaseMixin} 只改 malilib 里那个写死的 ±3 行常量，
 * 因此只对 malilib 的列表控件有效。其它界面的滚动量来自
 * {@code MouseHandler.onScroll} 里的滚轮增量，从来没被放大过。</p>
 *
 * <p>{@code javap -p -c -l MouseHandler.onScroll(long, double, double)} 的
 * 局部变量表（LVT 实测，Slot 号即下面 {@code index} 用的号）：</p>
 * <pre>
 *   Start  Length  Slot  Name       Signature
 *       0     381     0  this       Lnet/minecraft/client/MouseHandler;
 *       0     381     1  l          J          // window handle
 *       0     381     3  d          D          // ← xOffset（本 mixin 的 index = 3）
 *       0     381     5  e          D          // ← yOffset（本 mixin 的 index = 5）
 *      46     334     7  bl         Z          // discreteMouseScroll
 *      67     313     8  f          D          // mouseWheelSensitivity
 *      85     295    10  g          D          // 水平增量（已乘灵敏度）
 *     105     275    12  h          D          // 垂直增量（已乘灵敏度）
 * </pre>
 *
 * <p>而这条方法的分支结构（javap 偏移）是：</p>
 * <pre>
 * 118: getfield  Minecraft.screen:Lnet/minecraft/client/gui/screens/Screen;
 * 125: ifnull    186
 *      &hellip;   // ← 有界面：调用 Screen.mouseScrolled(DDDD)Z（偏移 169）
 * 186: getfield  Minecraft.player:...LocalPlayer;
 * 193: ifnull    380
 *      &hellip;   // ← 无界面：ScrollWheelHandler.onMouseScroll → 快捷栏切换 / 旁观者飞行速度
 * </pre>
 *
 * <p>「界面滚动」与「快捷栏滚动」在这里本来就是两个<b>互斥分支</b>，
 * 所以只要在 {@code @At("HEAD")} 改参数时判一次 {@code Minecraft.screen != null}
 * （{@link #scaleWheelDelta(double)} 内部做），
 * 就能做到「加速所有界面、<b>不影响快捷栏</b>」—— 与 half 文档口径一致。</p>
 *
 * <h2>注入器选择</h2>
 *
 * <p>用 {@code @ModifyVariable(argsOnly = true, at = @At("HEAD"))}：
 * 它是<b>回调类</b>注入器，可以任意叠加，不会像 {@code @ModifyArgs}/{@code @Redirect}
 * 那样和别家模组在同一个 {@code INVOKE} 上撞成 {@code Redirect conflict}。</p>
 *
 * <p>现成环境里的 {@code SmoothScroll}（{@code smsk.smoothscroll.mixin.Hotbar.MouseMixin}）
 * 确实也注入 {@code MouseHandler.onMouseScroll}（refmap：
 * {@code Lnet/minecraft/class_312;method_1598(JDD)V}），但它用的是
 * {@code @Inject(at = HEAD/TAIL)} 且只读
 * {@code player.getInventory().getSelectedSlot()} 做快捷栏回绕动画，
 * 既不改参数也不重定向 —— 与本 mixin 不冲突；
 * 而它读的是<b>参数值</b>还是只看槽位与我们的放大无关（它不用滚动量）。</p>
 *
 * <p>关闭功能 / 没有按住加速键 / 没有界面时，两个回调都原样返回入参，
 * 行为逐位等价于原版。</p>
 *
 * <h2>与其它两层不会双重加速</h2>
 *
 * <p>本层放大的是「滚轮增量」，而原版列表控件（{@code AbstractScrollAreaMixin} 的目标）
 * 会消费同一个增量并再读一次倍率。{@link #scaleWheelDelta(double)}
 * 在真正放大时记下时间戳，列表层调用的
 * {@link #getMultiplier()} 在该事件窗口内返回 1；
 * malilib 层则改用 {@link #getMalilibMultiplier()}
 * （malilib 根本不用增量，只用写死的 ±3，必须拿到真实倍率）。
 * 细节与理由见对应类的注释。</p>
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerScrollMixin
{
    /**
     * 放大水平滚轮增量（LVT slot 3 = {@code xOffset}）。
     *
     * <p>注入点在方法体最前（HEAD），参数一定还没被任何逻辑改写；
     * 只有一处候选，不需要 {@code ordinal}。</p>
     */
    @ModifyVariable(method = "onScroll", at = @At("HEAD"), argsOnly = true, index = 3)
    private double xtweak$fasterGuiScrollHorizontal(double xOffset)
    {
        return FasterGuiScrolling.scaleWheelDelta(xOffset);
    }

    /**
     * 放大垂直滚轮增量（LVT slot 5 = {@code yOffset}）—— 真正天天用到的那个。
     *
     * <p>malilib 的 {@code WidgetListBase.onMouseScrolled} 会把这个值丢掉、
     * 改用写死的 ±3，所以 malilib 界面另由 {@code WidgetListBaseMixin} 放大那个常量；
     * 两者在 malilib 界面上不会叠乘（原因见对应类的注释）。</p>
     */
    @ModifyVariable(method = "onScroll", at = @At("HEAD"), argsOnly = true, index = 5)
    private double xtweak$fasterGuiScrollVertical(double yOffset)
    {
        return FasterGuiScrolling.scaleWheelDelta(yOffset);
    }
}
