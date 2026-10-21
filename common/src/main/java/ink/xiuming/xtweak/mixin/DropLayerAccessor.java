package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;

/**
 * 「掉落物形式」—— 2D 模式读 {@code ItemStackRenderState.LayerRenderState.quads} 用的访问器。
 *
 * <h2>注入点核对（1.21.11 官方映射 jar，javap -p）</h2>
 * <pre>
 * // net.minecraft.client.renderer.item.ItemStackRenderState$LayerRenderState
 * private final java.util.List&lt;net.minecraft.client.renderer.block.model.BakedQuad&gt; quads;
 * </pre>
 * <p>{@code private final} → {@code @Accessor} 生成只读 getter（我们只读、不改这份列表）。</p>
 *
 * <h2>为什么需要这份列表</h2>
 * <p>「只渲染正面那一层」这个效果可以通过包一层
 * {@code BakedModel} 来做：</p>
 * <pre>
 * private boolean isCorrectDirectionForType(Direction direction) { return direction == Direction.SOUTH; }
 * public List&lt;BakedQuad&gt; getQuads(BlockState state, Direction face, RandomSource random) {
 *     if (face != null) return isCorrectDirectionForType(face) ? item.getQuads(state, face, random) : ImmutableList.of();
 *     // face == null 时也只把 direction == SOUTH 的四边形留下
 * }
 * </pre>
 * <p>1.21.11 里 {@code BakedModel} 早就在提取阶段被烘成了
 * {@code LayerRenderState.quads} 这份 {@code List<BakedQuad>}，渲染时不再经过
 * {@code BakedModel}，所以过滤必须直接落在这份列表上 —— 见
 * {@link DropQuadFlattenMixin}。</p>
 */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface DropLayerAccessor
{
    @Accessor
    java.util.List<BakedQuad> getQuads();
}
