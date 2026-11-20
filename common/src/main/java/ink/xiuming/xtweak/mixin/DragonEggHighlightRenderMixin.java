package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.display.DragonEggTeleportHighlight;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;

@Mixin(LevelRenderer.class)
public abstract class DragonEggHighlightRenderMixin
{
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void xtweak$dragonEggHighlight(PoseStack poseStack, LevelRenderState levelRenderState,
                                           SubmitNodeCollector collector, CallbackInfo ci)
    {
        DragonEggTeleportHighlight.submit(poseStack, levelRenderState, collector);
    }
}
