package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.fix.CrashGuard;
import ink.xiuming.xtweak.feature.fix.NoModelBakedModel;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.resources.model.ModelManager;

@Mixin(ModelManager.class)
public abstract class CrashGuardMissingModelMixin
{
    @WrapMethod(method = "getMissingBlockStateModel")
    private BlockStateModel xtweak$guardMissingModel(Operation<BlockStateModel> original)
    {
        try
        {
            return original.call();
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("缺失模型表", "getMissingBlockStateModel", error))
            {
                return NoModelBakedModel.INSTANCE;
            }

            throw error;
        }
    }
}