package first.iteminstancing.mixin;

import com.mojang.blaze3d.opengl.GlStateManager;
import first.iteminstancing.ItemInstancing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GlStateManager.class)
public abstract class GlStateManagerMixin {
    @Inject(method = "glLinkProgram", at = @At("TAIL"))
    private static void iteminstancing$capture(int program, CallbackInfo ci) { ItemInstancing.IRIS.captureProgram(program); }

    @Inject(method = "glDeleteProgram", at = @At("HEAD"))
    private static void iteminstancing$release(int program, CallbackInfo ci) { ItemInstancing.IRIS.releaseProgram(program); }
}
