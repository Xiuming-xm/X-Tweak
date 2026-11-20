package ink.xiuming.xtweak.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import ink.xiuming.xtweak.feature.AsyncParticles;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Map;
import java.util.function.BiConsumer;

/** 把 ParticleEngine.tick() 里按渲染类型串行的 tickParticles 改成可并行的版本。 */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineAsyncMixin
{
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;forEach(Ljava/util/function/BiConsumer;)V"))
    private void xtweak$asyncTickGroups(Map<ParticleRenderType, ParticleGroup<?>> groups,
            BiConsumer<ParticleRenderType, ParticleGroup<?>> action)
    {
        AsyncParticles.tickGroups(groups, action);
    }

    @WrapMethod(method = "add")
    private void xtweak$lockedAdd(Particle particle, Operation<Void> original)
    {
        if (AsyncParticles.isRunning())
        {
            synchronized (AsyncParticles.ENGINE_LOCK)
            {
                original.call(particle);
            }

            return;
        }

        original.call(particle);
    }

    @WrapMethod(method = "createParticle(Lnet/minecraft/core/particles/ParticleOptions;"
            + "DDDDDD)Lnet/minecraft/client/particle/Particle;")
    private Particle xtweak$lockedCreateParticle(ParticleOptions options, double x, double y, double z,
            double xSpeed, double ySpeed, double zSpeed, Operation<Particle> original)
    {
        if (AsyncParticles.isRunning())
        {
            synchronized (AsyncParticles.ENGINE_LOCK)
            {
                return original.call(options, x, y, z, xSpeed, ySpeed, zSpeed);
            }
        }

        return original.call(options, x, y, z, xSpeed, ySpeed, zSpeed);
    }
}
