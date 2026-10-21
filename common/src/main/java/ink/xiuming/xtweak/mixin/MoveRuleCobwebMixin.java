package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 禁用蛛网减速 —— 该规则的 {@code cobwebSlowDownDisabled}。
 *
 * <h2>目标类型</h2>
 *
 * <p>{@code javap -p} 核对 1.21.11 官方映射 jar：
 * {@code public class net.minecraft.world.level.block.WebBlock extends Block}
 * —— <b>是 class</b>。</p>
 *
 * <h2>另一条实现思路（用于对照，本工程不采用）</h2>
 *
 * <p>那条思路是在 {@code entityInside} 里对那次「减速调用」做重定向：</p>
 * <pre>
 * &#64;WrapOperation(
 *     method = "entityInside",
 *     at = &#64;At(value = "INVOKE",
 *               target = "Lnet/minecraft/world/entity/Entity;makeStuckInBlock(...)V")
 * )
 * private void slowDownDisabled(Entity entity, BlockState state, Vec3 multiplier, Operation&lt;Void&gt; original) {
 *     if (开关 &amp;&amp; isLocalPlayerSelf(entity)) {
 *         什么都不做;
 *     } else {
 *         original.call(entity, state, multiplier);
 *     }
 * }
 * </pre>
 *
 * <h2>名字翻译与字节码核对</h2>
 *
 * <p>yarn {@code CobwebBlock#onEntityCollision(BlockState, World, BlockPos, Entity, boolean)V}
 * → Mojang {@code WebBlock#entityInside(BlockState, Level, BlockPos, Entity, InsideBlockEffectApplier, boolean)V}
 * （yarn {@code onEntityCollision} 在 {@code AbstractBlock} 上是 intermediary
 * {@code method_9548}，official {@code a}；1.21.11 多了 {@code InsideBlockEffectApplier} 参数）。
 * yarn {@code Entity#slowMovement(BlockState, Vec3d)V} → Mojang
 * {@code Entity#makeStuckInBlock(BlockState, Vec3)V}（intermediary {@code method_5844}）。</p>
 *
 * <p>{@code javap -p -c WebBlock#entityInside} 的完整字节码只有三件事：
 * 造一个 {@code Vec3(0.25, 0.05, 0.25)}（若实体有 WEAVING 效果则换成
 * {@code Vec3(0.5, 0.25, 0.5)}），然后在偏移 {@code 67} 调用
 * {@code Entity.makeStuckInBlock(state, vec)}，最后 {@code return}。
 * <b>这个方法除了这一次调用之外没有任何别的作用</b>。</p>
 *
 * <p>因此「在 HEAD 上取消整个方法」与「把唯一那次 {@code makeStuckInBlock} 换成空操作」
 * 完全等价，而且用的是 {@code @Inject}（回调类注入器）——
 * 不会和别的模组在同一个 {@code invokevirtual} 上的 {@code @WrapOperation} 撞成
 * {@code Redirect conflict}。</p>
 *
 * <h2>【本次修复】用户实测「会拉回」，装同类功能时不会 —— 根因是守卫比错了</h2>
 *
 * <p>旧实现用 {@code MovementRuleOverrides.isLocalPlayer(entity)}（{@code instanceof LocalPlayer}）
 * 当守卫，于是<b>只关掉了客户端那一份</b>：</p>
 *
 * <ul>
 *   <li>客户端：{@code LocalPlayer} → 命中 → 本 tick 的 {@code move()} 不再被压缩；</li>
 *   <li>集成服务端：同一位玩家的 {@code ServerPlayer}（<b>UUID 与本地玩家完全相同</b>）
 *       → {@code instanceof LocalPlayer} 为假 → 服务端照原版把 {@code stuckSpeedMultiplier}
 *       设成 {@code (0.25, 0.05, 0.25)}，并带着这个“已知速度”参与
 *       {@code ServerGamePacketListenerImpl.handleMovePlayer} 的“移动过快 / 移动异常”判定，
 *       于是服务端把玩家<b>拉回</b>（回弹 / 卡一下）。</li>
 * </ul>
 *
 * <p>正确的守卫口径是「先比对象、再比 UUID」：</p>
 * <pre>
 * public static boolean isLocalPlayerSelf(Entity entity) {
 *     LocalPlayer player = 当前本地玩家;
 *     if (player == null) return false;
 *     return entity == player || entity.getUuid().equals(player.getUuid());   // ← 比 UUID！
 * }
 * </pre>
 *
 * <p>结论：<b>两种做法拦的是同一层</b>（都是 {@code WebBlock.entityInside} →
 * {@code Entity.makeStuckInBlock}，与本实现同一个调用；也没有任何服务端专属 mixin）。
 * 真正的差别只有一条：
 * <b>比 UUID 时，集成的“服务端那一份”也会命中，客户端与服务端看到的是同一套物理</b>。
 * 本实现因此改用 {@link MovementRuleOverrides#isLocalPlayerOrIntegratedServerSelf}。</p>
 *
 * <p><b>诚实边界</b>：连<b>专用服务器</b>（服务端没装本模组）时，服务端那一份减速无法关闭，
 * 纯客户端做不到完全不被拉回 —— 这是纯客户端方案的固有限制。此类情况下本功能等价于
 * 「客户端预测不减速」，实际手感取决于服务端容差；如果服务端判定严苛，请在该服务器上
 * 也安装本模组（或接受偶发回弹）。这里不假装能解决。</p>
 */
@Mixin(WebBlock.class)
public abstract class MoveRuleCobwebMixin
{
    /**
     * 取消 {@code WebBlock#entityInside} 里的 {@code Entity#makeStuckInBlock} 减速。
     *
     * <p>HEAD 注入点唯一，不需要 ordinal。参数表按目标方法<b>完整</b>声明
     * （1.21.11 的 6 个参数 + {@code CallbackInfo}），避免签名不匹配。
     * {@code javap -p} 核对 {@code InsideBlockEffectApplier} 是
     * {@code public interface net.minecraft.world.entity.InsideBlockEffectApplier}
     * —— 这里只作为参数类型使用，不影响本 mixin 自身必须是 class。</p>
     *
     * <p>守卫用 {@code isLocalPlayerOrIntegratedServerSelf}：对象或 UUID 命中本地玩家即取消，
     * 这样集成服务器里 {@code ServerPlayer} 那一份也一起被取消。</p>
     */
    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void xtweak$moveRuleNoCobwebSlowdown(BlockState state, Level level, BlockPos pos, Entity entity,
                                             InsideBlockEffectApplier applier, boolean bl, CallbackInfo ci)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_COBWEB_SLOWDOWN.getBooleanValue() == false)
        {
            return;
        }

        if (MovementRuleOverrides.isLocalPlayerOrIntegratedServerSelf(entity))
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoCobwebSlowdown",
                    "禁用蛛网减速已生效 —— WebBlock.entityInside 里的 makeStuckInBlock 对本机玩家被取消"
                            + "（客户端与集成服务端同一 UUID，两边的减速一起取消，因此不会被服务端拉回）");
            ci.cancel();
        }
    }
}
