package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.SkipLoadingScreenManager;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.InputQuirks;

/**
 * 修「重生之后疾跑被打断」（本功能桥接界面引入的副作用）。
 *
 * <h2>这跟「强制关闭加载屏幕」有什么关系</h2>
 *
 * <p>关系在于：本功能的桥接界面会让鼠标重新抓取的时机与原版不同。
 * 原版 {@code MouseHandler.grabMouse()} 里有一道「重新抓鼠标时把按键状态重置」
 * 的保护（{@code RESTORE_KEY_STATE_AFTER_MOUSE_GRAB}），但那个开关只覆盖了一部分情况。
 * 本实现发现：重生 / 重新抓鼠标之后，按住疾跑键的状态会丢，于是额外补一次
 * {@code KeyMapping.setAll()} 把「当前按下的键」重新同步给 {@code KeyMapping}，
 * 疾跑就不会被打断。</p>
 *
 * <h2>目标类型确认（血泪教训 #1）</h2>
 *
 * <pre>
 * javap -p -cp &lt;minecraft-merged-3e23b60c67-1.21.11-loom.mappings...jar&gt; net.minecraft.client.MouseHandler
 *
 * public class net.minecraft.client.MouseHandler {          &lt;-- <b>是 class，不是 interface</b>
 *   private final net.minecraft.client.Minecraft minecraft;
 *   private boolean mouseGrabbed;
 *   public void grabMouse();
 * }
 * </pre>
 *
 * <p>本 mixin 写成普通 {@code class}（目标也是 class，类型匹配）。</p>
 *
 * <h2>原版 {@code grabMouse} 的字节码，以及本 mixin 为什么改注入方式</h2>
 *
 * <pre>
 * public void grabMouse();
 *   Code:
 *      0: aload_0
 *      1: getfield  #91   // Field minecraft:Lnet/minecraft/client/Minecraft;
 *      4: invokevirtual #541 // Minecraft.isWindowActive:()Z
 *      7: ifne      11
 *     10: return                                   // 窗口不在前台 → 直接返回
 *     11: aload_0
 *     12: getfield  #183 // Field mouseGrabbed:Z
 *     15: ifeq      19
 *     18: return                                   // 鼠标本来就抓着 → 直接返回
 *     19: getstatic #641 // Field net.minecraft/client/input/InputQuirks.RESTORE_KEY_STATE_AFTER_MOUSE_GRAB:Z
 *     22: ifeq      28
 *     25: invokestatic #644 // Method net/minecraft/client/KeyMapping.setAll:()V   &lt;-- 原版自带的补一次
 *     28: aload_0
 *     29: iconst_1
 *     30: putfield  #183 // Field mouseGrabbed:Z   = true
 *     33: ...                                        // getWindow().getScreenWidth()/Height()、xpos/ypos
 *     85: invokestatic #649 // InputConstants.grabOrReleaseMouse(Window, int, double, double)
 *     89: aload_0
 *     93: invokevirtual #653 // Minecraft.setScreen(Screen)   &lt;-- 传 null，就是「清掉界面」
 *     97: ...
 *    111: return
 * </pre>
 *
 * <p><b>另一条注入方式（本实现不采用）：</b></p>
 *
 * <pre>
 * &#64;Inject(method = "grabMouse",
 *         at = &#64;At(value = "HEAD", target = "Lnet/minecraft/client/Minecraft;setScreen(...)V"))
 * public void fixSprint(CallbackInfo ci) {
 *     if (this.minecraft.isWindowActive() &amp;&amp; this.mouseGrabbed &amp;&amp; !InputQuirks.REPLACE_CTRL_KEY_WITH_CMD_KEY) {
 *         KeyMapping.setAll();
 *     }
 * }
 * </pre>
 *
 * <p>也就是「{@code HEAD} 再带一个 {@code target}」，Mixin 会把注入点挪到那条指令处。
 * 本实现<b>不沿用这个写法</b>，改成标准的
 * {@code @Inject(at = @At(value = "INVOKE", target = "...KeyMapping.setAll()V", shift = At.Shift.AFTER))}，
 * 理由是：</p>
 * <ol>
 *   <li>本工程 {@code xtweak-common.mixins.json} 里是 {@code "defaultRequire": 1}，
 *       注入点找不到就是<b>致命崩溃</b>而不是降级。{@code HEAD + target} 属于比较冷门的
 *       用法，而 {@code INVOKE + shift = AFTER} 是 Mixin 最常用的形式，解析更可预期。</li>
 *   <li>目标指令 {@code KeyMapping.setAll()} 在方法里<b>唯一</b>，不存在歧义
 *       （{@code javap} 里 {@code grabMouse} 只有 25 行那一处 {@code invokestatic setAll}）。</li>
 * </ol>
 *
 * <p>条件判断是：{@code isWindowActive() && mouseGrabbed
 * && !InputQuirks.REPLACE_CTRL_KEY_WITH_CMD_KEY}。
 * 注意这里读的 {@code mouseGrabbed} 是<b>赋值前</b>的值
 * （{@code setAll} 在 25 行，{@code putfield mouseGrabbed} 在 28 行，
 * 我们的注入点在 25 行之后、28 行之前）。</p>
 *
 * <p>{@code javap} 确认 {@code InputQuirks} 自身是
 * {@code public class net.minecraft.client.input.InputQuirks}，且
 * {@code public static final boolean REPLACE_CTRL_KEY_WITH_CMD_KEY} 存在；
 * {@code KeyMapping.setAll()} 是 {@code public static void}。</p>
 */
@Mixin(MouseHandler.class)
public class ForceCloseMouseHandlerLoadingMixin
{
    /** 原版 {@code private final Minecraft minecraft;} */
    @Shadow
    @Final
    private Minecraft minecraft;

    /** 原版 {@code private boolean mouseGrabbed;} */
    @Shadow
    private boolean mouseGrabbed;

    /**
     * 在 {@code grabMouse} 里原版调完 {@code KeyMapping.setAll()} 之后，按同样的条件再补一次。
     *
     * <p>只在本功能的「隐藏重配置界面」子开关打开时生效 —— 因为这个补丁本来就是
     * 为了补偿桥接界面造成的鼠标时序差异。关掉开关时原版行为一点不变。</p>
     */
    @Inject(
            method = "grabMouse",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/KeyMapping;setAll()V",
                    shift = At.Shift.AFTER
            )
    )
    private void xtweak$restoreSprintKeysOnMouseGrab(CallbackInfo ci)
    {
        if (SkipLoadingScreenManager.shouldHideReconfigScreen() == false)
        {
            return;
        }

        if (this.minecraft.isWindowActive()
                && this.mouseGrabbed
                && InputQuirks.REPLACE_CTRL_KEY_WITH_CMD_KEY == false)
        {
            KeyMapping.setAll();
        }
    }
}
