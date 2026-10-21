package ink.xiuming.xtweak.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import ink.xiuming.xtweak.feature.DropStyleManager;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * 「掉落物形式」—— 2D 模式的「渲染 2D 掉落物的侧面」开关。
 *
 * <h2>对照（2D 掉落物实现，默认 {@code renderSidesOfItems = false}）</h2>
 * <pre>
 * config/物品渲染配置.java:10
 * &#64;Entry public static boolean renderSidesOfItems = false;
 *
 * mixin/物品渲染混入-44
 * &#64;ModifyArg(method = "renderItem",
 *         at = &#64;At(value = "INVOKE",
 *                 target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderModelLists(...)V"),
 *         index = 0)
 * private static BakedModel ZuseFlattenItem(BakedModel model) {
 *     if (物品渲染配置.enable &amp;&amp; !物品渲染配置.renderSidesOfItems
 *             &amp;&amp; !model.isGui3d() &amp;&amp; fastitems$displayContext.equals(ItemDisplayContext.GROUND)) {
 *         fastitems$flattenedModel.setItem(model);
 *         return fastitems$flattenedModel;       // ← 换成只放行 SOUTH 面的壳
 *     }
 *     return model;
 * }
 * </pre>
 * <p>即：<b>开启总开关 + 关闭「渲染侧面」+ 物品是扁平图标 + 上下文是 GROUND</b>
 * 四条同时成立时，只画正面（{@code Direction.SOUTH}）那一层，扔掉侧面厚度。</p>
 *
 * <h2>1.21.11 适配：为什么换成 {@code @ModifyArg} 打 {@code submitItem}</h2>
 * <p>那个靶子 {@code ItemRenderer.renderModelLists} 在 1.21.11 已经不存在。
 * 现在四边形从 {@code LayerRenderState.quads} 原样交给收集器：</p>
 * <pre>
 * // javap -p -c net.minecraft.client.renderer.item.ItemStackRenderState$LayerRenderState
 * // （在 submit 里，偏移 114）
 * invokeinterface net/minecraft/client/renderer/SubmitNodeCollector.submitItem:
 *     (Lcom/mojang/blaze3d/vertex/PoseStack;
 *      Lnet/minecraft/world/item/ItemDisplayContext;
 *      III[ILjava/util/List;
 *      Lnet/minecraft/client/renderer/rendertype/RenderType;
 *      Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V
 * </pre>
 * <p>所以「换成只放行 SOUTH 面的壳」在这里等价于「把那个 {@code List} 参数换成过滤后的列表」。</p>
 *
 * <p><b>两个必须写对的细节（第一版都写错了，导致启动时 InjectionError 崩游戏）</b>：</p>
 * <ol>
 *   
 *   <li><b>{@code index = 6}</b>：{@code @ModifyArg} 的 index <b>不含接收者</b>，
 *       按声明顺序数 —— 0=PoseStack、1=ItemDisplayContext、2/3/4=三个 int、5={@code int[]}、
 *       <b>6=List</b>、7=RenderType、8=FoilType。
 *       （本工程 {@code LivingEntityMixin} 给 {@code moveRelative(F, Vec3)} 用 {@code index = 0}
 *       改第一个参数，正好证明接收者不计入。）写成 5 会去改 {@code int[]}，类型对不上。</li>
 * </ol>
 *
 * <p><b>为什么不需要额外拦截「3D 物品」：</b>包 {@code BakedModel} 那种做法要判 {@code !model.isGui3d()}，
 * 是因为它换的是整个 {@code BakedModel}。这里只过滤四边形，
 * 而 3D 物品（方块等）的四边形方向几乎都不是 {@code SOUTH}，
 * 过滤后会被 {@link DropStyleManager#flattenQuads} 的
 * 「一个正面都没找到就原样返回」兜底，等于不生效。
 * 又因为本 mixin 只在 2D 形式下才有非空过滤结果，
 * {@code affect3DModels} 的语义由 {@link DropFlatRenderMixin} 负责姿态层面，
 * 两者互不干扰。</p>
 *
 * <h2>关闭总开关时</h2>
 * <p>{@link DropStyleManager#shouldHideItemSides()} 为 false，
 * {@code flattenQuads} 原样返回入参列表，行为与原版相同。</p>
 */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public abstract class DropQuadFlattenMixin
{
    /**
     * 所在层的外层 {@code ItemStackRenderState}（存着 {@code displayContext}）。
     *
     * <p>javap：{@code final net.minecraft.client.renderer.item.ItemStackRenderState field_55345;}
     * —— 官方映射下它的名字是混淆名 {@code field_55345}，所以 {@code @Shadow} 必须写别名，
     * 不能靠自动匹配。</p>
     */
    @Shadow
    @Final
    private ItemStackRenderState field_55345;

    @ModifyArg(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitItem("
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/world/item/ItemDisplayContext;"
                            + "III[I"
                            + "Ljava/util/List;"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;"
                            + "Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V"),
            index = 6, require = 1)
    private List<BakedQuad> xtweak$flattenItemSides(List<BakedQuad> quads)
    {
        ItemDisplayContext displayContext = ((DropStateAccessor) this.field_55345).getDisplayContext();

        return DropStyleManager.flattenQuads(quads, displayContext);
    }
}
