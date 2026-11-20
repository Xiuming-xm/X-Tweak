package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

@Mixin(TntBlock.class)
public abstract class TntBlockMixin
{
    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void xtweak$playItemSoundWhenIgnitingTnt(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir)
    {
        if (XTweakConfigs.Features.TNT_IGNITE_SOUND_FIX.getBooleanValue() == false)
        {
            return;
        }

        if (level.isClientSide() == false)
        {
            return;
        }

        InteractionResult result = cir.getReturnValue();

        if (result == null || result.consumesAction() == false)
        {
            return;
        }

        RandomSource random = level.getRandom();

        if (stack.is(Items.FLINT_AND_STEEL))
        {
            level.playLocalSound(pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F,
                    0.8F + random.nextFloat() * 0.4F, false);
        }
        else if (stack.is(Items.FIRE_CHARGE))
        {
            level.playLocalSound(pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.0F,
                    1.0F + (random.nextFloat() - random.nextFloat()) * 0.2F, false);
        }
    }
}
