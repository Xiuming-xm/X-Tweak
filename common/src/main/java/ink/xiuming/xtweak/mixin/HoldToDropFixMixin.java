package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.fix.HoldToDropFix;
import net.minecraft.client.Minecraft;

/**
 * <b>长按丢弃修复</b>的唯一注入点：{@code Minecraft.handleKeybinds} 的 <b>HEAD</b>。
 *
 * <h2>为什么选 HEAD 而不是重定向 {@code keyDrop.consumeClick()}</h2>
 *
 * <p>重定向那条调用需要写 {@code ordinal}，而 {@code handleKeybinds} 里
 * {@code consumeClick()} 一共出现 <b>18 次</b>；本工程另一个功能
 * （{@code KeybindRepeatFixKeybindsMixin}）已经在同一方法里按 ordinal 14 / 15
 * 重定向了攻击 / 交互两处。<b>重定向会替换掉原指令</b>，两个 mixin 谁先应用会让对方的
 * ordinal 偏移一位 —— 那是「时灵时不灵」的隐患。</p>
 *
 * <p>所以这里改用 <b>HEAD 注入 + 自己驱动</b>：</p>
 * <ol>
 *   <li>HEAD 里把 {@code keyDrop} 的点击全部消费掉 ⇒ 原版那个循环什么都不做，不会重复丢；</li>
 *   <li>再用与原版循环体<b>完全相同</b>的两步
 *       （{@code player.drop(hasControlDown())} + 成功才 {@code swing(MAIN_HAND)}）自己丢。</li>
 * </ol>
 *
 * <p>好处：不碰任何原版指令、不需要 ordinal、与其它功能零 ordinal 竞争；
 * 代价只是「原版那个循环体的三行逻辑」在本工程里复制了一份（语义逐条对齐，
 * 见 {@code feature/fix/HoldToDropFix} 的类注释与 javap 依据）。</p>
 *
 * <p>开关关闭时：HEAD 回调第一行就返回，原版方法体一个字节都不变。</p>
 */
@Mixin(Minecraft.class)
public abstract class HoldToDropFixMixin
{
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void xtweak$holdToDrop(CallbackInfo ci)
    {
        HoldToDropFix.onHandleKeybinds();
    }
}
