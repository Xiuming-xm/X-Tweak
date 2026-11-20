package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.RenderDetailBudget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.core.particles.ParticleOptions;

import java.util.Map;

/**
 * 粒子软上限：超过预算后不再创建远处粒子（近处特效始终保留）。
 *
 * 性能：粒子总数每个游戏 tick 只统计一次（预算判定允许滞后一个 tick），
 * 避免每次粒子生成都全量遍历所有 ParticleGroup。
 */
@Mixin(ParticleEngine.class)
public abstract class ParticleBudgetMixin
{
    @Shadow
    @Final
    private Map<ParticleRenderType, ParticleGroup<?>> particles;

    @Unique
    private long xtweak$particleCacheTick = Long.MIN_VALUE;

    @Unique
    private int xtweak$particleCacheTotal = -1;

    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void xtweak$particleBudget(ParticleOptions options, double x, double y, double z,
            double xSpeed, double ySpeed, double zSpeed, CallbackInfoReturnable<Particle> cir)
    {
        if (RenderDetailBudget.shouldSkipParticle(this.xtweak$countParticles(), x, y, z))
        {
            cir.setReturnValue(null);
        }
    }

    private int xtweak$countParticles()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft == null ? null : minecraft.level;

        if (level == null)
        {
            return xtweak$countParticlesNow();
        }

        final long tick = level.getGameTime();

        if (tick == this.xtweak$particleCacheTick && this.xtweak$particleCacheTotal >= 0)
        {
            return this.xtweak$particleCacheTotal;
        }

        final int total = xtweak$countParticlesNow();

        this.xtweak$particleCacheTick = tick;
        this.xtweak$particleCacheTotal = total;

        return total;
    }

    private int xtweak$countParticlesNow()
    {
        int total = 0;

        for (final ParticleGroup<?> group : this.particles.values())
        {
            total += group.size();
        }

        return total;
    }
}
