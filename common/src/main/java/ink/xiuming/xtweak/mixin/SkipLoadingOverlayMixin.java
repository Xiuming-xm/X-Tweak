package ink.xiuming.xtweak.mixin;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import ink.xiuming.xtweak.feature.SkipLoadingScreenManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;

/**
 * 强制跳过<b>资源包加载界面</b>的淡入淡出
 * （较早版本
 * 的 {@code mixin/加载遮罩相关实现.java}）。
 *
 * <h2>目标类型确认（血泪教训 #1：先 javap 再写 @Mixin）</h2>
 *
 * <pre>
 * javap -p -cp &lt;minecraft-merged-3e23b60c67-1.21.11-loom.mappings...jar&gt; \
 *     net.minecraft.client.gui.screens.LoadingOverlay
 *
 * public class net.minecraft.client.gui.screens.LoadingOverlay
 *         extends net.minecraft.client.gui.screens.Overlay      &lt;-- <b>是 class，不是 interface</b>
 *   private final net.minecraft.client.Minecraft minecraft;      &lt;-- @Shadow 目标（final）
 *   private final boolean fadeIn;                                &lt;-- @ModifyExpressionValue 目标
 *   private long fadeOutStart;                                   &lt;-- @Shadow 目标（非 final）
 *   public void render(net.minecraft.client.gui.GuiGraphics, int, int, float);   &lt;-- 注入方法，非 final
 *   private boolean isReadyToFadeOut();                          &lt;-- 注入方法，非 final
 * </pre>
 *
 * <p>本 mixin 写成 {@code abstract class}（目标也是 class，类型匹配）。
 * 反过来如果目标是 <b>interface</b>，mixin 类自身必须写成 interface，
 * 否则启动时直接 {@code InvalidMixinException: @Mixin target type mismatch} ——
 * 本工程有 {@code defaultRequire: 1}，属于致命错误。</p>
 *
 * <h2>原版这里在等什么</h2>
 *
 * <p>1.21.11 的 {@code LoadingOverlay} 在资源重载（启动、切资源包、{@code F3+T}）时盖在最上层。
 * 原版给它的存活时间<b>强行加了下限</b>：</p>
 *
 * <pre>
 * javap -p -c ... net.minecraft.client.gui.screens.LoadingOverlay
 *
 * public static final long FADE_OUT_TIME;   // = 1000ms
 * public static final long FADE_IN_TIME;    // =  500ms
 *
 * public void render(GuiGraphics, int, int, float):
 *     17: aload_0
 *     18: getfield  #79   // Field fadeIn:Z          &lt;-- 本 mixin 的 @ModifyExpressionValue 就钉在这条读点
 *     21: ifeq      41
 *     24: aload_0
 *     25: getfield  #71   // Field fadeInStart:J
 *     28: ldc2_w    #66   // long -1l
 *     31: lcmp
 *     32: ifne      41
 *     35: aload_0
 *     36: lload     7     // Util.getMillis()
 *     38: putfield  #71   // Field fadeInStart:J     &lt;-- 淡入计时从「第一次渲染」才开始
 *     41: aload_0
 *     42: getfield  #69   // Field fadeOutStart:J
 *     45: ldc2_w    #66   // long -1l
 *     48: lcmp
 *     49: ifle      66
 *     ...
 *
 * private boolean isReadyToFadeOut():
 *      0: aload_0
 *      1: getfield  #79   // Field fadeIn:Z
 *      4: ifeq      33
 *      7: aload_0
 *      8: getfield  #71   // Field fadeInStart:J
 *     11: ldc2_w    #66   // long -1l
 *     14: lcmp
 *     15: ifle      37
 *     18: invokestatic #118 // Util.getMillis:()J
 *     21: aload_0
 *     22: getfield  #71   // Field fadeInStart:J
 *     25: lsub
 *     26: ldc2_w    #40   // long 1000l            &lt;-- 淡入期间还额外要求「已经过了 1000ms」
 *     29: lcmp
 *     30: iflt      37
 *     33: iconst_1
 *     34: goto      38
 *     37: iconst_0
 *     38: ireturn
 * </pre>
 *
 * <p>所以原版即使资源几毫秒就重载完，也至少要等
 * {@code fadeIn(500ms)} + {@code isReadyToFadeOut()} 里的 {@code 1000ms} + {@code fadeOut(1000ms)}。
 * 把三处一起拆掉，这就是 README 里「HEAVILY reduces resource pack loading screen duration」。
 * <b>本 mixin 不改变任何资源加载行为，只是不等这个动画。</b></p>
 *
 * <h2>注入点表</h2>
 *
 *
 * <h2>关闭开关时的行为</h2>
 *
 * <p>三个注入点全部先查 {@link SkipLoadingScreenManager#shouldSkipResourcePackOverlay()}：
 * 返回 false 时，{@code @ModifyExpressionValue} 原样返回 {@code original}（原版 getfield 读到的值），
 * {@code isReadyToFadeOut} 不设返回值，{@code render} 的 TAIL 什么都不做
 * —— <b>逐字节等价于原版</b>。</p>
 *
 * <p>本 mixin 注册在 {@code fabric/src/main/resources/xtweak-common.mixins.json} 的 {@code client}
 * 数组里，专用服务端不会加载，双重保证「纯客户端」。</p>
 */
