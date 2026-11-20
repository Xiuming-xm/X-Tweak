package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.SelfActionGuard;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.feature.piston.PbBreaker;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;

@Mixin(MultiPlayerGameMode.class)
public abstract class PbGameModeMixin
{
    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void pb$captureSceneAndCutPower(BlockPos pos, CallbackInfoReturnable<Boolean> cir)
    {
        if (SelfActionGuard.isOwned() == false)
        {
            if (PbBreaker.isMiningOurPiston(pos))
            {
                XtweakLog.warn("活塞强制破坏", "凭证", "destroyBlock HEAD 没有自主动作凭证（但正在挖本模组的活塞），仍捕获场景");
                PbBreaker.onBlockBreakStarted(pos);
            }

            return;
        }

        PbBreaker.onBlockBreakStarted(pos);
    }

    @Inject(method = "startPrediction", at = @At("RETURN"))
    private void pb$placeReplacementAfterBreakPacket(CallbackInfo ci)
    {
        if (SelfActionGuard.isOwned() == false)
        {
            if (PbBreaker.shouldPlaceReplacement())
            {
                XtweakLog.warn("活塞强制破坏", "凭证", "startPrediction RETURN 没有自主动作凭证（但有待放场景），仍补放替换活塞");
                PbBreaker.onPredictionSent();
            }

            return;
        }

        PbBreaker.onPredictionSent();
    }
}
