package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.feature.LocalNoFall;
import net.minecraft.client.player.LocalPlayer;

@Mixin(LocalPlayer.class)
public abstract class LocalFlightFallGroundMixin
{
    private boolean xtweak$noFallGround(LocalPlayer self)
    {
        return LocalNoFall.packetOnGround(self);
    }

    @Redirect(require = 0, method = "sendPosition()V", at = @At(value = "INVOKE",
            target = "method_24828()Z", ordinal = 0, remap = false))
    private boolean xtweak$noFallGround0(LocalPlayer self) { return this.xtweak$noFallGround(self); }

    @Redirect(require = 0, method = "sendPosition()V", at = @At(value = "INVOKE",
            target = "method_24828()Z", ordinal = 1, remap = false))
    private boolean xtweak$noFallGround1(LocalPlayer self) { return this.xtweak$noFallGround(self); }

    @Redirect(require = 0, method = "sendPosition()V", at = @At(value = "INVOKE",
            target = "method_24828()Z", ordinal = 2, remap = false))
    private boolean xtweak$noFallGround2(LocalPlayer self) { return this.xtweak$noFallGround(self); }

    @Redirect(require = 0, method = "sendPosition()V", at = @At(value = "INVOKE",
            target = "method_24828()Z", ordinal = 3, remap = false))
    private boolean xtweak$noFallGround3(LocalPlayer self) { return this.xtweak$noFallGround(self); }

    @Redirect(require = 0, method = "sendPosition()V", at = @At(value = "INVOKE",
            target = "method_24828()Z", ordinal = 4, remap = false))
    private boolean xtweak$noFallGround4(LocalPlayer self) { return this.xtweak$noFallGround(self); }

    @Redirect(require = 0, method = "sendPosition()V", at = @At(value = "INVOKE",
            target = "method_24828()Z", ordinal = 5, remap = false))
    private boolean xtweak$noFallGround5(LocalPlayer self) { return this.xtweak$noFallGround(self); }
}
