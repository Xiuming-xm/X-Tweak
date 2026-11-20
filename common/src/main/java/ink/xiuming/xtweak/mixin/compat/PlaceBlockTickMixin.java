package ink.xiuming.xtweak.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.LpctoolsCompat;
import net.minecraft.core.BlockPos;

/** 取物期间暂停填充助手的放置动作，避免拿着错误物品右键。 */
@Mixin(targets = "lpctools.tools.fillingAssistant.PlaceBlockTick")
public abstract class PlaceBlockTickMixin
{
    @Inject(method = "onEndTick", at = @At("HEAD"), cancellable = true)
    private void xtweak$pauseFilling(CallbackInfo ci)
    {
        if (LpctoolsCompat.shouldPauseFilling())
        {
            ci.cancel();
        }
    }

    @Inject(method = "tryPut", at = @At("HEAD"), cancellable = true)
    private void xtweak$pausePut(BlockPos pos, @Coerce Object restockTest, CallbackInfoReturnable<Boolean> cir)
    {
        if (LpctoolsCompat.shouldPauseFilling())
        {
            cir.setReturnValue(false);
        }
    }
}
