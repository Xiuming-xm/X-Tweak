package ink.xiuming.xtweak.mixin.debug;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.debug.MiningTimeDisplay;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;

@Mixin(MultiPlayerGameMode.class)
public abstract class MiningTimeDisplayMixin
{
    @Inject(method = "startDestroyBlock", at = @At("HEAD"))
    private void xtweak$onStartDestroy(net.minecraft.core.BlockPos pos,
            net.minecraft.core.Direction face,
            CallbackInfoReturnable<Boolean> cir)
    {
        try
        {
            MiningTimeDisplay.onStartDestroy(pos);
        }
        catch (RuntimeException | LinkageError ignored)
        {
        }
    }

    @Inject(method = "startDestroyBlock", at = @At("RETURN"))
    private void xtweak$afterStartDestroy(net.minecraft.core.BlockPos pos,
            net.minecraft.core.Direction face,
            CallbackInfoReturnable<Boolean> cir)
    {
        try
        {
            MiningTimeDisplay.afterDestroyCall();
        }
        catch (RuntimeException | LinkageError ignored)
        {
        }
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"))
    private void xtweak$onContinueDestroy(net.minecraft.core.BlockPos pos,
            net.minecraft.core.Direction face,
            CallbackInfoReturnable<Boolean> cir)
    {
        try
        {
            MiningTimeDisplay.onContinueDestroy(pos);
        }
        catch (RuntimeException | LinkageError ignored)
        {
        }
    }

    @Inject(method = "continueDestroyBlock", at = @At("RETURN"))
    private void xtweak$afterContinueDestroy(net.minecraft.core.BlockPos pos,
            net.minecraft.core.Direction face,
            CallbackInfoReturnable<Boolean> cir)
    {
        try
        {
            MiningTimeDisplay.afterDestroyCall();
        }
        catch (RuntimeException | LinkageError ignored)
        {
        }
    }

    @Inject(method = "stopDestroyBlock", at = @At("HEAD"))
    private void xtweak$onStopDestroy(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci)
    {
        try
        {
            MiningTimeDisplay.onStopDestroy();
        }
        catch (RuntimeException | LinkageError ignored)
        {
        }
    }
}
