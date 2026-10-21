package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import ink.xiuming.xtweak.feature.PreciseHeartRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

/**
 * 更精细的显示生命值（二）：真的动手裁 —— 把「最后一颗心」那一次 {@code blitSprite} 包进 scissor。
 *
 * <p>配对的是 {@link GuiMixin}：那一半负责在 {@code Gui.renderHearts} 首尾登记
 * 「这一帧要处理哪一颗部分心（x / y / 可见比例）」，这一半负责在真正的贴图绘制调用上落实。</p>
 *
 * <h2>为什么选 {@code GuiGraphics.blitSprite} 作为注入点</h2>
 *
 * <p>原版 {@code Gui.renderHeart} 的实现只有一行（javap 实测
 *</p>
 * <pre>
 * 880: private void renderHeart(GuiGraphics guiGraphics, HeartType heartType, int i, int j,
 *                            boolean bl, boolean bl2, boolean bl3) {
 * 881:    guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, heartType.getSprite(bl, bl3, bl2), i, j, 9, 9);
 * 882: }
 * </pre>
 *
 * <p>本来最自然的注入点是 {@code Gui.renderHeart} / {@code Gui.renderHearts}，
 * 但 {@code Gui$HeartType} 是<b>包级私有类</b>（javap 实测
 * ：{@code final class ... Gui$HeartType}），
 * 在 {@code ink.xiuming.xtweak.mixin} 包里没法出现在方法签名上，也就拿不到
 * {@code HeartType.CONTAINER} 去跳过空心底座。而 {@code blitSprite} 的
 * 5 个参数类型全部是 public，且贴图 id 本身就足以区分「空心底座 / 半颗心」。</p>
 *
 * <h2>javap 核对结果（1.21.11 官方映射 jar）</h2>
 *
 * <pre>
 * javap -p -cp &lt;minecraft-merged-3e23b60c67-1.21.11-loom.mappings...jar&gt; net.minecraft.client.gui.GuiGraphics
 *   public class net.minecraft.client.gui.GuiGraphics {          // ← class，不是 interface
 *     public void enableScissor(int, int, int, int);
 *     public void disableScissor();
 *     public void blitSprite(com.mojang.blaze3d.pipeline.RenderPipeline,
 *                            net.minecraft.resources.Identifier, int, int, int, int);
 *     private void submitBlit(com.mojang.blaze3d.pipeline.RenderPipeline,
 *                             com.mojang.blaze3d.textures.GpuTextureView,
 *                             com.mojang.blaze3d.textures.GpuSampler, int, int, int, int,
 *                             float, float, float, float, int);
 *   }
 *
 *
 *   private void renderHeart(net.minecraft.client.gui.GuiGraphics,
 *                            net.minecraft.client.gui.Gui$HeartType, int, int, boolean, boolean, boolean);
 *     // 17: bipush 9 / 19: bipush 9 / 21: invokevirtual GuiGraphics.blitSprite:(L..RenderPipeline;L..Identifier;IIII)V
 * </pre>
 *
 * <p>{@code blitSprite} 重载有 8 个（6 参、7 参、带 u/v 的 9/10/11 参、以及收
 * {@code TextureAtlasSprite} 的版本），所以 {@code method = } 里<b>必须写全描述符</b>，
 * 否则 Mixin 会因为歧义直接报错；而 {@code renderHeart} 里调用的正是
 * 6 参这个重载（javap 常量池 {@code #843} 指向它）。</p>
 *
 * <h2>为什么 scissor 能裁到 1.21.9+ 的渲染状态上</h2>
 *
 * <p>1.21.9 起 GUI 改成了「提交渲染状态 + 稍后批量画」，裁切信息被存进每个渲染状态里：
 * {@code BlitRenderState} 的第 13 个分量就是 {@code scissorArea}
 * （javap {@code net.minecraft.client.gui.render.state.BlitRenderState}：
 * {@code private final net.minecraft.client.gui.navigation.ScreenRectangle scissorArea;}），
 * 而 {@code GuiGraphics.submitBlit} 会把当前栈顶塞进去 —— javap 实测
 * ：</p>
 * <pre>
 * 636:    this.guiRenderState.submitGuiElement(
 * 637:       new BlitRenderState(renderPipeline, TextureSetup.singleTexture(gpuTextureView, gpuSampler),
 * 641:          new Matrix3x2f(this.pose), i, j, k, l, f, g, h, m, n,
 * 651:          this.scissorStack.peek()));            // ← 当前的 scissor 被写进渲染状态
 * </pre>
 * <p>{@code enableScissor} 只是往 {@code GuiGraphics.ScissorStack} 压一个
 * {@code ScreenRectangle}（javap 实测 {@code GuiGraphics.java:181-188}），
 * 而 {@code push()} 会和栈顶做<b>交集</b>（javap 实测 {@code GuiGraphics$ScissorStack}：
 * {@code screenRectangle.intersection(screenRectangle2)}），
 * 所以「在 {@code blitSprite} 前后 push/pop 一层」不会破坏原版
 * {@code blitSprite} 内部给 NineSlice/Tile 贴图用的那层 scissor
 * （{@code GuiGraphics.java:348-350}），两者是正交的。</p>
 *
 * <p>顺带一提：{@code ScissorStack.pop()} 在空栈时会抛
 * {@code IllegalStateException("Scissor stack underflow")}，
 * 因此这里的 push / pop 严格配对：只有 {@link #xtweak$preciseHeartsClip} 真的 push 过
 * （置了 {@link #xtweak$clipping}），{@link #xtweak$preciseHeartsEndClip} 才 pop；
 * 而在 HEAD 就 {@code ci.cancel()} 的那条路径根本不会走 RETURN 注元
 * （Mixin 的取消是在方法体之前直接 return，不属于原方法的 RETURN 指令）。</p>
 *
 * <h2>精度</h2>
 *
 * <p>scissor 的坐标是 GUI 像素（整数），心贴图目标尺寸就是 1 像素 = 1 贴图像素（9×9），
 * 而心形内容只占第 1~7 列（贴图实测见
 * {@link ink.xiuming.xtweak.feature.PreciseHeartRenderer} 类注释第 3 节），
 * 所以这个方案的可分档位是<b>每颗心 7 档</b>（原版是 2 档：整颗 / 半颗），
 * 与默认「原版像素图案」的逐像素粒度是同一个量级；
 * 更细的差别只在于还支持玩家自定义任意像素图案（本实现不做，属于另一种取舍）。</p>
 *
 * <p>⚠️ 本 mixin 注册在 {@code xtweak-common.mixins.json} 的 {@code client} 数组里，
 * 该文件 {@code injectors.defaultRequire = 1}：上面两个注元只要有一个找不到目标就会崩游戏，
 * 因此方法名与描述符必须与上表相同（本次已用 javap 逐字核对）。</p>
 */
