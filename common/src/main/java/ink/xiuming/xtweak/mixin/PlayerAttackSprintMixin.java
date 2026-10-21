package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.feature.AttackCanSprint;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 攻击不打断疾跑 —— 拦下 {@code Player.causeExtraKnockback} 里那一次 {@code setSprinting(false)}。
 *
 * <p>用的是
 * MixinExtras 的 {@code @WrapWithCondition}；X-Tweak 的 common 子项目<b>没有 MixinExtras</b>，
 * 因此换成纯 Mixin 的 {@code @Redirect}：只在开关开启、且参数为 {@code false}、
 * 且<b>攻击前确实在疾跑</b>时跳过原调用，其余情况一律原样转发（等价于关掉后完全回到原版）。</p>
 *
 * <p><b>1.21.11 官方名核对（javap -p -c，jar 见任务书）</b>：</p>
 * <ul>
 *   <li>{@code Player.attack(Entity)V} 里<b>已经不再</b>直接调 {@code setSprinting}；
 *       它在偏移 276 调 {@code causeExtraKnockback(Entity,F,Vec3)V}。</li>
 *   <li>{@code Player} 全类唯一一处 {@code setSprinting(Z)V} 调用在
 *       {@code public void Player.causeExtraKnockback(net.minecraft.world.entity.Entity, float, net.minecraft.world.phys.Vec3)}
 *       的偏移 112-114（{@code aload_0 / iconst_0 / invokevirtual}），参数恒为 {@code false}。</li>
 *   <li>常量池 owner 实测是 {@code Player}（{@code #1985 = Methodref #2.#1984}，
 *       {@code #2} = {@code net/minecraft/world/entity/player/Player}），
 *       即使 {@code setSprinting} 本身声明在 {@code Entity} 上，
 *       {@code @Redirect} 的 target 也必须写 {@code Lnet/minecraft/world/entity/player/Player;setSprinting(Z)V}。</li>
 *   <li>方法都是 public → 会被 remap：{@code causeExtraKnockback} = intermediary {@code method_75122}，
 *       {@code setSprinting} = {@code method_5728}（{@code 1.21.11-mappings.tiny} 交叉验证）。</li>
 *   <li>同方法只被注入一次，全类也只有一个候选调用点 → 满足 mixins.json 的
 *       {@code injectors.defaultRequire = 1}。</li>
 * </ul>
 *
 * <p><b>为什么带 {@code LocalPlayer} 守卫</b>：单人档里同一个 JVM 同时跑集成服务端，
 * 服务端的 {@code ServerPlayer} 也是 {@code Player} 子类。这里只拦本地玩家那一份，
 * 服务端照常执行 {@code setSprinting(false)} —— 由 {@link AttackCanSprint} 补发
 * {@code START_SPRINTING} 把服务端状态纠回来。</p>
 */
@Mixin(Player.class)
public abstract class PlayerAttackSprintMixin
{
    /**
     * 替换 {@code Player.setSprinting(false)} 这一次调用。
     *
     * <p>handler 签名 = 目标实例（{@code Player}。因为被重定向的调用是 {@code this.setSprinting(...)}，
     * 这里按 X-Tweak 现有 {@code CrosshairCenterMixin}/{@code BoatFreeViewMixin} 的写法显式接收实例）
     * + 目标方法参数（{@code boolean}）。返回 void 直接“原地返回”即代表不执行原调用。</p>
     */
    @Redirect(
            method = "causeExtraKnockback(Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/Vec3;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Player;setSprinting(Z)V")
    )
    private void xtweak$keepSprintingOnAttack(Player instance, boolean sprinting)
    {
        if (instance instanceof LocalPlayer localPlayer && AttackCanSprint.shouldKeepSprinting(localPlayer, sprinting))
        {
            // 不转发给 setSprinting(false) → 本地疾跑状态与冲刺速度修饰符都保住；
            // 同时补发 START_SPRINTING，防止服务端一直以为我们没疾跑
            AttackCanSprint.resendStartSprinting(localPlayer);
            return;
        }

        instance.setSprinting(sprinting);
    }
}
