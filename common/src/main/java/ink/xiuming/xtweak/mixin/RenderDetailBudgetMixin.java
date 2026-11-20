package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.RenderDetailBudget;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

/**
 * 名字牌 / 阴影距离预算：在渲染状态生成后，把超出距离的名字牌与阴影裁掉。
 */
@Mixin(EntityRenderer.class)
public abstract class RenderDetailBudgetMixin<T extends Entity, S extends EntityRenderState>
{
    @Inject(
            method = "createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
            at = @At("RETURN"))
    private void xtweak$trimDetail(T entity, float partialTick, CallbackInfoReturnable<S> cir)
    {
        final S state = cir.getReturnValue();

        if (state != null)
        {
            RenderDetailBudget.trim(entity, state);
        }
    }
}
