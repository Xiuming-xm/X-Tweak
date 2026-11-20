package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ShieldStance;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

@Mixin(AvatarRenderer.class)
public abstract class ShieldStanceAvatarMixin
{
    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"))
    private void xtweak$shieldStanceAvatarPose(Avatar entity, AvatarRenderState state, float tickDelta,
            CallbackInfo ci)
    {
        HumanoidArm arm = entity.getMainArm();

        if (arm == HumanoidArm.RIGHT)
        {
            if (ShieldStance.shouldOverrideAvatarArmPose(entity, arm, state.rightArmPose))
            {
                state.rightArmPose = HumanoidModel.ArmPose.BLOCK;
            }
        }
        else
        {
            if (ShieldStance.shouldOverrideAvatarArmPose(entity, arm, state.leftArmPose))
            {
                state.leftArmPose = HumanoidModel.ArmPose.BLOCK;
            }
        }

        xtweak$hideOffhandShield(entity, state, arm);
        xtweak$suppressOffhandBlockPose(entity, state, arm);
    }

    @Unique
    private static void xtweak$suppressOffhandBlockPose(Avatar entity, AvatarRenderState state,
            HumanoidArm mainArm)
    {
        if (!(entity instanceof Player player) || ShieldStance.shouldDisableShieldBlock(player) == false)
        {
            return;
        }

        if (mainArm == HumanoidArm.RIGHT)
        {
            if (state.leftArmPose == HumanoidModel.ArmPose.BLOCK)
            {
                state.leftArmPose = HumanoidModel.ArmPose.ITEM;
            }
        }
        else
        {
            if (state.rightArmPose == HumanoidModel.ArmPose.BLOCK)
            {
                state.rightArmPose = HumanoidModel.ArmPose.ITEM;
            }
        }
    }

    @Unique
    private static void xtweak$hideOffhandShield(Avatar entity, AvatarRenderState state, HumanoidArm mainArm)
    {
        if (!(entity instanceof Player player) || ShieldStance.shouldHideShield(player) == false)
        {
            return;
        }

        if (mainArm == HumanoidArm.RIGHT)
        {
            state.leftHandItemState.clear();
        }
        else
        {
            state.rightHandItemState.clear();
        }
    }
}
