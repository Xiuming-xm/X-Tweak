package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.DropStyleManager;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;

/**
 * 「掉落物形式」—— 2D 模式的「阴影开关」。
 *
 * <h2>为什么单独开一个注入点</h2>
 * <p>另一种做法是在渲染入口里直接给字段赋值：</p>
 * <pre>
 * this.shadowRadius = castShadows ? 0.15F : 0.0F;
 * </pre>
 * <p>那在 1.21.4（{@code EntityRenderer.render} 直接读 {@code this.shadowRadius}）是对的。
 * 但 1.21.11 把这步挪进了渲染状态的提取阶段：</p>
 * <pre>
 * // javap -p net.minecraft.client.renderer.entity.EntityRenderer
 * protected float getShadowRadius(S);                                    // ← 提取时调用
 * private void extractShadow(S, net.minecraft.client.Minecraft, net.minecraft.world.level.Level);
 * public void submit(S, PoseStack, SubmitNodeCollector, CameraRenderState);   // ← 提交时只读
 * </pre>
 * <p>提交阶段读的是 {@code EntityRenderState.shadowRadius} 这个<b>已经烘好的字段</b>，
 * 所以在 {@code ItemEntityRenderer.submit} 里改 {@code this.shadowRadius} 对
 * 1.21.11 完全无效。正确位置是拦 {@code getShadowRadius(S)} 的返回值。</p>
 *
 * <h2>注入点核对（1.21.11 官方映射 jar）</h2>
 * <pre>
 * // net.minecraft.client.renderer.entity.EntityRenderer
 * protected float getShadowRadius(S);   // S extends EntityRenderState
 *                                       // 擦除后描述符 (Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)F
 *                                       // protected → mixin 可以直接 @Inject
 * </pre>
 *
 * <p>只对 {@link ItemEntityRenderState} 且只在 2D 形式下生效，
 * 其它实体渲染器一点都碰不到。关闭总开关时 {@code isFlat2DMode()} 为 false，
 * 方法直接返回，返回值仍是原版算出来的 {@code shadowRadius}。</p>
 */
@Mixin(EntityRenderer.class)
public abstract class DropShadowMixin
{
    @Inject(method = "getShadowRadius(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)F",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void xtweak$itemStyleShadowRadius(EntityRenderState state, CallbackInfoReturnable<Float> cir)
    {
        if (state instanceof ItemEntityRenderState
                && DropStyleManager.isFlat2DMode()
                && DropStyleManager.shouldCastShadows() == false)
        {
            // 与常见实现 castShadows = false 的语义一致：整块阴影都不要
            cir.setReturnValue(0.0F);
        }
    }
}
