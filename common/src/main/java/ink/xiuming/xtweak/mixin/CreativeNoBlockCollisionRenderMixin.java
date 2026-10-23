package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import ink.xiuming.xtweak.feature.noclip.CreativeNoBlockCollision;
import net.minecraft.client.renderer.LevelRenderer;

/**
 * 「创造模式无方块碰撞」的<b>渲染注入点</b>：相机卡在实心方块里时，
 * 让 {@code LevelRenderer} 把本地玩家当旁观者处理（关掉 smartCull），
 * 否则整片世界会被当成「被相机所在的方块遮挡」→ 黑屏（需求 5，纯客户端）。
 *
 * <h2>1. 靶子确认（javap -p -c，intermediary 命名空间）</h2>
 *
 * <pre>
 * LevelRenderer.renderLevel(...)                       // class_761.method_22710，全类只 1 个重载
 *   133-148: this.cullTerrain(camera, frustum, this.minecraft.player.isSpectator());
 *            // invokevirtual method_74752:(Lnet/minecraft/class_4184;Lnet/minecraft/class_4604;Z)V
 *
 * LevelRenderer.cullTerrain(Camera, Frustum, boolean)  // class_761.method_74752
 *   256-263: boolean bl15 = this.minecraft.&lt;smartCull&gt;;
 *   265-266: if (!spectator) skip
 *   269-283: if (this.level.getBlockState(camera.getBlockPosition()).canOcclude())
 *   286-287:     bl15 = false;                        // 相机在实心方块里 → 关掉 smartCull
 * </pre>
 *
 * <p>也就是说：<b>相机所在方块会遮挡时，只有「自称旁观者」的那条路会把 smartCull 关掉</b>。
 * 穿墙时相机正好在实心方块内部，不关 smartCull 就等于「整个世界被判定为不可见」，
 * 屏幕上什么都没有。本类把那个 boolean 实参 OR 上我们的判定，
 * 让本地玩家在穿墙期间同样走「看得见世界」这一支。</p>
 *
 * <h2>2. 为什么用 {@code @ModifyArg}（改实参）而不是 {@code @Redirect}</h2>
 *
 * <p>同类功能的常见做法是 {@code @Redirect} 掉 {@code cullTerrain} 实参来源的那次
 * {@code LocalPlayer.isSpectator()} 调用。{@code @Redirect} 一条指令只能有一个接管者，
 * 我们再打同一处就会和它抢；而 {@code @ModifyArg} 改的是<b>另一条指令</b>
 * （{@code cullTerrain} 这次调用本身）的实参，只做
 * {@code 原值 || 我们的判定}，所以可以和别人同时生效、谁先谁后结果一样。</p>
 *
 * <p>只读一个配置项和一个字段、每帧一次，开销可忽略。</p>
 *
 * <h2>3. 回调签名</h2>
 *
 * <p>{@code @ModifyArg} 的回调只接收「被改的那一个实参」并返回同类型；
 * {@code index} <b>不含接收者</b>（{@code cullTerrain} 是实例方法，
 * 参数依次是 Camera=0 / Frustum=1 / boolean=2）。这里 {@code index = 2}；
 * 靶方法 {@code renderLevel} 是实例方法，回调写成实例方法。</p>
 *
 * <h2>4. 关闭开关时的等价性</h2>
 *
 * <p>开关关着（或不在创造 / 没在飞行）时
 * {@link CreativeNoBlockCollision#shouldUseSpectatorCamera()} 返回 {@code false}，
 * 回调返回传进来的原值 —— 与原版逐字一致。</p>
 */
@Mixin(LevelRenderer.class)
public abstract class CreativeNoBlockCollisionRenderMixin
{
    /**
     * 把 {@code cullTerrain(camera, frustum, spectator)} 的第三个实参 OR 上我们的判定。
     *
     * <p>只做「加真」不做「改假」：原版或别的模组已经给 true 时保持 true。</p>
     */
    @ModifyArg(method = "renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;"
            + "Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;"
            + "Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;"
            + "Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V",
            at = @At(value = "INVOKE",
                    target = "method_74752(Lnet/minecraft/class_4184;Lnet/minecraft/class_4604;Z)V",
                    remap = false),
            index = 2)
    private boolean xtweak$creativeNoBlockSpectatorCamera(boolean spectator)
    {
        return spectator || CreativeNoBlockCollision.shouldUseSpectatorCamera();
    }
}
