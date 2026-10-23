package ink.xiuming.xtweak.mixin.fix;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;

import ink.xiuming.xtweak.feature.fix.CrashGuard;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;

/**
 * <b>「常见崩溃拦截」的世界渲染总闸</b> —— 渲染世界时任何一处拿到 null 都不再带走整局游戏。
 *
 * <h2>为什么需要这一层（而不是继续逐个补）</h2>
 *
 * <p>2026-10-23 实测的崩溃是一串「资源重载没跑完就开始渲染世界」的同源问题，
 * 每补一处就换一个受害者：</p>
 *
 * <pre>
 * ① EntityRenderDispatcher.shouldRender  → 渲染器表 null     （已单独拦）
 * ② ParticleEngine.createParticle         → 粒子贴图集 null  （已单独拦）
 * ③ ModelManager.getMissingBlockStateModel→ 缺失模型表 null  （已单独拦）
 * ④ LevelRenderer.renderLevel             → skyRendering null ← 本类
 * </pre>
 *
 * <p>前三条都有「干净的局部降级」（跳过这个实体 / 这个粒子 / 这个模型），所以单独拦更好 ——
 * 世界照常渲染，只是少画一点。但 ④ 不同：它在<b>渲染世界的总入口</b>上，接着往下还有
 * 天空、地形、实体、粒子……逐个补是无底洞，而且每补一次都要等一次崩溃报告。</p>
 *
 * <h2>靶子（javap 实测，1.21.11）</h2>
 *
 * <pre>
 * public void net.minecraft.client.renderer.LevelRenderer.renderLevel(
 *     com.mojang.blaze3d.resource.GraphicsResourceAllocator,
 *     net.minecraft.client.DeltaTracker, boolean, net.minecraft.client.Camera,
 *     org.joml.Matrix4f, org.joml.Matrix4f, org.joml.Matrix4f,
 *     com.mojang.blaze3d.buffers.GpuBufferSlice, org.joml.Vector4f, boolean)
 * </pre>
 *
 * <p>（崩溃报告里显示的 {@code WorldRenderer.render} 是<b>旧映射名</b>，两者是同一个方法。）</p>
 *
 * <h2>降级语义</h2>
 *
 * <p>出异常时<b>直接返回，这一帧不画世界</b>：相机后面的旧画面留在屏幕上（不会黑屏，
 * 也不会掉到虚空视角 —— 世界渲染整帧都没开始），下一帧再试。资源重载完成后自然恢复。
 * 这是「不崩溃、不渲染、等正式加载完成再画」的直接实现。</p>
 *
 * <p>只有开关打开、且异常不是 {@code VirtualMachineError} / {@code InterruptedException}
 * 时才拦；否则原样抛出，让真 bug 可见。每次拦截会走 CrashGuard 的「同一对象只提示一次」
 * 机制，聊天栏/日志各一条，不会刷屏。</p>
 */
@Mixin(LevelRenderer.class)
public abstract class CrashGuardWorldRenderMixin
{
    @WrapMethod(method = "renderLevel"
            + "(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;"
            + "Lnet/minecraft/client/DeltaTracker;"
            + "ZLnet/minecraft/client/Camera;"
            + "Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;"
            + "Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"
            + "Lorg/joml/Vector4f;"
            + "Z)V")
    private void xtweak$guardWorldRender(GraphicsResourceAllocator resourceAllocator,
            DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera,
            Matrix4f frustumMatrix, Matrix4f projectionMatrix, Matrix4f positionMatrix,
            GpuBufferSlice fogBuffer, Vector4f fogColor, boolean shouldRenderSky,
            Operation<Void> original)
    {
        try
        {
            original.call(resourceAllocator, deltaTracker, renderBlockOutline, camera,
                    frustumMatrix, projectionMatrix, positionMatrix, fogBuffer, fogColor, shouldRenderSky);
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("世界渲染", "renderLevel", error))
            {
                // 这一帧不画世界（旧画面留着），下一帧再试 —— 等资源重载完成后自动恢复。
                return;
            }

            throw error;
        }
    }
}