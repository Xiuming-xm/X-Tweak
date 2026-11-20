package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.display.DragonEggTeleportHighlight;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DragonEggBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

@Mixin(DragonEggBlock.class)
public abstract class DragonEggUseMixin
{
    @Inject(method = "useWithoutItem", at = @At("HEAD"))
    private void xtweak$recordEggUse(BlockState state, Level level, BlockPos pos, Player player,
                                     BlockHitResult hitResult, CallbackInfoReturnable<InteractionResult> cir)
    {
        DragonEggTeleportHighlight.onUse(level, pos);
    }
}
