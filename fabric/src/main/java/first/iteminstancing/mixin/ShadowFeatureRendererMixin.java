package first.iteminstancing.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import first.iteminstancing.ItemInstancing;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ShadowFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;

@Mixin(ShadowFeatureRenderer.class)
public abstract class ShadowFeatureRendererMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollection;getShadowSubmits()Ljava/util/List;"))
    private List<SubmitNodeStorage.ShadowSubmit> iteminstancing$shadows(SubmitNodeCollection nodes, Operation<List<SubmitNodeStorage.ShadowSubmit>> original) {
        return ItemInstancing.SHADOWS.collect(original.call(nodes));
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void iteminstancing$flush(CallbackInfo ci) { ItemInstancing.SHADOWS.flush(); }
}
