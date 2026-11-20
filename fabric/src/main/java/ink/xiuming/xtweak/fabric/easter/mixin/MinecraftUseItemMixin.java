package ink.xiuming.xtweak.fabric.easter.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.easter.GlitchState;

/** 干扰彩蛋激活时，禁止右键与目标玩家交互（交易、骑乘、打开界面等）。 */
@Mixin(Minecraft.class)
public abstract class MinecraftUseItemMixin
{
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void xtweak$blockGlitchTargetUse(CallbackInfo ci)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.hitResult instanceof EntityHitResult hit && GlitchState.shouldBlock(hit.getEntity()))
        {
            ci.cancel();
        }
    }
}
