package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import ink.xiuming.xtweak.feature.ExploitProbeGuard;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.world.item.ItemStack;

@Mixin(AnvilScreen.class)
public abstract class AnvilScreenMixin
{
    @ModifyVariable(
            method = "slotChanged(Lnet/minecraft/world/inventory/AbstractContainerMenu;ILnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"),
            argsOnly = true,
            index = 3)
    private ItemStack xtweak$sanitizeAnvilHoverName(ItemStack stack)
    {
        return ExploitProbeGuard.sanitizeAnvilStack(stack);
    }
}
