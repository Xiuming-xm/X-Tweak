package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.fix.DoubleClickRestoreFix;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class DoubleClickRestoreCreativeMixin
{
    @Inject(method = "slotClicked", at = @At("HEAD"))
    private void xtweak$recordDoubleClickCollectCreative(Slot slot, int slotId, int button, ClickType clickType,
            CallbackInfo ci)
    {
        DoubleClickRestoreFix.onSlotClicked(clickType, slot);
    }
}
