package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.MultiDirectionalMovement;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin
{
    @Unique
    private double xtweak$preJumpX;

    @Unique
    private double xtweak$preJumpZ;

    @Inject(method = "jumpFromGround", at = @At("HEAD"))
    private void xtweak$capturePreJumpVelocity(CallbackInfo ci)
    {
        Vec3 delta = ((LivingEntity) (Object) this).getDeltaMovement();
        this.xtweak$preJumpX = delta.x;
        this.xtweak$preJumpZ = delta.z;
    }

    @Inject(method = "jumpFromGround", at = @At("TAIL"))
    private void xtweak$redirectSprintJumpBoost(CallbackInfo ci)
    {
        if (MultiDirectionalMovement.isEnabled() == false)
        {
            return;
        }

        LivingEntity self = (LivingEntity) (Object) this;

        if ((self instanceof LocalPlayer) == false)
        {
            return;
        }

        LocalPlayer player = (LocalPlayer) self;

        if (player.input == null || self.isSprinting() == false)
        {
            return;
        }

        Vec2 move = player.input.getMoveVector();

        if (move == null)
        {
            return;
        }

        double side = move.x;
        double forward = move.y;

        if (MultiDirectionalMovement.hasMovementInput(forward, side) == false)
        {
            return;
        }

        Vec3 after = self.getDeltaMovement();
        double vanillaAddedX = after.x - this.xtweak$preJumpX;
        double vanillaAddedZ = after.z - this.xtweak$preJumpZ;
        double vanillaBoostLength = Math.sqrt(vanillaAddedX * vanillaAddedX + vanillaAddedZ * vanillaAddedZ);

        if (vanillaBoostLength < 1.0E-7D)
        {
            return;
        }

        double desiredLocalX = side;
        double desiredLocalZ = forward;
        double desiredLocalLengthSqr = desiredLocalX * desiredLocalX + desiredLocalZ * desiredLocalZ;

        if (desiredLocalLengthSqr > 1.0D)
        {
            double desiredLocalLength = Math.sqrt(desiredLocalLengthSqr);
            desiredLocalX /= desiredLocalLength;
            desiredLocalZ /= desiredLocalLength;
        }

        float yawRad = self.getYRot() * ((float) Math.PI / 180.0F);
        double sin = Math.sin(yawRad);
        double cos = Math.cos(yawRad);

        double desiredWorldX = desiredLocalX * cos - desiredLocalZ * sin;
        double desiredWorldZ = desiredLocalZ * cos + desiredLocalX * sin;
        double desiredWorldLengthSqr = desiredWorldX * desiredWorldX + desiredWorldZ * desiredWorldZ;

        if (desiredWorldLengthSqr < 1.0E-7D)
        {
            return;
        }

        double desiredWorldLength = Math.sqrt(desiredWorldLengthSqr);
        desiredWorldX = desiredWorldX / desiredWorldLength * vanillaBoostLength;
        desiredWorldZ = desiredWorldZ / desiredWorldLength * vanillaBoostLength;

        self.setDeltaMovement(this.xtweak$preJumpX + desiredWorldX, after.y, this.xtweak$preJumpZ + desiredWorldZ);
    }

    @ModifyArg(
            method = "handleRelativeFrictionAndCalculateMovement",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V"
            ),
            index = 0
    )
    private float xtweak$scaleDirectionalAcceleration(float speed)
    {
        if (MultiDirectionalMovement.isEnabled() == false || MultiDirectionalMovement.hasCustomSpeed() == false)
        {
            return speed;
        }

        LivingEntity self = (LivingEntity) (Object) this;

        if ((self instanceof LocalPlayer) == false)
        {
            return speed;
        }

        LocalPlayer player = (LocalPlayer) self;

        if (self.isSprinting() == false || player.input == null)
        {
            return speed;
        }

        Vec2 move = player.input.getMoveVector();

        if (move == null)
        {
            return speed;
        }

        double forward = move.y;
        double side = move.x;

        if (MultiDirectionalMovement.hasMovementInput(forward, side) == false)
        {
            return speed;
        }

        double multiplier = MultiDirectionalMovement.directionMultiplier(forward, side);

        if (Math.abs(multiplier - 1.0D) < 1.0E-5D)
        {
            return speed;
        }

        return (float) (speed * multiplier);
    }
}
