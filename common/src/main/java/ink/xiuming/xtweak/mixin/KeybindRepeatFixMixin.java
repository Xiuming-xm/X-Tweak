package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.platform.InputConstants;

import ink.xiuming.xtweak.feature.fix.KeybindRepeatFix;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;

/**
 * <b>按键绑定连点修复</b>的注入层 —— 判定逻辑全在 {@link KeybindRepeatFix}，
 * 本类只负责「算一次布尔」+「跳过那一次 {@code KeyMapping.click}」。
 *
 * <h2>1. 目标类是 class（硬约束第 1 条，javap 实测）</h2>
 * <pre>
 * javap -p -classpath &lt;1.21.11 官方映射 jar&gt; net.minecraft.client.KeyboardHandler
 *   → public class net.minecraft.client.KeyboardHandler { ... }
 * </pre>
 * <p>所以本 mixin 写成 {@code public abstract class}（不是 interface）。
 * 本类不 {@code @Shadow} 任何东西 —— 需要的一切（{@code Minecraft.getInstance()}、
 * {@code options.keyAttack/keyUse}）都是公开 API（javap 实测：
 * {@code Minecraft.options} 与 {@code Options.keyAttack/keyUse} 均为 {@code public final}）。</p>
 *
 * <h2>2. 为什么是「两处配合」而不是「HEAD 直接 cancel」（本版修正）</h2>
 *
 * <p>上一版在 {@code keyPress} 的 HEAD 用 {@code ci.cancel()} 取消整个方法。
 * 那样确实能去掉多余的 {@code clickCount}，但它同时吃掉了方法开头的一行原版逻辑：</p>
 * <pre>
 * KeyboardHandler.keyPress（intermediary method_1466，javap -p -c 实测）:
 *    0: aload_0 / 1: getfield field_1678:Lnet/minecraft/class_310;      // minecraft
 *    4: invokevirtual class_310.method_22683:()Lnet/minecraft/class_1041;   // getWindow()
 *    9: lload_1 / 10: ... / 16: ifeq 20 / 19: return                    // 不是本窗口的事件 ⇒ 直接返回
 *   20: aload_0 / 21: getfield field_1678:Lnet/minecraft/class_310;      // minecraft
 *   24: invokevirtual class_310.method_61964:()Lnet/minecraft/class_9919;   // getFramerateLimitTracker()
 *   27: invokevirtual class_9919.method_61939:()V                        // onInputReceived()
 * </pre>
 * <p>偏移 20–27 的 {@code FramerateLimitTracker.onInputReceived()} 是「最近有没有输入」的续期，
 * 原版靠它决定要不要降到 AFK 档的帧率上限。HEAD 一 cancel，键盘自动重复事件就再也不会续期这个计时，
 * 于是「把攻击/交互键绑到键盘、按住不放、又 60 秒不动鼠标」时帧率上限可能被降到 AFK 档。
 * 只影响限帧、不影响动作，但这是上一版注释里没有交代的真实偏差，
 * 所以本版把作用面收窄成「只跳过那一次 {@code KeyMapping.click}」，{@code keyPress} 的其余部分
 * 一律交给原版跑完。</p>
 *
 * <h2>3. 现在的两处注入（判定条件与上一版逐字相同，只换了执行位置）</h2>
 *
 * <h3>第一处：HEAD 只计算并记下（不 cancel、不碰任何原版状态）</h3>
 * <p>{@code keyPress} 在目标类里只有一个重载，HEAD 是第一条指令 ⇒ 命中数恰好 1。
 * 它把「本次是不是要被拦掉」写进 {@link #xtweak$suppressRepeatClick}。
 * <b>每次 keyPress 的 HEAD 都会重写这个字段</b>，所以不存在陈旧值 ——
 * 即使上一次因为界面/截图等分支提前 return 而没走到重定向点，也不会串味。</p>
 *
 * <h3>第二处：只重定向那一次 {@code KeyMapping.click}</h3>
 * <pre>
 * keyPress 尾部（intermediary javap -p -c 实测）:
 * 1238: aload 11 / 1240: iconst_1
 * 1241: invokestatic class_304.method_1416:(Lnet/minecraft/class_3675$class_306;Z)V   // KeyMapping.set(key,true)
 * 1244: aload 11
 * 1246: invokestatic class_304.method_1420:(Lnet/minecraft/class_3675$class_306;)V     // KeyMapping.click(key)
 * 1249: return
 * </pre>
 * <p>映射核对（`1.21.11-mappings.tiny` + intermediary jar 逐条 javap）：</p>
 * <ul>
 *   <li>{@code class_304} = {@code net.minecraft.client.KeyMapping}</li>
 *   <li>{@code method_1420 (Lfyc$a;)V} = {@code click}；{@code fyc$a} = {@code class_3675$class_306}
 *       = {@code com.mojang.blaze3d.platform.InputConstants$Key}</li>
 *   <li>{@code method_1416 (Lfyc$a;Z)V} = {@code set}（不是我们要动的那个）</li>
 * </ul>
 * <p><b>候选数 = 1</b>：在整个 {@code class_309}（KeyboardHandler）的字节码里，
 * {@code method_1420} 只出现一次，就在上面偏移 1246；所以不需要 {@code ordinal}，
 * 也不会误伤 {@code set} 或其它调用。</p>
 *
 * <p>重定向回调只做一件事：本次 {@code xtweak$suppressRepeatClick} 为真就<b>什么都不做</b>
 * （== 不累加 {@code clickCount}，即「跳过这一发点击」）；否则原样调用 {@code KeyMapping.click(key)}。
 * 回调用<b>非 static</b> 写（要读实例字段）—— 工程里对 static 目标使用实例回调已有先例
 * （{@code BoatFreeViewMixin} 重定向 static 的 {@code Mth.clamp}）；形参用<b>擦除后</b>的类型
 * {@link InputConstants.Key}，返回值与目标一致（void）。</p>
 *
 * <h3>为什么 AFK 计时现在一定会执行</h3>
 * <p>重定向点位于偏移 1246，而 {@code onInputReceived()} 位于偏移 20–27 ——
 * <b>在同一条方法体的更早位置，且本次不再取消方法</b>，所以只要窗口校验（偏移 9–19）通过，
 * 这一行必然执行；它与重定向点之间没有任何「提前 return」把两者隔开。
 * 换句话说：本版只让「偏移 1246 那一条 invokestatic」消失，偏移 0–1245 与 1249 的原版指令一条不少。</p>
 *
 * <h2>4. 与其它模组的注入共存（本机实测，不是推测）</h2>
 * <p>{@code KeyboardHandler.keyPress} 上已有的注入是 malilib 的
 * {@code fi.dy.masa.malilib.mixin.input.MixinKeyboard}：它是
 * {@code @Inject(method = "method_1466", at = @At(target = "Lnet/minecraft/class_309;field_1682:J"))}
 * + {@code ci.cancel()}（{@code field_1682} = {@code debugCrashKeyTime}，在 {@code keyPress} 里的
 * {@code getfield} 位于偏移 124），<b>注入形式是 Inject 而不是 Redirect</b>，
 * 而且落在偏移 20–27 之后、偏移 1246 之前。所以：①两个 Inject 在同一方法里可以共存；
 * ②本类的 HEAD 在它之前执行，只写自己的 {@code @Unique} 字段，不影响它的判断；
 * ③<b>没有任何第三方对偏移 1246 那条 {@code method_1420} 调用做 Redirect</b>，
 * 不存在 Redirect 冲突（本机对 malilib 0.27.20 的 mixin 配置与相关类逐个 javap 核对过）。</p>
 *
 * <h2>5. 开关关闭时的行为</h2>
 * <p>HEAD 回调第一行就因 {@link KeybindRepeatFix#isEnabled()} 为 false 而 return，
 * {@link #xtweak$suppressRepeatClick} 保持 false，重定向回调于是原样调用
 * {@code KeyMapping.click(key)} —— 两处都对原版零影响，行为逐字不变。</p>
 */
