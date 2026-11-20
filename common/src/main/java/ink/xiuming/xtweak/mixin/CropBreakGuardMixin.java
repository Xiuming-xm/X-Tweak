package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.CropBreakGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(MultiPlayerGameMode.class)
public abstract class CropBreakGuardMixin
{
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void xtweak$cropBreakGuardStart(BlockPos pos, Direction direction,
            CallbackInfoReturnable<Boolean> cir)
    {
        if (this.xtweak$cropBreakGuard(pos))
        {
            CropBreakGuard.onBlocked(pos);
            cir.setReturnValue(Boolean.FALSE);
        }
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void xtweak$cropBreakGuardContinue(BlockPos pos, Direction direction,
            CallbackInfoReturnable<Boolean> cir)
    {
        if (this.xtweak$cropBreakGuard(pos))
        {
            CropBreakGuard.onBlocked(pos);
            cir.setReturnValue(Boolean.TRUE);
        }
    }

    private boolean xtweak$cropBreakGuard(BlockPos pos)
    {
        ClientLevel level = this.minecraft.level;

        if (level == null || pos == null)
        {
            return false;
        }

        BlockState state = level.getBlockState(pos);

        if (state.isAir())
        {
            return false;
        }

        return CropBreakGuard.shouldBlock(state);
    }
}
