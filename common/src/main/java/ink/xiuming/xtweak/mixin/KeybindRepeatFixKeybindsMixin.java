package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.feature.fix.KeybindRepeatFix;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * <b>按键绑定连点修复</b>的<b>第二道防线</b>：把「攻击 / 交互」绑定每 tick 真正生效的点击
 * 限制成 <b>一次</b>。
 *
 * <h2>1. 为什么要在 {@code handleKeybinds} 里再拦一道</h2>
 *
 * <p>第一道防线（{@link KeybindRepeatFixMixin}）修的是<b>根因</b>：键盘自动重复事件
 * 也被算成一次点击，把 {@code KeyMapping.clickCount} 越加越多。但它成立的前提是
 * 「那一次重复事件确实被我们识别出来了」。</p>
 *
 * <p>实机反馈「根因那层加上之后观感仍是高频」，而离线无法复现 ——
 * 于是这里再加一层<b>结果侧</b>的兜底：不管多出来的 {@code clickCount} 来自哪里，
 * 一个 tick 里只让一发变成真实动作。这层不依赖任何事件判定，只看结果。</p>
 *
 * <h2>2. 靶点（javap 实测，intermediary）</h2>
 *
 * <pre>
 * net.minecraft.class_310.method_1508()          = Minecraft.handleKeybinds
 *   ... 699..720:  while (options.keyAttack.consumeClick()) flag |= startAttack();
 *                          ^ 偏移 706 的 class_304.method_1436()Z   ← ordinal 14
 *   ... 722..740:  while (options.keyUse.consumeClick())    startUseItem();
 *                          ^ 偏移 729 的 class_304.method_1436()Z   ← ordinal 15
 * </pre>
 *
 * <p>{@code method_1508} 里 {@code method_1436}（{@code consumeClick()}）一共出现
 * <b>18 次</b>：前 11 次是「旁白 / 快捷栏 / 背包 / 视角 / 截图」等一键一发的判定，
 * 接着 3 次是「正在使用物品时把点击直接丢掉」的排空循环（偏移 658/674/690），
 * 第 <b>14 / 15</b> 个（偏移 706 / 729）才是攻击 / 交互真正产生动作的那两次。
 * 真正产生动作的循环正是我们要限的那个，所以只重定向 ordinal 14 与 15，其余 16 处保持原版。</p>
 *
 * <p>{@code method_1436} 在 {@code method_1508} 里是唯一候选（同一成员选择器 18 个候选），
 * 所以这里必须写 {@code ordinal}；ordinal 越界会在启动期报 {@code InjectionError}，
 * AtAudit 也会把它标成 CRASH-ORDINAL —— 两道保险都指向「写错就炸得很响」。</p>
 *
 * <h2>3. 为什么重定向成「返回 false」不会破坏按住</h2>
 *
 * <p>按住时的「持续挖掘 / 持续放置」在原版走的是
 * {@code keyAttack.isDown()} / {@code keyUse.isDown()} 那两条<b>每 tick 一次</b>的路径
 * （偏移 798 / 832 起），与 {@code consumeClick()} 无关。
 * 这里拦掉的只是「同一个 tick 里多出来的第二发及以后」，所以按住节奏与原版逐字一致。</p>
 *
 * <p>开关关闭时：{@link KeybindRepeatFix#consumeCapped} 第一行就把原方法照调一遍，
 * 等价于没有这个注入。</p>
 */
@Mixin(Minecraft.class)
public abstract class KeybindRepeatFixKeybindsMixin
{
    /**
     * 攻击键（{@code keyAttack}）的 {@code consumeClick()} —— {@code handleKeybinds} 里第 15 个匹配
     * （{@code ordinal = 14}，偏移 706）。
     */
    @Redirect(
            method = "handleKeybinds",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/class_304;method_1436()Z",
                    ordinal = 14,
                    remap = false))
    private static boolean xtweak$capAttackClicks(KeyMapping mapping)
    {
        return KeybindRepeatFix.consumeCapped(mapping);
    }

    /**
     * 交互键（{@code keyUse}）的 {@code consumeClick()} —— {@code handleKeybinds} 里第 16 个匹配
     * （{@code ordinal = 15}，偏移 729）。
     */
    @Redirect(
            method = "handleKeybinds",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/class_304;method_1436()Z",
                    ordinal = 15,
                    remap = false))
    private static boolean xtweak$capUseClicks(KeyMapping mapping)
    {
        return KeybindRepeatFix.consumeCapped(mapping);
    }
}
