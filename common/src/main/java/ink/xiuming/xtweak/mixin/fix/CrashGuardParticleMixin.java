package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.fix.CrashGuard;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;

/**
 * <b>「常见崩溃拦截」的「粒子生成」隔离</b> —— 贴图集还没就绪时别让一个粒子带走整局游戏。
 *
 * <h2>它拦的是哪一次真实崩溃</h2>
 *
 * <p>2026-10-23 用户实测的第二条崩溃链：</p>
 *
 * <pre>
 * ClientWorld.addParticle / WaterFluid.randomDisplayTick
 *   → ParticleEngine.addParticle            （intermediary method_3057 一侧）
 *   → ParticleEngine.createParticle         （intermediary method_3056）
 *   → …Factory.createParticle
 *   → SimpleSpriteProvider.getSprite → sprites 为 null ⇒ NPE
 * </pre>
 *
 * <p>原因是资源重载还没跑完，粒子贴图集没有 populate；而水下粒子每帧都在生成，
 * 于是一进服就炸。</p>
 *
 * <h2>降级语义</h2>
 *
 * <p>{@code createParticle} 的返回值<b>本来就允许为 null</b>（原版在找不到 provider /
 * provider 拒绝时也返回 null，调用方会跳过这次添加）。所以「出异常 ⇒ 返回 null ⇒
 * 这一次粒子不生成」是原版支持的降级路径，不是硬造非法状态；下一帧自然重试，
 * 等重载完成后粒子恢复正常。</p>
 *
 * <p>开关关闭或异常不可安全跳过时原样抛出。</p>
 */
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
            // 没有实体/方块实体可归因 ⇒ 用粒子类型当去重键
            String key = options == null ? "?" : String.valueOf(options.getType());

            if (CrashGuard.shouldCatch("粒子生成", key, error))
            {
                // null = 这一次不生成粒子（原版支持的降级路径）。
                return null;
            }

            throw error;
        }
    }
}