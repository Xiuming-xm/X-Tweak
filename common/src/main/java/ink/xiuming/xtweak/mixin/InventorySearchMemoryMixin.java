package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.item.CreativeModeTab;

import ink.xiuming.xtweak.feature.InventorySearchMemory;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class InventorySearchMemoryMixin
{
    @Shadow
    private static CreativeModeTab selectedTab;

    @Shadow
    private EditBox searchBox;

    @Shadow
    protected abstract void refreshSearchResults();

    @Inject(method = "keyReleased", at = @At("HEAD"))
    private void xtweak$rememberQuery(KeyEvent keyEvent, CallbackInfoReturnable<Boolean> cir)
    {
        InventorySearchMemory.onKeyReleased(this.searchBox);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void xtweak$restoreQueryOnInit(CallbackInfo ci)
    {
        if (InventorySearchMemory.isSearchTab(selectedTab) && InventorySearchMemory.restore(this.searchBox))
        {
            this.refreshSearchResults();
        }
    }

    @Inject(method = "selectTab", at = @At("TAIL"))
    private void xtweak$restoreQueryOnTabSwitch(CreativeModeTab tab, CallbackInfo ci)
    {
        if (InventorySearchMemory.isSearchTab(selectedTab) && InventorySearchMemory.restoreOnTabSwitch(this.searchBox))
        {
            this.refreshSearchResults();
        }
    }

    @Inject(method = "removed", at = @At("TAIL"))
    private void xtweak$rememberQueryOnRemoved(CallbackInfo ci)
    {
        InventorySearchMemory.onScreenRemoved(this.searchBox);
    }
}
