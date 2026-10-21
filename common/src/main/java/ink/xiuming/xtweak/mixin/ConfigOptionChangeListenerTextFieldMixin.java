package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import fi.dy.masa.malilib.config.IStringRepresentable;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.config.gui.ConfigOptionChangeListenerTextField;

/**
 * <b>文本框「填了不保存」的修复</b>（2026-10-22）。
 *
 * <h2>现象</h2>
 *
 * <p>在配置界面的任何文本框里输入内容，<b>直接关闭界面 ⇒ 值丢了</b>。
 * 用户反馈「做演示视频的时候在其他槽位也填入不保存」⇒ 不是某个配置项的问题，
 * 是<b>所有</b>文本框都这样。</p>
 *
 * <h2>根因（malilib 0.27.20 字节码核实）</h2>
 *
 * <p>malilib 的 {@code ConfigOptionChangeListenerTextField.onTextChange} 只做一件事：</p>
 * <pre>
 * onTextChange(field):
 *     buttonReset.setEnabled(config.isModified(field.getValue()));   // 只管「重置」按钮的亮灭
 *     return false;
 * </pre>
 *
 * <p>真正把值写进配置的是 {@code WidgetConfigOption} 里的
 * {@code config.setValueFromString(textField.getValue())}，
 * 而它<b>只在「提交」时才被调用</b>（按回车 / 失焦 / 点重置）。</p>
 *
 * <p>⇒ 于是：输入完直接关界面 ⇒ 从没提交过 ⇒ 值没写进配置 ⇒ 关闭时保存的是旧值。
 * （{@code getValueWrapper()} 与 {@code getTextWrapper()} 字节码完全一样，
 * 都返回 {@code EditBox.getValue()}，所以文本框里的值一直是新的，纯粹是没人去写。）</p>
 *
 * <h2>修法</h2>
 *
 * <p>在这里补一次写入：<b>每次文本变化都把当前文本写进配置</b>。
 * 这样「关界面才保存」变成「边打边存」，与玩家的直觉一致，
 * 也顺带修好了所有文本框（不只是某一个配置项）。</p>
 *
 * <p>不影响：重置按钮的亮灭逻辑（仍由原方法负责）、
 * 数值滑块（下拉框 / 滑块走的是各自的类型，不经过这里）。</p>
 */
@Mixin(ConfigOptionChangeListenerTextField.class)
public abstract class ConfigOptionChangeListenerTextFieldMixin
{
    @Shadow
    protected IStringRepresentable config;

    @Shadow
    protected GuiTextFieldGeneric textField;

    @Inject(
            method = "onTextChange(Lfi/dy/masa/malilib/gui/GuiTextFieldGeneric;)Z",
            at = @At("RETURN"))
    private void xtweak$commitOnEveryChange(GuiTextFieldGeneric field,
            CallbackInfoReturnable<Boolean> cir)
    {
        try
        {
            String text = field.getValue();

            if (text == null)
            {
                return;
            }

            // 已经是当前值就别重复写（避免每次按键都触发配置变更事件）
            if (text.equals(this.config.getStringValue()) == false)
            {
                this.config.setValueFromString(text);
            }
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 写入失败不影响界面
        }
    }
}
