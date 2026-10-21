package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.DropStyleManager;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * 「掉落物形式」—— 2D 模式：把掉落物渲染成正对镜头的平面。
 *
 * <h2>对照（2D 掉落物实现，分支 {@code 1.21.4-multi-loader}）</h2>
 * <pre>
 * mixin/ItemEntityRendererMixin.java:36-70
 * &#64;Inject(method = "render*", at = &#64;At("HEAD"), cancellable = true)
 * public void render(ItemEntityRenderState state, PoseStack poseStack,
 *         MultiBufferSource buffer, int light, CallbackInfo ci) {
 *     if (!物品渲染配置.enable) return;                       // 总开关
 *     if (state.item.isEmpty()) return;
 *     boolean gui3d = state.item.isGui3d();
 *     if (gui3d &amp;&amp; !物品渲染配置.affect3DModels) return;      // CONFIG: affect3DModels
 *
 *     poseStack.pushPose();
 *     this.shadowRadius = 物品渲染配置.castShadows ? 0.15F : 0.0F;   // CONFIG: castShadows
 *
 *     float g = Mth.sin(state.ageInTicks / 10.0F + state.bobOffset) * 0.1F + 0.1F;  // 上下浮动
 *     float h = state.item.transform().scale.y();
 *     poseStack.translate(0.0F, g + 0.25F * h, 0.0F);
 *
 *     poseStack.mulPose(entityRenderDispatcher.cameraOrientation());     // ← 正对镜头
 *
 *     renderMultipleFromCount(poseStack, buffer, light, state, this.random);  // 成堆表现
 *     poseStack.popPose();
 *     super.render(state, poseStack, buffer, light);
 *     ci.cancel();
 * }
 * </pre>
 *
 * <h2>1.21.11 适配（与原版逐条比对，javap -p -c）</h2>
 * <p>原版 {@code ItemEntityRenderer.submit} 的完整流程（字节码偏移）：</p>
 * <pre>
 *  0- 10: if (state.item.isEmpty()) return;
 * 11- 12: poseStack.pushPose();
 * 15- 34: AABB box = state.item.getModelBoundingBox();
 *         float hover = -box.minY + 0.0625F;               // 竖直抬升量
 * 36- 67: float bob = Mth.sin(state.ageInTicks / 10.0F + state.bobOffset) * 0.1F + 0.1F;
 *         poseStack.translate(0, bob + hover, 0);
 * 71- 95: float spin = ItemEntity.getSpin(state.ageInTicks, state.bobOffset);
 *         poseStack.mulPose(Axis.YP.rotation(spin));
 * 98-111: submitMultipleFromCount(poseStack, collector, state.lightCoords, state, this.random, box);
 *114-115: poseStack.popPose();
 *118-124: super.submit(state, poseStack, collector, camera);   // 阴影与名牌
 * </pre>
 *
 * <p>对同类做法可以看出两处必须改写的 API 名（这是 1.21.11 与 1.21.4 的真实差异，
 * 不是笔误）：</p>
 *
 * <p><b>本实现刻意不用的一种做法：</b>把 {@code this.shadowRadius} 当成「阴影开关」直接赋值。
 * 那在 1.21.4 有效，但在 1.21.11 上<b>不再是正确位置</b>：
 * {@code EntityRenderer} 把阴影半径烘进了渲染状态
 * （javap {@code EntityRenderer}: {@code private void extractShadow(S, Minecraft, Level)}），
 * 提交阶段只读 {@code EntityRenderState.shadowRadius}。
 * 所以这里的阴影开关挪到了 {@link EntityShadowForItemStyleMixin} 去拦
 * {@code getShadowRadius(S)}。</p>
 *
 * <p><b>关闭总开关 / 选 VANILLA / 选 PHYSICS 时</b>：{@code isFlat2DMode()} 为 false，
 * 本方法立即 return，不 push/pop 姿势栈，原版方法原样跑完。</p>
 */
@Mixin(ItemEntityRenderer.class)
public abstract class DropFlatRenderMixin extends EntityRenderer<net.minecraft.world.entity.item.ItemEntity, ItemEntityRenderState>
{
    @Shadow
    @Final
    private RandomSource random;

    protected DropFlatRenderMixin(EntityRendererProvider.Context context)
    {
        super(context);
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void xtweak$submitFlat2D(ItemEntityRenderState state, PoseStack poseStack,
            SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci)
    {
        if (DropStyleManager.isFlat2DMode() == false)
        {
            // 不是 2D 形式 —— 原版（以及物理形式）的渲染路径完全不受影响
            return;
        }

        if (state == null || state.item.isEmpty())
        {
            return;
        }

        boolean gui3d = state.item.usesBlockLight();

        // CONFIG: affect3DModels —— 3D 物品（方块等）不参与时保持原版姿态，
        // 但仍要让扁平图标正对镜头，所以不能整个 return，只能跳过「正对镜头」那一步。
        boolean faceCamera = gui3d == false || DropStyleManager.shouldAffect3DModels();

        poseStack.pushPose();

        try
        {
            net.minecraft.world.phys.AABB box = state.item.getModelBoundingBox();

            // 竖直抬升：与常见的 0.25F * h 等价，1.21.11 用模型的 minY 反推
            float hover = (float) -box.minY + 0.0625F;

            // 上下浮动：与常见实现 Mth.sin(ageInTicks / 10.0F + bobOffset) * 0.1F + 0.1F 等价
            float bob = Mth.sin(state.ageInTicks / 10.0F + state.bobOffset) * 0.1F + 0.1F;

            poseStack.translate(0.0F, bob + hover, 0.0F);

            if (faceCamera)
            {
                // 正对镜头：用 CameraRenderState 的朝向四元数（常见的 cameraOrientation() 等价物）
                poseStack.mulPose(camera.orientation);
            }
            else
            {
                // 不干预 3D 物品时，保留原版的自旋，避免方块看起来一动不动
                float spin = net.minecraft.world.entity.item.ItemEntity.getSpin(state.ageInTicks, state.bobOffset);
                poseStack.mulPose(com.mojang.math.Axis.YP.rotation(spin));
            }

            ItemEntityRenderer.submitMultipleFromCount(poseStack, collector, state.lightCoords, state, this.random, box);
        }
        finally
        {
            poseStack.popPose();
        }

        // 保留原版父类调用：阴影、名牌、火焰等都由 EntityRenderer.submit 负责
        super.submit(state, poseStack, collector, camera);

        ci.cancel();
    }
}
