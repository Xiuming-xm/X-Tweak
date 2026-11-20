package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.fix.CrashGuard;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

@Mixin(EntityRenderDispatcher.class)
public abstract class CrashGuardEntityRenderMixin
{
    @WrapMethod(method = "extractEntity")
    private EntityRenderState xtweak$guardEntityExtract(Entity entity, float partialTick,
            Operation<EntityRenderState> original)
    {
        try
        {
            return original.call(entity, partialTick);
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("实体渲染", entity, error))
            {
                return null;
            }

            throw error;
        }
    }
}
