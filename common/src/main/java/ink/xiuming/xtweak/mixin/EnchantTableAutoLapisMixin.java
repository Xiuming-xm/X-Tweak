package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.EnchantTableAutoLapis;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;

@Mixin(EnchantmentScreen.class)
public abstract class EnchantTableAutoLapisMixin
{
    @Inject(method = "containerTick", at = @At("TAIL"))
    private void xtweak$autoLapis(CallbackInfo ci)
    {
        EnchantTableAutoLapis.onContainerTick(((EnchantmentScreen) (Object) this).getMenu());
    }
}
