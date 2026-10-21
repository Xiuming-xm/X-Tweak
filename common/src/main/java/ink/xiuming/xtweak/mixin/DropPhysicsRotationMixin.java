package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ItemEntityPhysicsRenderState;
import ink.xiuming.xtweak.feature.DropStyleManager;

import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * 「掉落物形式 → 物理掉落物」—— 渲染状态提取阶段的<b>字段清零</b>。
 *
 * <h2>为什么它独立存在（而 TAIL 那条搬到了 {@code DropPhysicsRenderMixin}）</h2>
 * <p>{@code submit} 的 HEAD 与 {@code extractRenderState} 的 TAIL 都放在
 * {@link DropPhysicsRenderMixin} 里（它承担「HEAD 接管提交、TAIL 搬运物理量」两件事）。</p>
 * <p>这个类因此只剩下一件事：{@code extractRenderState} 的 <b>HEAD 清零</b>。
 * 它<b>不是</b>必需的一层，而是本工程自己加的卫生措施，理由见下。</p>
 *
 * <h2>为什么需要 HEAD 清零</h2>
 * <p>1.21.11 的 {@code ItemEntityRenderState} 实例是<b>按渲染器复用</b>的
 * （{@code EntityRenderer.createRenderState()} 只在渲染器构造/重建时新建），
 * 所以同一个对象会轮流承载不同的掉落物。上一版的写法是「HEAD 清零 + TAIL 写入」，
 * 把「有没有写」和「写了什么」彻底解耦：只要提交阶段读到非 0，它就一定是本帧本实体算出来的。</p>
 * <p>本轮重做<b>保留</b>这层清零（零成本：四个字段写 0，不涉及任何计算或注入点风险），
 * 因为它在「TAIL 那条路因为任何原因没走到」时能保证看到的是原版姿态
 * （{@code rotX/rotY = 0} ⇒ {@code Axis.YP.rotation(0)} / {@code Axis.ZP.rotation(0)}
 * 都是单位四元数 ⇒ 纯平移，等价于原版那条 <i>没有</i> 自转的姿态链），
 * 而不是<b>上一个实体</b>的角度。</p>
 *
 * <h2>注入点核对（1.21.11 官方映射 jar，javap -p）</h2>
 * <pre>
 * public class net.minecraft.client.renderer.entity.ItemEntityRenderer   // ← class，不是 interface
 *         extends EntityRenderer&lt;ItemEntity, ItemEntityRenderState&gt; {
 *   public void extractRenderState(ItemEntity, ItemEntityRenderState, float);   // ← 目标，public
 *   public void extractRenderState(Entity, EntityRenderState, float);           // 桥方法，被描述符排除
 * }
 * </pre>
 * <p>描述符按具体重载写全 ⇒ 候选<b>唯一</b>（全类同名方法只有 2 个，其中一个是桥方法），
 * {@code @At("HEAD")} 天然唯一，<b>无需 {@code ordinal}</b>。
 * 本类没有任何 {@code @At(target = ...)}，也没有 {@code @ModifyArg}。</p>
 *
 * <h2>关闭开关时的等价性</h2>
 * <p>非物理模式（总开关关 / {@code VANILLA} / {@code FLAT_2D}）下
 * {@link DropStyleManager#isPhysicsMode()} 为 false，本方法立刻 return，
 * <b>连四个字段都不写</b>。而提交阶段的 {@code DropPhysicsRenderMixin} 同样直接放行原版，
 * 所以那段字段根本没有被读的机会 ⇒ 与原版逐帧一致。
 * 本 mixin 自身不 push/pop 姿势栈、不改控制流、没有返回值。</p>
 *
 * <p><b>纯视觉 / 纯客户端：</b>本 mixin 只写 {@code ItemEntityRenderState} 上的
 * {@code @Unique} 字段，不碰 {@code ItemEntity} 自身
 * （旧实现那行 {@code entity.setXRot(...)} 在本工程里从未存在过；
 * 真正会写实体 {@code xRot} 的是 {@link DropStyleManager#calculateRotation}，
 * 那是本工程物理模式的角度累加器，只在物理模式下生效）。</p>
 */
@Mixin(ItemEntityRenderer.class)
public abstract class DropPhysicsRotationMixin
{
    /**
     * HEAD：把本帧的四个物理字段清零。
     *
     * <p>只在物理模式下做（非物理模式一个字段都不写，保证等价性）。</p>
     */
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;"
            + "Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("HEAD"), require = 1)
    private void xtweak$resetPhysicsFields(ItemEntity entity, ItemEntityRenderState state,
            float partialTick, CallbackInfo ci)
    {
        if (DropStyleManager.isPhysicsMode() == false)
        {
            return;
        }

        if (state == null)
        {
            return;
        }

        if ((state instanceof ItemEntityPhysicsRenderState) == false)
        {
            return;
        }

        // 清零而不是「什么都不做」：渲染状态是按渲染器复用的对象，
        // TAIL 那条路如果没走到，残留的会是上一个实体的角度。
        ((ItemEntityPhysicsRenderState) (Object) state).resetPhysic();
    }
}
