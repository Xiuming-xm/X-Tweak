package ink.xiuming.xtweak.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.easter.GlitchState;

/**
 * 污染源玩家在客户端不可被选中。
 *
 * <p>原版准星拾取用的是 {@code EntitySelector.CAN_BE_PICKED}（内部调用
 * {@code Entity#isPickable}），玉等预览/检测模组也基本基于同一个谓词；
 * 这里让 {@code LivingEntity#isPickable} 对污染源返回 false，所有走这条路的检测都选不中他。</p>
 *
 * <p>只影响客户端拾取判定，不影响实体渲染、碰撞与服务端行为。</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityPickableMixin
{
    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void xtweak$unpickablePollutionSource(CallbackInfoReturnable<Boolean> cir)
    {
        if (GlitchState.shouldHideEntity((Entity) (Object) this))
        {
            cir.setReturnValue(false);
        }
    }
}