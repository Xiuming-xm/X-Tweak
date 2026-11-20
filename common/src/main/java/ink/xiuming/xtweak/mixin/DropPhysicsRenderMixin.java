package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.ItemEntityPhysicsRenderState;
import ink.xiuming.xtweak.feature.ItemEntityPhysicsSubmitor;
import ink.xiuming.xtweak.feature.DropStyleManager;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;

@Mixin(ItemEntityRenderer.class)
public abstract class DropPhysicsRenderMixin extends EntityRenderer<ItemEntity, ItemEntityRenderState>
{
    @Shadow
    @Final
    private RandomSource random;

    protected DropPhysicsRenderMixin(EntityRendererProvider.Context context)
    {
        super(context);
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void xtweak$submitPhysics(ItemEntityRenderState state, PoseStack poseStack,
            SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci)
    {
        if (DropStyleManager.isPhysicsMode() == false)
        {
            return;
        }

        // 只有"没被实例化接管"的掉落物才会走到这里（实例化会先把它们从渲染表里摘掉），
        // 所以这里必须照常套物理姿态：否则发光掉落物会既没有实例化物理、也没有原版物理。
        if (state == null || state.item.isEmpty())
        {
            return;
        }

        if (ItemEntityPhysicsSubmitor.submit(state, poseStack, collector, camera, this.random) == false)
        {
            return;
        }

        super.submit(state, poseStack, collector, camera);

        ci.cancel();
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;"
            + "Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("TAIL"), require = 1)
    private void xtweak$extractPhysic(ItemEntity item, ItemEntityRenderState state,
            float partialTick, CallbackInfo ci)
    {
        if (DropStyleManager.isPhysicsMode() == false)
        {
            return;
        }

        if (DropStyleManager.isRenderPaused())
        {
            return;
        }

        if (item == null || state == null)
        {
            return;
        }

        if ((state instanceof ItemEntityPhysicsRenderState) == false)
        {
            return;
        }

        ((ItemEntityPhysicsRenderState) (Object) state).extractPhysic(item);
    }
}