@Mixin(LoadingOverlay.class)
public abstract class SkipLoadingOverlayMixin
{
    /** 原版字段 {@code private final Minecraft minecraft;}（javap 第 17 行） */
    @Shadow
    @Final
    private Minecraft minecraft;

    /** 原版字段 {@code private long fadeOutStart;}（javap），非 final，可直接读 */
    @Shadow
    private long fadeOutStart;

    /**
     * 注入点 1：把 {@code render} 里所有读 {@code fadeIn} 的表达式值改成 {@code false}。
     *
     * <p>1.21.11 的 {@code render} 里 {@code getfield fadeIn:Z} 实测<b>正好两处</b>（偏移 18 与 207）。
     * 这里用 MixinExtras 的 {@code @ModifyExpressionValue} 匹配<b>全部</b>读点，<b>不需要 ordinal</b>：
     * 原版将来在 {@code render} 里再加一处 {@code getfield fadeIn}，这里会自动覆盖；
     * 而原先两个按 ordinal 点名的 {@code @Redirect} 会因为候选数变化变成启动崩溃
     * （本工程 {@code defaultRequire: 1}）。</p>
     *
     * <p>开关关闭时返回原表达式值（{@code original}），完全保持原版语义。</p>
     */
    @ModifyExpressionValue(
            method = "render",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/gui/screens/LoadingOverlay;fadeIn:Z",
                    opcode = Opcodes.GETFIELD
            )
    )
    private boolean xtweak$skipFadeIn(boolean original)
    {
        // 匹配 render() 里全部 getfield fadeIn 读点（1.21.11 实测 2 处：偏移 18 / 207），
        // 原版将来再加读点也会自动覆盖，不再依赖 ordinal。
        return SkipLoadingScreenManager.shouldSkipResourcePackOverlay() ? false : original;
    }

    /**
     * 注入点 2：让「可以开始淡出」恒为 true。
     *
     * <p>用 {@code @ModifyReturnValue} 把返回值改成 {@code true}，开关关闭时原样返回 {@code original}。</p>
     */
    @ModifyReturnValue(method = "isReadyToFadeOut", at = @At("RETURN"))
    private boolean xtweak$forceReadyToFadeOut(boolean original)
    {
        return SkipLoadingScreenManager.shouldSkipResourcePackOverlay() ? true : original;
    }

    /**
     * 注入点 3：淡出一开始就把 overlay 摘掉，不再等满 1000ms。
     *
     * <p>1.21.11 的摘除入口是
     * {@code Minecraft.setOverlay(Overlay)}（不是 {@code Gui}）。</p>
     */
    @Inject(method = "render", at = @At("TAIL"))
    private void xtweak$closeOverlayImmediately(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci)
    {
        if (SkipLoadingScreenManager.shouldSkipResourcePackOverlay() && this.fadeOutStart != -1L)
        {
            this.minecraft.setOverlay(null);
        }
    }
}
