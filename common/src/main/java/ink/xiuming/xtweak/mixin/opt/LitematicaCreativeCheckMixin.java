package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import fi.dy.masa.litematica.util.EntityUtils;
import ink.xiuming.xtweak.feature.litematica.SurvivalToolModes;
import net.minecraft.world.entity.player.Player;

@Mixin(value = EntityUtils.class, remap = false)
public abstract class LitematicaCreativeCheckMixin
{
    @Inject(method = "isCreativeMode", at = @At("RETURN"), cancellable = true)
    private static void xtweak$pretendCreative(Player player, CallbackInfoReturnable<Boolean> cir)
    {
        if (SurvivalToolModes.isEnabled())
        {
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}