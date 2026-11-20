package ink.xiuming.xtweak.fabric.easter.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.easter.GlitchState;

/** 干扰彩蛋激活时，禁止对目标玩家造成攻击（左键单点）。 */
@Mixin(Minecraft.class)
public abstract class MinecraftStartAttackMixin
{
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void xtweak$blockGlitchTarget(CallbackInfoReturnable<Boolean> cir)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.hitResult instanceof EntityHitResult hit && GlitchState.shouldBlock(hit.getEntity()))
        {
            cir.setReturnValue(false);
        }
    }
}
