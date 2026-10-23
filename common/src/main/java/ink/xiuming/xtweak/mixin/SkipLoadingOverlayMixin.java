package ink.xiuming.xtweak.mixin;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.textures.GpuTexture;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import ink.xiuming.xtweak.feature.SkipLoadingScreenManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.resources.Identifier;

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
    /**
     * 注入点 2（<b>已删除，2026-10-23</b>）：原实现在这里把 {@code isReadyToFadeOut()}
     * 强制改成 {@code true}，并配合注入点 3 立刻 {@code setOverlay(null)}。
     *
     * <p><b>那是错误且危险的</b>：原版 {@code LoadingOverlay} 的 {@code isReadyToFadeOut()}
     * 正是「资源重载已经跑完」的判据，而 {@code LoadingOverlay} 又负责在加载期间
     * <b>吃掉所有输入</b>。把它强制成 true 等于「不管加载完没完就把遮罩摘掉」——
     * 结果：材质包还在后台重载时标题界面就已经可交互，玩家点进服务器后
     * 世界开始渲染，而 {@code EntityRenderManager} 的渲染器表 / {@code ParticleSpriteManager}
     * 的贴图集还没重建 ⇒ {@code NullPointerException} 崩溃
     * （2026-10-23 用户实测：卡在 1/3 + 一进服就崩，两份崩溃报告都是这两个 null）。</p>
     *
     * <p>现在只保留注入点 1（把<b>淡入动画</b>跳过），遮罩本体与
     * 「加载完成才允许淡出」的原版判据一律不动 —— 既提速又不会提前放行输入。</p>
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
     * <b>「静默加载条」兜底层：在这段时间里把 GuiGraphics 的绘制全部吞掉</b>。
     *
     * <p>只在这一小段里置位，所以原版/其它模组的正常界面绘制完全不受影响；
     * 带 250ms 时效保护（见 {@code SkipLoadingScreenManager#isSilencingOverlayDraw}）。</p>
     */
    @Inject(method = "render", at = @At("HEAD"))
    private void xtweak$silentBegin(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci)
    {
        if (SkipLoadingScreenManager.shouldSilenceLoadingBar())
        {
            SkipLoadingScreenManager.beginLoadingOverlayRender();
        }
    }

    /** 渲染结束：复位标志。 */
    @Inject(method = "render", at = @At("RETURN"))
    private void xtweak$silentEnd(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci)
    {
        SkipLoadingScreenManager.endLoadingOverlayRender();
    }

    /**
     * <b>「静默加载条」：吞掉遮罩自己画的那层暗色底</b>。
     *
     * <p>{@code render} 里对 {@code GuiGraphics.fill(IIIII)V} 的调用 javap 实测正好两处
     * （偏移 187 / 301，分别是淡入段与淡出段的底色），两处参数完全相同。</p>
     *
     * <p><b>为什么按 ordinal 分开写两个 handler</b>：{@code @WrapOperation} 与 {@code @Redirect}
     * 一样<b>要求候选唯一</b>，多重匹配会在启动时抛
     * {@code CRASH-MULTI: 2 candidates, WrapOperation takes exactly 1}（本工程 ASM 审计实测拦到过）。
     * {@code @ModifyExpressionValue} 才允许多重匹配，但它是「改返回值」的，对 void 的
     * {@code fill} 用不了。</p>
     *
     * <p>ordinal 的风险在这里是<b>可控</b>的：两处 {@code require = 0}，万一将来版本只剩一处、
     * 或改成三处，最坏结果是「底色照旧画出来」这种纯视觉回退，<b>不会崩</b> ——
     * 也不会让遮罩摘不掉（状态机完全没碰）。</p>
     */
    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V",
                    ordinal = 0
            ),
            require = 0)
    private static void xtweak$silentOverlayFill0(GuiGraphics graphics, int x1, int y1, int x2, int y2,
            int color, Operation<Void> original)
    {
        xtweak$silentFill(graphics, x1, y1, x2, y2, color, original);
    }

    /** 第二处底色（淡出段），与上一处同体，见 {@link #xtweak$silentOverlayFill0}。 */
    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V",
                    ordinal = 1
            ),
            require = 0)
    private static void xtweak$silentOverlayFill1(GuiGraphics graphics, int x1, int y1, int x2, int y2,
            int color, Operation<Void> original)
    {
        xtweak$silentFill(graphics, x1, y1, x2, y2, color, original);
    }

    /** 两个底色包裹点的共同实现：静默时直接不画，否则原样调用。 */
    @Unique
    private static void xtweak$silentFill(GuiGraphics graphics, int x1, int y1, int x2, int y2,
            int color, Operation<Void> original)
    {
        if (SkipLoadingScreenManager.shouldSilenceLoadingBar())
        {
            return;
        }

        original.call(graphics, x1, y1, x2, y2, color);
    }

    /**
     * <b>「静默加载条」：吞掉进度条的两张条形图</b>。
     *
     * <p>进度条本体是两次 {@code GuiGraphics.blit(RenderPipeline, Identifier, …)}（javap 偏移
     * 469 / 505），分别贴 {@code bars/background.png} 与 {@code bars/progress.png}。
     * 只吞 {@code drawProgressBar} 是不够的 —— 条形图不在它里面，所以上一版实测
     * 「进度条还是会加载」，这两处才是真正画条的地方。</p>
     *
     * <p>与底色同理：{@code @WrapOperation} 要求候选唯一，两处只能按 ordinal 分开；
     * 都 {@code require = 0}，将来版本变化时最坏是「条还在」，不会崩。</p>
     */
    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit("
                            + "Lcom/mojang/blaze3d/pipeline/RenderPipeline;"
                            + "Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V",
                    ordinal = 0
            ),
            require = 0)
    private static void xtweak$silentBarBlit0(GuiGraphics graphics, RenderPipeline pipeline,
            Identifier texture, int x, int y, float u, float v, int width, int height,
            int i1, int i2, int i3, int i4, int i5, Operation<Void> original)
    {
        xtweak$silentBlit(graphics, pipeline, texture, x, y, u, v, width, height,
                i1, i2, i3, i4, i5, original);
    }

    /** 第二张条形图（进度填充），与上一处同体，见 {@link #xtweak$silentBarBlit0}。 */
    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit("
                            + "Lcom/mojang/blaze3d/pipeline/RenderPipeline;"
                            + "Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V",
                    ordinal = 1
            ),
            require = 0)
    private static void xtweak$silentBarBlit1(GuiGraphics graphics, RenderPipeline pipeline,
            Identifier texture, int x, int y, float u, float v, int width, int height,
            int i1, int i2, int i3, int i4, int i5, Operation<Void> original)
    {
        xtweak$silentBlit(graphics, pipeline, texture, x, y, u, v, width, height,
                i1, i2, i3, i4, i5, original);
    }

    /** 两个条形图包裹点的共同实现：静默时直接不画，否则原样调用。 */
    @Unique
    private static void xtweak$silentBlit(GuiGraphics graphics, RenderPipeline pipeline,
            Identifier texture, int x, int y, float u, float v, int width, int height,
            int i1, int i2, int i3, int i4, int i5, Operation<Void> original)
    {
        if (SkipLoadingScreenManager.shouldSilenceLoadingBar())
        {
            return;
        }

        original.call(graphics, pipeline, texture, x, y, u, v, width, height,
                i1, i2, i3, i4, i5);
    }

}