@Mixin(KeyboardHandler.class)
public abstract class KeybindRepeatFixMixin
{
    /**
     * 本次 {@code keyPress} 是否要跳过那一次 {@code KeyMapping.click}。
     *
     * <p>{@code @Unique}：本字段由 Mixin 合并进 {@code KeyboardHandler} 自己，
     * 不 {@code @Shadow} 也不碰原版任何字段。{@code KeyboardHandler} 只有一个实例、
     * 输入全在渲染线程，所以一个普通布尔就够。</p>
     *
     * <p>不写字段初始化式：JVM 默认值就是 false，而 HEAD 回调每次都会重新赋值，
     * 因此不存在「第一次事件读到脏值」的情况。</p>
     */
    @Unique
    private boolean xtweak$suppressRepeatClick;

    /**
     * <b>只算、只记</b>：本次键盘事件是不是要被拦掉的「自动重复造成的多余点击」。
     *
     * <p>不 cancel、不改返回值、不写原版任何状态。</p>
     */
    @Inject(method = "keyPress", at = @At("HEAD"))
    private void xtweak$markRepeatKeybindClick(long window, int action, KeyEvent event, CallbackInfo ci)
    {
        if (KeybindRepeatFix.isEnabled() == false)
        {
            // 开关关闭：连这个布尔都不算，保持 false，让下面的重定向原样调用原方法
            return;
        }

        this.xtweak$suppressRepeatClick = KeybindRepeatFix.shouldSuppressRepeatClick(action, event);
    }

    /**
     * <b>只拦那一次点击</b>：{@code KeyMapping.click(InputConstants.Key)}。
     *
     * <p>为真就什么都不做（＝这一发不多记一次点击），否则原样转调原方法。
     * 这一处是本功能<b>唯一</b>改变原版行为的地方，而它改变的只是「{@code clickCount} 加不加一」。</p>
     */
    @Redirect(
            method = "keyPress",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/class_304;method_1420(Lnet/minecraft/class_3675$class_306;)V")
    )
    private void xtweak$skipRepeatKeybindClick(InputConstants.Key key)
    {
        if (this.xtweak$suppressRepeatClick)
        {
            // 键盘自动重复：这一发不是玩家新按的，跳过（不改 isDown、不影响 keyPress 的其它任何一行）
            KeybindRepeatFix.countSkippedRepeatClick();

            return;
        }

        KeyMapping.click(key);
    }
}
