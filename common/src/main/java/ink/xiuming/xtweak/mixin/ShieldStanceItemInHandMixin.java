package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.ShieldStance;
import ink.xiuming.xtweak.feature.ShieldStanceHeightAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

@Mixin(ItemInHandRenderer.class)
public abstract class ShieldStanceItemInHandMixin
{
    @Shadow
    private float mainHandHeight;

    @Shadow
    private float oMainHandHeight;

    @Shadow
    private ItemStack mainHandItem;

    @Shadow
    private void applyItemArmTransform(PoseStack poseStack, HumanoidArm humanoidArm, float equippedProgress) {}

    @Shadow
    private void renderItem(LivingEntity livingEntity, ItemStack itemStack,
            ItemDisplayContext itemDisplayContext, PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector, int light) {}

    @Unique
    private boolean xtweak$shieldStanceTookOver;

    @Inject(
            method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At("HEAD"),
            cancellable = true)
    private void xtweak$shieldStanceRenderArm(AbstractClientPlayer player, float tickDelta, float pitch,
            InteractionHand hand, float swingProgress, ItemStack itemStack, float equippedProgress,
            PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int light, CallbackInfo ci)
    {
        if (player.isScoping())
        {
            return;
        }

        if (hand == InteractionHand.OFF_HAND)
        {
            if (ShieldStance.shouldHideShield(player))
            {
                ci.cancel();
            }

            return;
        }

        if (ShieldStance.isBlockArmActive(hand) == false)
        {
            return;
        }

        ci.cancel();
        this.xtweak$shieldStanceTookOver = true;

        HumanoidArm arm = player.getMainArm();
        int side = ShieldStance.armSide(arm);

        poseStack.pushPose();

        try
        {
            ShieldStance.applyBlockArmStance(poseStack, arm, swingProgress, side, this::applyItemArmTransform);

            this.renderItem(player, player.getMainHandItem(),
                    arm == HumanoidArm.RIGHT
                            ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                            : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                    poseStack, submitNodeCollector, light);
        }
        finally
        {
            poseStack.popPose();
        }
    }

    @Inject(
            method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At("TAIL"))
    private void xtweak$shieldStanceResetAfter(AbstractClientPlayer player, float tickDelta, float pitch,
            InteractionHand hand, float swingProgress, ItemStack itemStack, float equippedProgress,
            PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int light, CallbackInfo ci)
    {
        this.xtweak$shieldStanceTookOver = false;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void xtweak$shieldStancePinHeight(CallbackInfo ci)
    {
        ShieldStanceHeightAccess height = new ShieldStanceHeightAccess(this.mainHandHeight, this.mainHandItem);

        ShieldStance.pinMainHandHeight((ItemInHandRenderer) (Object) this, height);

        if (height.isHeightWritten())
        {
            this.mainHandHeight = height.height();
            this.oMainHandHeight = height.height();
        }

        if (height.isVisibleItemWritten())
        {
            this.mainHandItem = height.newVisibleItem();
        }
    }
}
