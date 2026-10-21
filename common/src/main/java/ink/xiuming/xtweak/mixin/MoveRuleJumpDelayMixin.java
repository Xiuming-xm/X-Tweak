package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.world.entity.LivingEntity;

/**
 * 跳跃延迟移除（{@code noJumpDelay}）—— 该规则的 {@code jumpDelayDisabled}。
 *
 * <h2>目标类型</h2>
 *
 * <p>{@code javap -p} 核对 1.21.11 官方映射 jar：
 * {@code public abstract class net.minecraft.world.entity.LivingEntity extends Entity}
 * —— <b>是 class</b>。</p>
 *
 * <h2>实现怎么做的</h2>
 *
 * <p>另一种做法是一个 {@code @Shadow private int jumpingCooldown;}，然后在
 * {@code tick} 与 {@code tickMovement} 的 <b>HEAD 与 TAIL</b> 一共 4 处 {@code @Inject}，
 * 把字段清零。本实现只保留一处（理由见下）。</p>
 *
 * <h2>涉及的字段与方法（1.21.11 官方映射）</h2>
 *
 * <ul>
 *   <li>字段 <b>{@code LivingEntity#noJumpDelay I}</b>
 *       （intermediary {@code field_6228}，official {@code cx}）；</li>
 *   <li>{@code LivingEntity#aiStep()V}
 *       （official {@code d_}；javap 实测 {@code public void aiStep();}）。</li>
 * </ul>
 *
 * <h2>为什么本实现只需要 1 个注入点（javap 证据）</h2>
 *
 * <p>{@code javap -p -c LivingEntity} 全类搜索 {@code noJumpDelay}
 * 只命中 <b>一个方法</b>里的 3 处，全部位于 {@code aiStep()}：</p>
 * <pre>
 * // --- aiStep() 开头：每 tick 自减 ---
 *   0: aload_0
 *   1: getfield  noJumpDelay:I
 *   4: ifle      17
 *   7: aload_0
 *   8: dup
 *   9: getfield  noJumpDelay:I
 *  12: iconst_1
 *  13: isub
 *  14: putfield  noJumpDelay:I
 *  // --- aiStep() 里 jumping 分支：只在延迟为 0 时才真的起跳 ---
 * 455: aload_0
 * 456: getfield  noJumpDelay:I
 * 459: ifne      472
 * 462: aload_0
 * 463: invokevirtual jumpFromGround:()V
 * 466: aload_0
 * 467: bipush    10
 * 469: putfield  noJumpDelay:I
 *  // --- 没在按跳跃键时直接清零 ---
 * 475: aload_0
 * 476: iconst_0
 * 477: putfield  noJumpDelay:I
 * </pre>
 *
 * <p>也就是说：只要在 {@code aiStep} 的 HEAD 把它清零，本 tick 里的
 * {@code if (this.noJumpDelay == 0) jumpFromGround();} 就一定成立 ——
 * 等价于「每 tick 都能起跳」。{@code tick} 上的两处注入是多余的
 * （{@code tick} 并不读这个字段），TAIL 那两处同样多余（下一次 HEAD 又会清零）。</p>
 *
 * <h2>与同类功能共存</h2>
 *
 * <p>同一个位置可以放多个 {@code @Inject}，本 mixin 用的正是 {@code @Inject} ——
 * <b>回调类注入器可以任意叠加</b>，
 * 多个 mod 都清零，结果一致，不会出现 {@code Redirect conflict} 之类的启动崩溃。</p>
 *
 * <h2>纯客户端 / 服务端一致性</h2>
 *
 * <p>{@code aiStep} 在服务端与客户端都会执行，所以必须守卫
 * {@code instanceof LocalPlayer}；否则集成服务端上的服务端玩家与生物都会被改。
 * 另外注意：跳跃是客户端预测的（客户端算好位移再发位置包），
 * 服务端的 {@code ServerPlayer} 本来就不通过 {@code aiStep} 决定玩家位置，
 * 因此本功能纯客户端即可生效，也不影响别的玩家。</p>
 */
@Mixin(LivingEntity.class)
public abstract class MoveRuleJumpDelayMixin
{
    /**
     * 原版「起跳后的 10 tick 冷却」字段。
     *
     * <p>{@code javap -p} 原文：{@code private int noJumpDelay;}
     * —— 非 final 的 private 字段，{@code @Shadow} 之后可以读写。</p>
     */
    @Shadow
    private int noJumpDelay;

    /**
     * 每 tick 在 {@code aiStep} 一开始就把跳跃冷却清零。
     *
     * <p>HEAD 注入点唯一，不需要 ordinal。</p>
     */
    @Inject(method = "aiStep", at = @At("HEAD"))
    private void xtweak$moveRuleNoJumpDelay(CallbackInfo ci)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_JUMP_DELAY.getBooleanValue() == false)
        {
            return;
        }

        if (MovementRuleOverrides.isLocalPlayer((LivingEntity) (Object) this))
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoJumpDelay",
                    "X-Tweak: 跳跃延迟移除已生效 —— aiStep 开头把 noJumpDelay 清零");

            this.noJumpDelay = MovementRuleOverrides.clearedJumpDelay();
        }
    }
}
