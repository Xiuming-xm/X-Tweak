package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.fix.CrashGuard;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;

@Mixin(BlockEntityRenderDispatcher.class)
public abstract class CrashGuardBlockEntityRenderMixin
{
    @WrapMethod(method = "tryExtractRenderState")
    private BlockEntityRenderState xtweak$guardBlockEntityExtract(BlockEntity blockEntity, float partialTick,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay, Operation<BlockEntityRenderState> original)
    {
        try
        {
            return original.call(blockEntity, partialTick, crumblingOverlay);
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("方块实体渲染", blockEntity, error))
            {
                return null;
            }

            throw error;
        }
    }
}
