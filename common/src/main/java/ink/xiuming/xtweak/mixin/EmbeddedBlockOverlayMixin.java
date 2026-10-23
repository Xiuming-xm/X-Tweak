package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.display.EmbeddedBlockOverlay;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * <b>禁用埋入方块覆盖层</b>的唯一注入点：取消
 * {@code ScreenEffectRenderer.renderTex(...)}（intermediary {@code method_23068}）。
 *
 * <h2>为什么是这一个方法（javap 实测，不是猜）</h2>
 *
 * <pre>
 * javap -p -c -classpath &lt;intermediary jar&gt; net.minecraft.class_4603
 *   private static void method_23068(class_1058, class_4587, class_4597)   ← renderTex
 *
 * method_23067（renderScreenEffect）里对 method_23068 的调用：
 *   只有 79: invokestatic 一处，紧跟在
 *   48: getViewBlockingState(Player) 与 62..70: getParticleIcon(state) 之后
 *   ⇒ 这一处就是「被埋在方块里 ⇒ 铺满屏幕」的那层贴图
 * </pre>
 *
 * <p>水（{@code method_23069} = renderWater）与火（{@code method_23070} = renderFire）
 * 是各自独立的方法，不走 {@code method_23068}，所以<b>不受影响</b>。</p>
 *
 * <p>{@code method_23068} 是 <b>{@code private static}</b>，类外无调用点
 * ⇒ 取消它不可能误伤别的渲染。</p>
 *
 * <h2>回调签名（硬约束）</h2>
 *
 * <p>目标方法是 {@code static}，所以回调也必须 {@code static}；目标返回 {@code void}，
 * 所以用 {@link CallbackInfo}（不是 {@code CallbackInfoReturnable}）；
 * 形参按擦除后的描述符逐个对齐：{@code TextureAtlasSprite, PoseStack, MultiBufferSource}。</p>
 *
 * <p>开关关闭时第一行就返回，原版逐字不变。</p>
 */
@Mixin(ScreenEffectRenderer.class)
public abstract class EmbeddedBlockOverlayMixin
{
    @Inject(method = "renderTex", at = @At("HEAD"), cancellable = true)
    private static void xtweak$skipEmbeddedBlockOverlay(TextureAtlasSprite sprite, PoseStack poseStack,
            MultiBufferSource bufferSource, CallbackInfo ci)
    {
        if (EmbeddedBlockOverlay.isEnabled())
        {
            // 只跳过「埋入方块 ⇒ 全屏贴图」这一层；水 / 火 / 物品激活动画不受影响
            ci.cancel();
        }
    }
}
