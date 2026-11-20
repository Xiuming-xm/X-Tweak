package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

import ink.xiuming.xtweak.feature.display.HandTransparency;

@Mixin(ItemInHandLayer.class)
public abstract class HandTransparencyLayerMixin
{
    @Inject(
            method = "submitArmWithItem(Lnet/minecraft/client/renderer/entity/state/ArmedEntityRenderState;"
                    + "Lnet/minecraft/client/renderer/item/ItemStackRenderState;"
                    + "Lnet/minecraft/world/item/ItemStack;"
                    + "Lnet/minecraft/world/entity/HumanoidArm;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At("HEAD"))
    private void xtweak$beginHandRender(ArmedEntityRenderState state, ItemStackRenderState renderState,
            ItemStack stack, HumanoidArm arm, PoseStack poseStack, SubmitNodeCollector collector,
            int light, CallbackInfo ci)
    {
        Minecraft minecraft = Minecraft.getInstance();

        boolean localPlayer = minecraft.player != null
                && state instanceof AvatarRenderState avatar
                && avatar.id == minecraft.player.getId();

        HandTransparency.beginThirdPerson(localPlayer, state == null ? null : state.mainArm);
    }

    @Inject(
            method = "submitArmWithItem(Lnet/minecraft/client/renderer/entity/state/ArmedEntityRenderState;"
                    + "Lnet/minecraft/client/renderer/item/ItemStackRenderState;"
                    + "Lnet/minecraft/world/item/ItemStack;"
                    + "Lnet/minecraft/world/entity/HumanoidArm;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At("RETURN"))
    private void xtweak$endHandRender(ArmedEntityRenderState state, ItemStackRenderState renderState,
            ItemStack stack, HumanoidArm arm, PoseStack poseStack, SubmitNodeCollector collector,
            int light, CallbackInfo ci)
    {
        HandTransparency.endThirdPerson();
    }
}
