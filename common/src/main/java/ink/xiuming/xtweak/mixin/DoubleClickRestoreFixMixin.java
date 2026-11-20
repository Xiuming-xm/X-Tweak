package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.fix.DoubleClickRestoreFix;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;

@Mixin(AbstractContainerScreen.class)
public abstract class DoubleClickRestoreFixMixin
{
    @Shadow
    private boolean doubleclick;

    @Shadow
    private Slot lastClickSlot;

    @Inject(method = "slotClicked", at = @At("HEAD"))
    private void xtweak$recordDoubleClickCollect(Slot slot, int slotId, int button, ClickType clickType,
            CallbackInfo ci)
    {
        DoubleClickRestoreFix.onSlotClicked(clickType, slot);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"))
    private void xtweak$downgradeRepeatedCollect(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir)
    {
        if (DoubleClickRestoreFix.shouldDowngradeToPickup(this.lastClickSlot) == false)
        {
            return;
        }

        this.doubleclick = false;
    }
}
