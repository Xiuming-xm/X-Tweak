package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.MultiDirectionalMovement;
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;

/**
 * 全向移动 —— 放宽原版的“前进输入”判定。
 *
 * <p>MC 1.21.11 里 {@code ClientInput#hasForwardImpulse()} 只判断
 * {@code moveVector.y > 1.0E-5F}（即只认前进）。这个方法被
 * {@code LocalPlayer#canStartSprinting()}、{@code shouldStopRunSprinting()}、
 * {@code shouldStopSwimSprinting()} 以及 {@code aiStep()} 使用，
 * 因此侧向 / 后退移动时既无法起跑也无法维持冲刺。</p>
 *
 * <p>功能开启时改为：任意方向（前后左右）有输入即返回 true。</p>
 */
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
