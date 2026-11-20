package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.SleepMonsterHighlight;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

@Mixin(EntityRenderDispatcher.class)
public abstract class SleepThreatRenderMixin
{
    @Inject(method = "extractEntity", at = @At("TAIL"))
    private void xtweak$sleepMonsterOutline(Entity entity, float partialTick,
                                            CallbackInfoReturnable<EntityRenderState> cir)
    {
        SleepMonsterHighlight.applyRenderState(entity, cir.getReturnValue());
    }
}
