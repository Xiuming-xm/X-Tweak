package ink.xiuming.xtweak.fabric.easter.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import ink.xiuming.xtweak.feature.easter.GlitchState;

/**
 * 捕获本帧世界渲染使用的投影矩阵。
 *
 * <p>{@code GameRenderer.renderLevel} 里先算 {@code getFov(...)} / {@code getProjectionMatrix(fov)}，
 * 再把矩阵交给 {@code levelProjectionMatrixBuffer.getBuffer(matrix)} 上传。这里只拦 renderLevel 里的这次调用，
 * 拿到的是精确的世界透视投影；GUI 阶段的正交投影不经过这个方法，所以不会覆盖掉。</p>
 *
 * <p>噪域需要它把目标玩家的世界包围盒投到屏幕上，才能只噪他一个人。
 * {@code require = 0}：即使注入点变化也不阻止启动，{@link GlitchState} 会退回基础 FOV 估算。</p>
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererProjectionMixin
{
    @ModifyArg(
            method = "renderLevel",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/PerspectiveProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"),
            index = 0,
            require = 0)
    private Matrix4f xtweak$captureWorldProjection(Matrix4f projection)
    {
        GlitchState.captureProjection(projection);
        return projection;
    }
}
