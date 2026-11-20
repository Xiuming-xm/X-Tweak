package ink.xiuming.xtweak.mixin;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.feature.CameraOffset;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

@Mixin(Camera.class)
public abstract class CameraOffsetMixin
{
    @Unique
    private final double[] xtweak$offset = new double[5];

    @Shadow
    public abstract Vec3 position();

    @Shadow
    public abstract float xRot();

    @Shadow
    public abstract float yRot();

    @Shadow
    public abstract Quaternionf rotation();

    @Shadow
    public abstract Vector3fc forwardVector();

    @Shadow
    public abstract Vector3fc upVector();

    @Shadow
    public abstract Vector3fc leftVector();

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Inject(method = "setup", at = @At("RETURN"))
    private void xtweak$applyCameraOffset(Level level, Entity entity, boolean thirdPerson,
                                          boolean inverseView, float partialTick, CallbackInfo ci)
    {
        if (ink.xiuming.xtweak.config.XTweakConfigs.Features.CAMERA_OFFSET.getBooleanValue() == false)
        {
            return;
        }

        LocalPlayer localPlayer = Minecraft.getInstance().player;

        if (localPlayer != null && entity != localPlayer && entity != localPlayer.getVehicle())
        {
            return;
        }

        int perspective = thirdPerson ? (inverseView ? 2 : 1) : 0;

        Vec3 velocity = entity.getDeltaMovement();

        double[] out = CameraOffset.offset();

        boolean ok = CameraOffset.onCameraUpdate(
                velocity.x, velocity.y, velocity.z,
                this.yRot(), this.xRot(), perspective,
                ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.FIRST_PERSON.getBooleanValue(),
                ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.THIRD_PERSON.getBooleanValue());

        if (ok == false)
        {
            return;
        }

        double offsetX = out[0];
        double offsetY = out[1];
        double offsetZ = out[2];

        double pitch = out[3];
        double yaw = out[4];
        double roll = out[5];

        if (offsetX != 0.0D || offsetY != 0.0D || offsetZ != 0.0D)
        {
            this.setPosition(this.position().add(offsetX, offsetY, offsetZ));
        }

        if (pitch != 0.0D || yaw != 0.0D)
        {
            this.setRotation(this.yRot() + (float) yaw, this.xRot() + (float) pitch);
        }

        if (roll != 0.0D)
        {
            Quaternionf quaternion = this.rotation();

            quaternion.rotateAxis((float) Math.toRadians(roll), 0.0F, 0.0F, 1.0F);

            ((Vector3f) this.forwardVector()).set(0.0F, 0.0F, 1.0F).rotate(quaternion);
            ((Vector3f) this.upVector()).set(0.0F, 1.0F, 0.0F).rotate(quaternion);
            ((Vector3f) this.leftVector()).set(1.0F, 0.0F, 0.0F).rotate(quaternion);
        }
    }
}
