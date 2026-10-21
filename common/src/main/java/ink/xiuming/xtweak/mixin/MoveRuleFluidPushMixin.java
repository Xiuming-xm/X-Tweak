package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.world.entity.player.Player;

/**
 * 禁用流体推动（水 / 岩浆流推着你走）—— 该规则的 {@code fluidPushDisabled}。
 *
 * <h2>目标类型</h2>
 *
 * <p>{@code javap -p} 核对 1.21.11 官方映射 jar：
 * {@code public abstract class net.minecraft.world.entity.player.Player extends Avatar}
 * —— <b>是 class（抽象类）</b>，所以本 mixin 写成 class 是正确的
 * （⚠️ 若目标是 interface，mixin 自身必须写 interface，否则启动报
 * {@code InvalidMixinException: @Mixin target type mismatch}）。</p>
 *
 * <h2>实现怎么做的</h2>
 *
 * <p>本工程的目标版本是 1.21.11 + Java 21 + Mojang 官方映射。
 * 做法是在 {@code isPushedByFluid} 的返回值上做回调：</p>
 * <pre>
 * &#64;ModifyReturnValue(method = "isPushedByFluid", at = &#64;At("RETURN"))
 * public boolean isPushedByFluid(boolean original) {
 *     Player player = (Player) (Object) this;
 *     return 开关 &amp;&amp; isLocalPlayerSelf(player) ? false : original;
 * }
 * </pre>
 *
 * <h2>涉及的完整签名（1.21.11 官方映射）</h2>
 *
 * <p>javap 实测 {@code Entity#isPushedByFluid()Z}
 * （intermediary {@code method_5675}，official {@code db}）。
 * {@code Player} 覆写了它，javap 实测 {@code Player} 里的实现只有 5 条指令：</p>
 * <pre>
 * public boolean isPushedByFluid();
 *     Code:
 *        0: aload_0
 *        1: getfield  abilities:Lnet/minecraft/world/entity/player/Abilities;
 *        4: getfield  Abilities.flying:Z
 *        7: ifne          14
 *       10: iconst_1
 *       11: goto          15
 *       14: iconst_0
 *       15: ireturn
 * </pre>
 *
 * <p>调用点（javap 实测 {@code isPushedByFluid} 在 {@code Entity} 里被
 * {@code updateFluidHeightAndDoFluidPushing(TagKey, double)} 偏移 85 读进局部变量
 * {@code bl} 决定要不要施加流体推力；而 {@code updateFluidHeightAndDoFluidPushing}
 * 由客户端每 tick 的 {@code Entity#baseTick} → {@code updateInWaterStateAndDoFluidPushing()}
 * 调用，所以<b>纯客户端拦掉它对本地玩家是有效的</b>）。</p>
 *
 * <h2>为什么用 HEAD 而不是 RETURN</h2>
 *
 * <p>本方法的返回值只有 {@code !abilities.flying} 一种语义，HEAD 直接
 * {@code setReturnValue(false)} 与「在 RETURN 上把 true 改成 false」等价，但注入点更简单、
 * 且不依赖别家对 RETURN 的插入顺序。{@code @Inject} 是回调类注入器，
 * 与同一方法上的 {@code @ModifyReturnValue} <b>可以叠加</b>（两边结果都是 false，无冲突）。</p>
 *
 * <h2>纯客户端</h2>
 *
 * <p>目标 {@code Player} 同时是 {@code ServerPlayer} 的父类，因此这里必须显式守卫
 * {@code instanceof LocalPlayer}：集成服务端（单机）里的服务端玩家不会被误伤，
 * 别的玩家（{@code RemotePlayer}）也不会。专用服务端根本不加载本 mixin
 * （登记在 {@code xtweak-common.mixins.json} 的 {@code client} 数组里）。</p>
 */
@Mixin(Player.class)
public abstract class MoveRuleFluidPushMixin
{
    /**
     * 本机玩家不再被流体推着走。
     *
     * <p>HEAD 注入点永远唯一，不需要 ordinal；
     * 本方法在 {@code javap -c} 里只有一个 {@code ireturn}（偏移 15）。</p>
     */
    @Inject(method = "isPushedByFluid", at = @At("HEAD"), cancellable = true)
    private void xtweak$moveRuleNoFluidPush(CallbackInfoReturnable<Boolean> cir)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_FLUID_PUSH.getBooleanValue() == false)
        {
            return;
        }

        Player self = (Player) (Object) this;

        if (MovementRuleOverrides.isLocalPlayer(self))
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoFluidPush",
                    "X-Tweak: 禁用流体推动已生效 —— isPushedByFluid() 对本机玩家按 false 处理");
            cir.setReturnValue(false);
        }
    }
}
