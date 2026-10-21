package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import ink.xiuming.xtweak.feature.FasterGuiScrolling;
import net.minecraft.client.gui.components.AbstractScrollArea;

/**
 * 快速界面滚动 —— <b>原生</b>界面部分。
 *
 * <p>与 {@link WidgetListBaseMixin}（malilib 界面）互补、互不重复：
 * malilib 是独立 GUI 框架，不继承 {@code AbstractScrollArea}，
 * 所以两边各管一半，不会双重加速。</p>
 *
 * <p>注入点来自对常见的分析与 1.21.11 字节码核对：</p>
 * <pre>
 * net.minecraft.client.gui.components.AbstractScrollArea#mouseScrolled(DDDD)Z
 *   9: aload_0
 *  11: invokevirtual scrollAmount:()D
 *  14: dload 7            // scrollY —— 就是这个参数
 *  17: invokevirtual scrollRate:()D
 *  20: dmul
 *  21: dsub
 *  22: invokevirtual setScrollAmount:(D)V
 * </pre>
 *
 * <p>参数槽位：{@code this=0, x=1, y=3, scrollX=5, scrollY=7}（double 各占两个槽），
 * 所以 {@code index = 7} 精确定位到 scrollY，不依赖 LVT。</p>
 *
 * <p>选这个点而不是 {@code MouseHandler.onScroll → Screen.mouseScrolled} 的原因：
 * 后者会先乘一次、随后 malilib 的 {@code WidgetListBase.onMouseScrolled} 再乘一次 → 双重加速；
 * 而 {@code AbstractScrollArea} 是原版所有可滚动列表
 * （{@code AbstractSelectionList → AbstractContainerWidget → AbstractScrollArea}）的真正消费点，
 * 覆盖原版选项页/资源包页/进度页等，又完全不碰 malilib。</p>
 */
@Mixin(AbstractScrollArea.class)
public abstract class AbstractScrollAreaMixin
{
    @ModifyVariable(method = "mouseScrolled", at = @At("HEAD"), argsOnly = true, index = 7)
    private double xtweak$fasterGuiScroll(double scrollY)
    {
        return scrollY * FasterGuiScrolling.getMultiplier();
    }
}
