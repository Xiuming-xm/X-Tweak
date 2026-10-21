package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * 禁用潜行减速 —— 该规则的 {@code sneakingSlowDownDisabled}。
 *
 * <h2>目标类型</h2>
 *
 * <p>{@code javap -p} 核对 1.21.11 官方映射 jar：
 * {@code public class net.minecraft.client.player.LocalPlayer} —— <b>是 class</b>。</p>
 *
 * <h2>实现怎么做的</h2>
 *
 * <p>本工程的目标版本是 1.21.11 + Java 21 + Mojang 官方映射。</p>
 * <p>另一条实现思路是在 {@code shouldSlowDown} 上做重定向：</p>
 * <pre>
 * &#64;ModifyExpressionValue(
 *     method = "shouldSlowDown",
 *     at = &#64;At(value = "INVOKE",
 *               target = "&hellip;;isInSneakingPose()Z")
 * )
 * private boolean shouldSlowDown(boolean original) {
 *     LocalPlayer player = (LocalPlayer) (Object) this;
 *     return 开关 &amp;&amp; isLocalPlayerSelf(player) ? false : original;
 * }
 * </pre>
 *
 * <h2>涉及的三个原版方法（1.21.11 官方映射名）</h2>
 *
 * <ul>
 *   <li>{@code LocalPlayer#isMovingSlowly()Z}
 *       （intermediary {@code method_20303}，official {@code E}）；</li>
 *   <li>{@code Entity#isCrouching()Z}
 *       （intermediary {@code method_18276}，official {@code cz}）。</li>
 * </ul>
 *
 * <h2>注入点核对</h2>
 *
 * <p>{@code javap -p -c LocalPlayer#isMovingSlowly()} 全部字节码：</p>
 * <pre>
 * 0: aload_0
 * 1: invokevirtual isCrouching:()Z              // ← 重定向那一派在这里下手
 * 4: ifne          14
 * 7: aload_0
 * 8: invokevirtual isVisuallyCrawling:()Z
 * 11: ifeq          18
 * 14: iconst_1
 * 15: goto          19
 * 18: iconst_0
 * 19: ireturn
 * </pre>
 *
 * <p>即 {@code isMovingSlowly()} = {@code isCrouching() || isVisuallyCrawling()}。
 * 把 {@code isCrouching()} 那次调用钉成 false，等价于
 * 「{@code isMovingSlowly()} 只剩爬行那一支」。</p>
 *
 * <p>本实现不做重定向（重定向会在同一指令上与别的模组冲突），
 * 改成在同一个方法的 <b>RETURN</b> 上做回调：原值只有在
 * 「原值为 true 且当前没有在爬行」时才说明它是被 {@code isCrouching()} 点亮的，
 * 此时钉成 false 完全等价。<b>RETURN 注入点在此方法里唯一
 * （{@code ireturn} 只有偏移 19 一处），不需要 ordinal。</b></p>
 *
 * <p>副作用说明：{@code isMovingSlowly()} 还有一个调用者
 * {@code LocalPlayer#canStartSprinting()}（javap 实测 {@code isMovingSlowly} 的
 * {@code invokevirtual} 共 2 处：{@code modifyInput} 偏移 43、{@code canStartSprinting} 偏移 53），
 * 所以开启本开关后「潜行时也能起跑」。这也正是「改同一个方法的返回值」必然会有的效果。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class MoveRuleSneakMixin
{
    /**
     * 潜行不再减速；爬行（1.21 的 {@code isVisuallyCrawling}）保持原版减速，与既有口径一致。
     */
    @ModifyReturnValue(method = "isMovingSlowly", at = @At("RETURN"))
    private boolean xtweak$moveRuleNoSneakSlowdown(boolean original)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_SNEAK_SLOWDOWN.getBooleanValue() == false
                || original == false)
        {
            return original;
        }

        LivingEntity self = (LivingEntity) (Object) this;

        if (MovementRuleOverrides.keepCrawlingSlowdownOnly(self) == false)
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoSneakSlowdown",
                    "X-Tweak: 禁用潜行减速已生效 —— isMovingSlowly() 不再被潜行姿态点亮（爬行仍按原版减速）");
            return false;
        }

        return original;
    }
}
