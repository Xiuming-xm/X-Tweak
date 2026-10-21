package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.item.ItemStackRenderState;

/**
 * 「掉落物形式」—— 2D 模式读 {@code ItemStackRenderState.displayContext} 用的访问器。
 *
 * <h2>为什么需要它</h2>
 * <p>判定「这条是不是掉落物（GROUND）路径」的一种做法是拿
 * {@code ItemRenderer.renderItem} 的<b>参数</b> {@code ItemDisplayContext}：</p>
 * <pre>
 * &#64;Inject(method = "renderItem", at = &#64;At("HEAD"))
 * private static void getRenderType(ItemDisplayContext ctx, ...) {
 *     把 ctx 存进一个静态字段;
 * }
 * ...
 * if (enable &amp;&amp; !renderSidesOfItems
 *         &amp;&amp; !model.isGui3d() &amp;&amp; displayContext == ItemDisplayContext.GROUND) {
 * </pre>
 *
 * <p>1.21.9+ 的 RenderState 制下 {@code ItemRenderer.renderItem} 这个静态方法<b>已经不存在</b>
 * （javap {@code net.minecraft.client.renderer.entity.ItemRenderer} 里没有任何
 * {@code renderItem}），物品模型在 {@code extractRenderState} 阶段就被解析进了
 * {@code ItemStackRenderState}，而那个时期恰好把显示上下文存成了字段。</p>
 *
 * <h2>注入点核对（1.21.11 官方映射 jar，javap -p）</h2>
 * <pre>
 * // net.minecraft.client.renderer.item.ItemStackRenderState
 * net.minecraft.world.item.ItemDisplayContext displayContext;   // 无修饰符 = 包私有
 * </pre>
 * <p>包私有 → 跨包读不到，所以用 Mixin 的 {@code @Accessor}（生成器写法）取。
 * 不显式写 {@code @Accessor("displayContext")}：Mixin 默认按方法名去掉 {@code get}
 * 再首字母小写去匹配字段，名字与类型都对得上。</p>
 */
@Mixin(ItemStackRenderState.class)
public interface DropStateAccessor
{
    @Accessor
    net.minecraft.world.item.ItemDisplayContext getDisplayContext();
}
