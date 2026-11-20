package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.AutoFlipControls;
import ink.xiuming.xtweak.feature.UnlockedCamera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
public abstract class EntityTurnMixin
{
    @Shadow
    private float xRot;

    @Shadow
    public float xRotO;

    @Shadow
    public float yRotO;

    @Shadow
    public abstract float getXRot();

    @Shadow
    public abstract float getYRot();

    @Shadow
    public abstract void setXRot(float xRot);

    @Shadow
    public abstract void setYRot(float yRot);

    @Shadow
    public abstract Entity getVehicle();

    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void xtweak$unlockPitchOnTurn(double yRotDelta, double xRotDelta, CallbackInfo ci)
    {
        if (((Object) this) instanceof LocalPlayer == false || UnlockedCamera.isEnabled() == false)
        {
            return;
        }

        ci.cancel();

        LocalPlayer localPlayer = (LocalPlayer) (Object) this;
        float pitchDelta = (float) xRotDelta * 0.15F;
        float yawDelta = (float) AutoFlipControls.adjustYawDelta(localPlayer, yRotDelta) * 0.15F;
        float limit = UnlockedCamera.pitchLimit();

        this.setXRot(Mth.clamp(this.getXRot() + pitchDelta, -limit, limit));
        this.setYRot(this.getYRot() + yawDelta);

        this.xRotO = Mth.clamp(this.xRotO + pitchDelta, -limit, limit);
        this.yRotO += yawDelta;

        Entity vehicle = this.getVehicle();

        if (vehicle != null)
        {
            vehicle.onPassengerTurned((Entity) (Object) this);
        }
    }

    @Inject(method = "setXRot", at = @At("HEAD"), cancellable = true)
    private void xtweak$unlockPitchOnSet(float xRot, CallbackInfo ci)
    {
        if (((Object) this) instanceof LocalPlayer == false || UnlockedCamera.isEnabled() == false)
        {
            return;
        }

        if (Float.isFinite(xRot) == false)
        {
            return;
        }

        this.xRot = UnlockedCamera.clampPitch(xRot);
        ci.cancel();
    }
}
