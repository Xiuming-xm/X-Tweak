package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import fi.dy.masa.malilib.gui.widgets.WidgetListBase;
import ink.xiuming.xtweak.feature.FasterGuiScrolling;

/**
 * 快速界面滚动 —— <b>malilib 列表层</b>（malilib 模组的配置界面 / X-Tweak 等配置页）。
 *
 * <p>直接沿用 half 的 {@code WidgetListBaseMixin}：</p>
 *
 * <pre>
 * &#64;Mixin(value = WidgetListBase.class, remap = false)
 * public abstract class WidgetListBaseMixin {
 *     &#64;ModifyArg(method = "onMouseScrolled",
 *         at = &#64;At(value = "INVOKE",
 *             target = "Lfi/dy//malilib/gui/widgets/WidgetListBase;offsetSelectionOrScrollbar(IZ)V"),
 *         index = 0, remap = false)
 *     private int half$accelerateMaLiLibScrolling(int amount) {
 *         return amount * .getMultiplier();
 *     }
 * }
 * </pre>
 *
 * <h2>javap 核对（malilib 0.27.20，{@code javap -p -c WidgetListBase}）</h2>
 *
 * <p>{@code public boolean onMouseScrolled(double,double,double,double)}（偏移 260 起）
 * 里 {@code offsetSelectionOrScrollbar(IZ)V} 的 {@code invokevirtual}
 * <b>只出现 1 次</b>（偏移 80），所以不写 {@code ordinal} 也是唯一命中
 * （{@code defaultRequire: 1} 下不会撞多候选）。而且它的入参是<b>写死的常量</b>：</p>
 *
 * <pre>
 * 65: aload_0
 * 66: dload         7          // 滚轮纵向增量，只是拿来判方向
 * 68: dconst_0
 * 69: dcmpg
 * 70: ifge          77
 * 73: iconst_3                  // 往下滚 → +3
 * 74: goto          79
 * 77: bipush        -3         // 往上滚 → -3
 * 79: iconst_0                  // bl = false → 走 scrollBar.offsetValue(amount)
 * 80: invokevirtual offsetSelectionOrScrollbar:(IZ)V
 * </pre>
 *
 * <p>即 malilib <b>丢弃滚轮增量、写死每次 ±3 行</b>。所以这一层放大那个常量是有效的；
 * 但正因为增量被丢弃，这一层<b>只对 malilib 列表控件有效</b>，
 * 想加速原版 / 其它模组的界面必须另外放大滚轮增量本身，
 * 见 {@link MouseHandlerScrollMixin}（本次新增的第二层）。两层不会叠乘：
 * 增量在 malilib 侧被丢掉，而 ±3 在非 malilib 侧不存在。</p>
 *
 * <p><b>关于「按了没感觉」</b>：产物里本注解完好，且 {@code defaultRequire: 1}
 * 没有在启动期报错，可以确认这一层<b>确实注入成功了</b> ——
 * 旧版本的问题不在这一处，而在它<b>只覆盖了 malilib 列表</b>。
 * 现已由 {@link MouseHandlerScrollMixin} 补齐通用层。</p>
 *
 * <p>{@code @ModifyArg(index = 0)} 的 {@code index} 不含接收者（本方法是实例方法，
 * 参数表为 {@code (int, boolean)}，index 0 就是那个 int）。目标在 malilib 里
 * （非重映射目标），所以 {@code remap = false}。</p>
 */
@Mixin(value = WidgetListBase.class, remap = false)
public abstract class WidgetListBaseMixin
{
    @ModifyArg(
            method = "onMouseScrolled",
            at = @At(value = "INVOKE",
                    target = "Lfi/dy/masa/malilib/gui/widgets/WidgetListBase;offsetSelectionOrScrollbar(IZ)V"),
            index = 0,
            remap = false)
    private int xtweak$fasterGuiScroll(int amount)
    {
        // 用 getMalilibMultiplier()（真实倍率）而不是 getMultiplier()：
        // malilib 把滚轮增量丢掉了、只用写死的 ±3，所以它必须自己乘倍率；
        // 而 getMultiplier() 会在「本次滚轮事件已被 MouseHandlerScrollMixin 放大过」时返回 1
        // （那是给会消费同一份增量的列表层用的去重语义）。
        return amount * FasterGuiScrolling.getMalilibMultiplier();
    }
}