@Mixin(GuiGraphics.class)
public abstract class PreciseHeartGraphicsMixin
{
    /** 本次 {@code blitSprite} 调用是否已经 push 过 scissor（用于 RETURN 时严格配对 pop）。 */
    @Unique
    private boolean xtweak$clipping;

    /** 目标类 {@code GuiGraphics} 自己的公开方法，用来压入一层裁切区域。 */
    @Shadow
    public abstract void enableScissor(int x0, int y0, int x1, int y1);

    /** 目标类 {@code GuiGraphics} 自己的公开方法，用来弹出裁切区域。 */
    @Shadow
    public abstract void disableScissor();

    /**
     * 在贴图真正提交渲染状态之前，按剩余比例压入裁切区域。
     *
     * <p>只处理「{@link PreciseHeartRenderer} 登记过的那一颗部分心」：
     * 位置对不上、或者压根不在血量条绘制窗口内（{@code active == false}）时，
     * 第一个判断就返回，等于原版。</p>
     *
     * <ul>
     *   <li>返回 {@code -1}：不裁切，原样绘制（整颗心、吸收心的非最后一颗、空心底座都走这里）。</li>
     *   <li>返回 {@code 0}：剩余量不足一个像素 —— 直接 {@code ci.cancel()} 掉这次绘制。
     *       空心底座是另一次独立的 blit（贴图 id 含 {@code container}，永远不会被裁），
     *       所以玩家看到的是一颗完整的空心。</li>
     *   <li>返回 {@code 1..8}：只画左边这么多像素，右边露出下面已经画好的空心底座。</li>
     * </ul>
     */
    @Inject(
            method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
            at = @At("HEAD"),
            cancellable = true)
    private void xtweak$preciseHeartsClip(RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, CallbackInfo ci)
    {
        if (PreciseHeartRenderer.isActive() == false)
        {
            return;
        }

        int clip = PreciseHeartRenderer.clipWidthFor(sprite, x, y);

        if (clip < 0)
        {
            return;
        }

        if (clip == 0)
        {
            // 剩余量少到不足一像素：这颗心干脆不画，只留空心底座
            ci.cancel();
            return;
        }

        this.enableScissor(x, y, x + clip, y + height);
        this.xtweak$clipping = true;
    }

    /**
     * 绘制调用返回后恢复裁切栈。
     *
     * <p>如果 {@code blitSprite} 内部给 NineSlice/Tile 贴图自己压过一层 scissor，
     * 那些 push/pop 在方法内部就已经配平（{@code GuiGraphics.java:348-350}），
     * 这里 pop 的一定是自己在 HEAD 压入的那一层。</p>
     */
    @Inject(
            method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
            at = @At("RETURN"))
    private void xtweak$preciseHeartsEndClip(RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, CallbackInfo ci)
    {
        if (this.xtweak$clipping)
        {
            this.xtweak$clipping = false;
            this.disableScissor();
        }
    }
}
