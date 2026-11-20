package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.fix.CrashGuard;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;

@Mixin(ParticleEngine.class)
public abstract class CrashGuardParticleMixin
{
    @WrapMethod(method = "createParticle(Lnet/minecraft/core/particles/ParticleOptions;"
            + "DDDDDD)Lnet/minecraft/client/particle/Particle;")
    private Particle xtweak$guardCreateParticle(ParticleOptions options, double x, double y, double z,
            double xSpeed, double ySpeed, double zSpeed, Operation<Particle> original)
    {
        try
        {
            return original.call(options, x, y, z, xSpeed, ySpeed, zSpeed);
        }
        catch (Throwable error)
        {
            String key = options == null ? "?" : String.valueOf(options.getType());

            if (CrashGuard.shouldCatch("粒子生成", key, error))
            {
                return null;
            }

            throw error;
        }
    }
}