package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.StonecutterMenu;

@Mixin(StonecutterMenu.class)
public abstract class StonecutterMenuMixin
{
    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true)
    private void xtweak$ignoreBlankRecipeClick(Player player, int index, CallbackInfoReturnable<Boolean> cir)
    {
        if (XTweakConfigs.Features.STONECUTTER_CLICK_SOUND_FIX.getBooleanValue() == false)
        {
            return;
        }

        StonecutterMenu menu = (StonecutterMenu) (Object) this;

        if (index < 0 || index >= menu.getNumberOfVisibleRecipes())
        {
            cir.setReturnValue(false);
        }
    }
}
