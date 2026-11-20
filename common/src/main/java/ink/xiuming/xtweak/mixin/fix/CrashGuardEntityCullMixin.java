package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.fix.CrashGuard;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;

@Mixin(EntityRenderDispatcher.class)
public abstract class CrashGuardEntityCullMixin
{
    @WrapMethod(method = "shouldRender(Lnet/minecraft/world/entity/Entity;"
            + "Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z")
    private boolean xtweak$guardShouldRender(Entity entity, Frustum frustum,
            double camX, double camY, double camZ, Operation<Boolean> original)
    {
        try
        {
            return original.call(entity, frustum, camX, camY, camZ);
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("实体可见性判定", entity, error))
            {
                return false;
            }

            throw error;
        }
    }

    @WrapMethod(method = "getPackedLightCoords", remap = false, require = 0)
    private int xtweak$guardPackedLight(Entity entity, float partialTick, Operation<Integer> original)
    {
        try
        {
            return original.call(entity, partialTick);
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("手部渲染光照", entity, error))
            {
                return 0x00F000F0;
            }

            throw error;
        }
    }
}