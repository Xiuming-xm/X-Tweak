package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemCooldowns;

@Mixin(ItemCooldowns.class)
public abstract class CrossbowNoCooldownMixin
{
    @Inject(
            method = "addCooldown(Lnet/minecraft/world/item/ItemStack;I)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0)
    private void xtweak$skipCrossbowCooldown(ItemStack stack, int ticks, CallbackInfo ci)
    {
        if (CrossbowNoCooldown.shouldCancelCooldown(stack))
        {
            ci.cancel();
        }
    }
    @Inject(
            method = "addCooldown(Lnet/minecraft/resources/Identifier;I)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0)
    private void xtweak$skipCrossbowGroupCooldown(net.minecraft.resources.Identifier group, int ticks,
            CallbackInfo ci)
    {
        if (group != null && group.getPath().contains("crossbow")
                && CrossbowNoCooldown.isEnabled())
        {
            ci.cancel();
        }
    }
}