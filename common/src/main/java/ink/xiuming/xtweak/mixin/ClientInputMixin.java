package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.MultiDirectionalMovement;
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;

@Mixin(ClientInput.class)
public abstract class ClientInputMixin
{
    @Shadow
    protected Vec2 moveVector;

    @Inject(method = "hasForwardImpulse", at = @At("HEAD"), cancellable = true)
    private void xtweak$allowAnyDirectionalImpulse(CallbackInfoReturnable<Boolean> cir)
    {
        if (MultiDirectionalMovement.isEnabled() == false)
        {
            return;
        }

        Vec2 vector = this.moveVector;

        if (vector == null)
        {
            return;
        }

        cir.setReturnValue(
                Math.abs(vector.x) > 1.0E-5F || Math.abs(vector.y) > 1.0E-5F
        );
    }
}
