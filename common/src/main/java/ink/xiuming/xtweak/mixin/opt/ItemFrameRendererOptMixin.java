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

@Mixin(ItemFrameRenderer.class)
public abstract class ItemFrameRendererOptMixin
{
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
