package first.iteminstancing.mixin;

import first.iteminstancing.ItemInstancing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.mojang.blaze3d.opengl.GlCommandEncoder")
public abstract class GlCommandEncoderMixin {
    @Inject(method = "drawFromBuffers", at = @At("HEAD"), cancellable = true)
    private void iteminstancing$draw(CallbackInfo ci) {
        if (ItemInstancing.IRIS.drawCurrent()) ci.cancel();
    }
}
