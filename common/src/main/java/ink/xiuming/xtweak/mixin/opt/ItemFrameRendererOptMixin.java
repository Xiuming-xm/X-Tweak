package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.opt.ItemFrameOptimization;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * <b>展示框渲染优化</b>（性能）—— 在 <b>抽帧 / 提交</b> 两个阶段跳过不必要的工作。
 *
 * <h2>1. 靶子（javap -p -c，1.21.11 官方映射）</h2>
 *
 * <pre>
 * ItemFrameRenderer.extractRenderState(ItemFrame, ItemFrameRenderState, float)
 *   → ItemModelResolver.updateForNonLiving(...)   // 普通物品
 *   → MapRenderer.extractRenderState(...)         // 地图
 * ItemFrameRenderer.submit(...)
 *   → MapRenderer.render(...)                     // 地图
 * </pre>
 *
 * <h2>2. 为什么在「抽取」阶段跳过</h2>
 *
 * <p>地图墙的开销主要在 {@code extractRenderState}：每帧把地图像素写进渲染状态。
 * 只要这里不抽，{@code submit} 里也没有内容可画；同时把 {@code MapRenderer.render}
 * 一并跳过，避免用空状态去渲染。</p>
 *
 * <h2>⚠ 3. 2026-10-20 崩溃修复：必须同时守住 {@code MapRenderer.draw}</h2>
 *
 * <p><b>用户主世界崩溃</b>（{@code crash-2026-10-20_10.50.43 / 10.51.26}）：</p>
 *
 * <pre>
 * java.lang.NullPointerException: Cannot invoke "XXIdentifierHash.getOrComputeHash()" because "id" is null
 *   at gpu_booster...ExtensionsAPI.hashOf
 *   at gpu_booster...RenderTypesCache.make
 *   at net.minecraft.client.render.RenderLayers.handler$...$gpu_booster$cachedText
 *   at net.minecraft.client.render.RenderLayers.text
 *   at net.minecraft.client.render.MapRenderer.draw(MapRenderer.java:37)          ← 这里
 *   at ItemFrameEntityRenderer.handler$...$moreculling$optimizedRender            ← 第三方注入
 * </pre>
 *
 * <p><b>根因链</b>：</p>
 * <ol>
 *   <li>我们跳过 {@code MapRenderer.extractRenderState} ⇒ {@code MapRenderState.field_53638}
 *       （地图纹理 id）<b>保持 null</b>（该字段是 {@code public Identifier} 且可空）；</li>
 *   <li>{@code MapRenderer.draw} 第一件事就是
 *       {@code RenderSystem.setShaderTexture(0, state.field_53638)}
 *       （javap 偏移 0-16：{@code getfield field_53638 → method_76022}）；</li>
 *   <li>原版路径下我们守住了 {@code submit}，所以走不到这里；但 <b>moreculling</b>
 *       在 {@code ItemFrameEntityRenderer.render} 里直接调 {@code MapRenderer.draw}，
 *       <b>绕过了我们守的那条路</b>；</li>
 *   <li>{@code RenderLayers.text(null)} ⇒ gpu_booster 的缓存做 {@code hashOf(null)} ⇒ NPE ⇒ 崩游戏。</li>
 * </ol>
 *
 * <p><b>修法</b>：不能只"跳过抽取"，还必须保证 <b>任何</b>调用 {@code MapRenderer.draw}
 * 的地方都拿不到空状态。所以新增第 5 个注入点：在 {@code MapRenderer.draw} 的 HEAD 检查
 * {@code state.field_53638 == null} 就直接返回（此时本来也没内容可画，跳过是正确语义）。
 * 这一条同时保护 moreculling / 其它模组 / 原版任何路径。</p>
 *
 * <h2>4. 关闭时等价</h2>
 *
 * <p>五个注入点都先问 {@link ItemFrameOptimization}：总开关关闭时一律照常调用原方法，
 * 不改字段、不改顺序，与原版逐字一致。</p>
 */
@Mixin(ItemFrameRenderer.class)
public abstract class ItemFrameRendererOptMixin
{
    /** 普通物品的模型解析：只有「隐藏所有物品」模式才跳过。 */
    @WrapOperation(
            method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/item/ItemModelResolver;updateForNonLiving(Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/Entity;)V"))
    private void xtweak$skipItemModel(ItemModelResolver resolver, ItemStackRenderState output, ItemStack stack,
            ItemDisplayContext context, Entity entity, Operation<Void> original)
    {
        if (ItemFrameOptimization.hidesAllItems())
        {
            return;
        }

        original.call(resolver, output, stack, context, entity);
    }

    /** 地图内容抽取：地图墙的性能大头，默认的 {@code mapsOnly} 模式就跳过它。 */
    @WrapOperation(
            method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/MapRenderer;extractRenderState(Lnet/minecraft/world/level/saveddata/maps/MapId;Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;Lnet/minecraft/client/renderer/state/MapRenderState;)V"))
    private void xtweak$skipMapExtract(MapRenderer renderer, MapId mapId, MapItemSavedData data,
            MapRenderState state, Operation<Void> original)
    {
        if (ItemFrameOptimization.hidesMapItems())
        {
            return;
        }

        original.call(renderer, mapId, data, state);
    }

    /** 地图提交：与上面的抽取成对跳过，避免空渲染状态被提交。 */
    @WrapOperation(
            method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/MapRenderer;render(Lnet/minecraft/client/renderer/state/MapRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ZI)V"))
    private void xtweak$skipMapRender(MapRenderer renderer, MapRenderState state, PoseStack poseStack,
            SubmitNodeCollector collector, boolean bl, int light, Operation<Void> original)
    {
        if (ItemFrameOptimization.hidesMapItems())
        {
            return;
        }

        original.call(renderer, state, poseStack, collector, bl, light);
    }

    /** 火焰覆盖层：抽取完成后把渲染状态里的火焰动画关掉（纯表现层裁剪）。 */
    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V",
            at = @At("TAIL"))
    private void xtweak$hideFireAnimation(ItemFrame frame, ItemFrameRenderState state, float partialTick,
            CallbackInfo ci)
    {
        if (ItemFrameOptimization.hidesFireAnimation())
        {
            state.displayFireAnimation = false;
        }
    }
}
