package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.noclip.CreativeNoBlockCollision;
import net.minecraft.client.player.LocalPlayer;

/**
 * 「创造模式无方块碰撞」的<b>本地开关注入点</b>：每 tick 在
 * {@code LocalPlayer.aiStep()} 的 HEAD 转调一次
 * {@link CreativeNoBlockCollision#tickLocalPlayer(LocalPlayer)}
 * （需求 5，纯客户端；mixin 侧只有一行）。
 *
 * <h2>1. 靶子确认（javap -p -c，intermediary 运行期命名空间）</h2>
 *
 * <p>证据来源：{@code %USERPROFILE%\.gradle\caches\fabric-loom\minecraftMaven\net\minecraft\}
 * {@code minecraft-merged-intermediary\1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2\}
 * {@code minecraft-merged-intermediary-....jar}，对 {@code net/minecraft/class_746.class}
 * 执行 {@code javap -p -c}：</p>
 *
 * <pre>
 * public void method_6007();                     // = LocalPlayer.aiStep()，本类里只有 1 个
 *   ...
 *   205: getfield  field_5960:Z                  // Entity.noPhysics
 *   209: ifne      340                          // 为真就跳过下面整段「推出方块」
 *   212-337: moveTowardsClosestSpace(四个脚印角)  // method_30673 + suffocatesAt(method_30674)
 * </pre>
 *
 * <p>{@code class_746}（{@code LocalPlayer}）的类声明是
 * {@code public class class_746 extends class_742} —— <b>class</b>（不是 interface），
 * 所以本 mixin 写成 {@code abstract class}。</p>
 *
 * <h2>2. 为什么写在 {@code aiStep} 的 HEAD</h2>
 *
 * <p>原版 {@code Player.tick()}（{@code class_1657.method_5773}）的<b>头两条指令</b>是
 * {@code noPhysics = isSpectator()}（偏移 0-5），而本 tick 的移动
 * （{@code aiStep → travel → move}）发生在那之后。写在 {@code aiStep} 入口，
 * 既盖过那次覆写、又赶在本 tick 的移动与 {@code sendPosition()} 之前。</p>
 *
 * <h2>3. 为什么不用 {@code @Redirect} / {@code @ModifyExpressionValue} 改
 * {@code isSpectator()} 的读取</h2>
 *
 * <p>「让创造玩家被当成旁观者」这件事，别的模组的同类功能通常就是靠在
 * {@code Player.tick} / {@code Player.aiStep} / {@code Player.updatePlayerPose} /
 * {@code LevelRenderer.renderLevel} 里 {@code @Redirect} 掉 {@code isSpectator()}
 * 的读取来实现的。{@code @Redirect} 同一条指令只能有一个接管者，
 * 我们再打同样的点就会和它们抢同一条指令。</p>
 *
 * <p>本类刻意<b>不碰那些点</b>：只在一个原本没人注入的地方（{@code LocalPlayer.aiStep}
 * 的 HEAD）写 {@code Entity.noPhysics} 这个<b>字段</b>。字段写入是可以幂等叠加的
 * （两边都只会写 true），所以同时装着同类功能也不会冲突、不会重复生效。
 * 完整取舍见 {@link CreativeNoBlockCollision} 类注释第 5 节。</p>
 *
 * <h2>4. 回调签名</h2>
 *
 * <p>靶方法 {@code aiStep()} 是 {@code public void}、实例方法，所以回调是普通实例方法、
 * 参数表加一个 {@link CallbackInfo}（本工程硬约束：非 void 才用
 * {@code CallbackInfoReturnable}）。</p>
 *
 * <h2>5. 关闭开关时的等价性</h2>
 *
 * <p>开关关着时 {@link CreativeNoBlockCollision#tickLocalPlayer(LocalPlayer)}
 * <b>第一行就 return</b>：不写字段、不调任何原版方法，{@code Player.tick()}
 * 刚写进去的原版 {@code noPhysics} 原样生效，与原版逐字一致。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class CreativeNoBlockCollisionMixin
{
    /**
     * 每 tick 的本地无碰撞维护。
     *
     * <p>方法体只有一行转调：判定、边界、{@code FeatureGuard} 守卫、日志全部在
     * {@link CreativeNoBlockCollision} 里（{@code mixin} 包只放带 {@code @Mixin} 的类）。</p>
     */
    @Inject(method = "aiStep()V", at = @At("HEAD"))
    private void xtweak$creativeNoBlockCollision(CallbackInfo ci)
    {
        CreativeNoBlockCollision.tickLocalPlayer((LocalPlayer) (Object) this);
    }
}
