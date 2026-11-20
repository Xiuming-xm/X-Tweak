package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.SignClickThrough;
import ink.xiuming.xtweak.feature.containerfill.ContainerFill;
import ink.xiuming.xtweak.feature.containerfill.ContainerFillSession;
import ink.xiuming.xtweak.feature.debug.BlockHighlightTest;
import ink.xiuming.xtweak.feature.HarvestAutoSeed;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin
{
    @Shadow
    private ItemStack destroyingItem;

    @ModifyVariable(method = "sameDestroyTarget", at = @At("STORE"))
    private ItemStack xtweak$keepBreakingStack(ItemStack stack)
    {
        if (XTweakConfigs.Features.BREAK_FREE.getBooleanValue())
        {
            return this.destroyingItem;
        }

        return stack;
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void xtweak$containerFillSneakGuard(LocalPlayer player, InteractionHand hand,
            BlockHitResult hitResult, CallbackInfoReturnable<InteractionResult> cir)
    {
        if (ContainerFillSession.shouldBlockSneakInteraction(player, hitResult))
        {
            ContainerFill.handleSneakInteraction(player, hitResult);
            cir.setReturnValue(InteractionResult.CONSUME);
        }
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void xtweak$farmAutomationWithSeed(LocalPlayer player, InteractionHand hand, BlockHitResult hitResult,
            CallbackInfoReturnable<InteractionResult> cir)
    {
        if (HarvestAutoSeed.tryHarvest(player, hand, hitResult, (MultiPlayerGameMode) (Object) this))
        {
            cir.setReturnValue(InteractionResult.CONSUME);
        }
    }

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void xtweak$blockHighlightTest(LocalPlayer player, InteractionHand hand, BlockHitResult hitResult,
            CallbackInfoReturnable<InteractionResult> cir)
    {
        if (hand != InteractionHand.MAIN_HAND)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.level == null || hitResult == null)
        {
            return;
        }

        BlockHighlightTest.toggle(minecraft.level.dimension(), hitResult.getBlockPos());
    }

    @ModifyVariable(method = "useItemOn", at = @At("HEAD"), argsOnly = true)
    private BlockHitResult xtweak$signClickThrough(BlockHitResult hitResult)
    {
        Minecraft minecraft = Minecraft.getInstance();

        return SignClickThrough.modifyHit(minecraft == null ? null : minecraft.player, hitResult);
    }

}
