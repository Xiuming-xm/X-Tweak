package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ItemEntityPhysicsRenderState;
import ink.xiuming.xtweak.feature.DropStyleManager;

import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;

@Mixin(ItemEntityRenderer.class)
public abstract class DropPhysicsRotationMixin
{
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;"
            + "Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("HEAD"), require = 1)
    private void xtweak$resetPhysicsFields(ItemEntity entity, ItemEntityRenderState state,
            float partialTick, CallbackInfo ci)
    {
        if (DropStyleManager.isPhysicsMode() == false)
        {
            return;
        }

        if (state == null)
        {
            return;
        }

        if ((state instanceof ItemEntityPhysicsRenderState) == false)
        {
            return;
        }

        ((ItemEntityPhysicsRenderState) (Object) state).resetPhysic();
    }
}
