package ink.xiuming.xtweak.fabric.easter.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.easter.GlitchState;

/** 干扰彩蛋激活时，按住左键的连续攻击同样落在目标玩家身上也不生效。 */
@Mixin(Minecraft.class)
public abstract class MinecraftContinueAttackMixin
{
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void xtweak$blockGlitchTargetContinued(boolean leftClick, CallbackInfo ci)
    {
        if (!leftClick)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.hitResult instanceof EntityHitResult hit && GlitchState.shouldBlock(hit.getEntity()))
        {
            ci.cancel();
        }
    }
}
