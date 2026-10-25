package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.client.player.LocalPlayer;

/**
 * 禁用使用物品减速（吃东西 / 拉弓 / 格挡时移动变慢）—— 该规则的
 * {@code usingItemSlowDownDisabled}。
 *
 * <h2>目标类型</h2>
 *
 * <p>{@code javap -p} 核对 1.21.11 官方映射 jar：
 * {@code public class net.minecraft.client.player.LocalPlayer extends AbstractClientPlayer}
 * —— <b>是 class，不是 interface</b>，所以本 mixin 可以（也必须）写成 class。</p>
 *
 * <h2>实现怎么做的</h2>
 *
 * <p>本工程的目标版本是 1.21.11 + Java 21 + Mojang 官方映射。</p>
 *
 * <p>另一条实现思路是在 {@code applyMovementSpeedFactors} 上做重定向：</p>
 * <pre>
 * &#64;ModifyExpressionValue(method = "applyMovementSpeedFactors",
 *     at = &#64;At(value = "INVOKE", target = "&hellip;LocalPlayer;isUsingItem()Z"))
 * private boolean usingItemNoSlowDown(boolean original) { &hellip; return &hellip;? false : original; }
 *
 * &#64;ModifyReturnValue(method = "shouldStopSprinting", at = &#64;At("RETURN"))
 * private boolean shouldStopSprinting(boolean original) {
 *     return (开关 &amp;&amp; player.isSprinting() &amp;&amp; player.isUsingItem()) ? false : original;
 * }
 * </pre>
 *
 * <h2>涉及的三个原版方法（1.21.11 官方映射名）</h2>
 *
 * <ul>
 *   <li>{@code LocalPlayer#modifyInput(Vec2)Vec2}
 *       （intermediary {@code method_67270}）—— 输入加速的入口；</li>
 *   <li>{@code LocalPlayer#shouldStopRunSprinting()Z}
 *       （intermediary {@code method_65949}）—— 该不该停下疾跑；</li>
 *   <li>{@code LivingEntity#isUsingItem()Z}
 *       （{@code LocalPlayer} 覆写成读 {@code startedUsingItem} 字段）。</li>
 * </ul>
 *
 * <h2>本实现为什么换注入点（关键：与同类功能共存）</h2>
 *
 * <p>{@code @ModifyExpressionValue} / {@code @WrapOperation} 都是
 * <b>重定向类注入器</b>，而且是<b>无条件应用</b>的（开关只在回调体里判断），
 * 所以只要本实现也在 {@code modifyInput} 里的那一句 {@code isUsingItem()} 上放
 * {@code @Redirect}，装了同类功能 就会 {@code Redirect conflict} 启动即崩。</p>
 *
 * <p>改成一个「整个返回值就是一个语义单元」的<b>窄方法</b>：
 * {@code javap -p -c} 核对 {@code LocalPlayer#itemUseSpeedMultiplier()F}
 * （private，official {@code U}）全部字节码只有 5 条有效指令：</p>
 * <pre>
 * 0: aload_0
 * 1: getfield  useItem:Lnet/minecraft/world/item/ItemStack;
 * 4: getstatic DataComponents.USE_EFFECTS;
 * 7: getstatic UseEffects.DEFAULT;
 * 10: invokevirtual ItemStack.getOrDefault(...);
 * 13: checkcast  UseEffects
 * 16: invokevirtual UseEffects.speedMultiplier:()F
 * 19: freturn
 * </pre>
 *
 * <p>并且全类里<b>只有一处</b>调用它（{@code javap -c} 里 {@code itemUseSpeedMultiplier}
 * 的 {@code invokevirtual} 出现次数 = 1，位于 {@code modifyInput} 偏移 35）：</p>
 * <pre>
 * 19: aload_0
 * 20: invokevirtual isUsingItem:()Z        // ← 重定向那一派在这里下手
 * 23: ifeq          42
 * 26: aload_0
 * 27: invokevirtual isPassenger:()Z
 * 30: ifne          42
 * 33: aload_2
 * 34: aload_0
 * 35: invokevirtual itemUseSpeedMultiplier:()F   // ← 本 mixin 在这里兜底
 * 38: invokevirtual Vec2.scale:(F)Lnet/minecraft/world/phys/Vec2;
 * 41: astore_2
 * </pre>
 *
 * <p>把它的返回值钉成 {@code 1.0F}，等价于「让 {@code isUsingItem()} 返回 false，
 * 于是整个 if 块被跳过」（{@code isPassenger()} 那一支也只是跳过，
 * 跳过的默认乘数同样是 1.0）。效果相同，而且：</p>
 * <ul>
 *   
 *   <li>{@code itemUseSpeedMultiplier} 是 private，只有 {@code modifyInput} 一个调用者，
 *       所以不会误伤别的逻辑；</li>
 *   <li>本 mixin 目标是客户端专属类 {@code LocalPlayer}，且登记在
 *       {@code xtweak-common.mixins.json} 的 {@code client} 数组里，
 *       专用服务端不会加载它。</li>
 * </ul>
 *
 * <h2>【本次修复】为什么「先使用物品、再开始移动」照样减速</h2>
 *
 * <p>用户实测：<b>先跑起来再右键使用 → 不减速（正常）；先右键使用再开始移动 → 减速照旧。</b>
 * 这个「顺序相关」的现象正好能定位到 {@code itemUseSpeedMultiplier} <b>之外</b>的第二个减速点。</p>
 *
 * <p>javap 逐字节核对 1.21.11 的 {@code LocalPlayer.aiStep()} 疾跑判定（偏移 340-484）：</p>
 * <pre>
 * 340: if (shiftDown || (isSlowDueToUsingItem() &amp;&amp; !isPassenger()) || input.keyPresses.backward())
 * 371:     this.sprintTriggerTime = 0;                       // ← 双重敲 W 也起不了跑
 * 376: if (canStartSprinting()) { &hellip; setSprinting(true) / sprintTriggerTime = sprintWindow &hellip; }
 * 443: if (isSprinting()) { &hellip; if (shouldStopRunSprinting()) setSprinting(false); &hellip; }
 * </pre>
 * <p>而 {@code canStartSprinting()}（偏移 0-71）里有一条硬门槛：</p>
 * <pre>
 * 31: aload_0
 * 32: invokevirtual isSlowDueToUsingItem:()Z
 * 35: ifne          70        // ← 为真则整条 canStartSprinting() 直接返回 false
 * </pre>
 * <p>{@code isSlowDueToUsingItem()}（方法体偏移 0-34）就是：</p>
 * <pre>
 * return this.isUsingItem() &amp;&amp; !this.useItem.getOrDefault(DataComponents.USE_EFFECTS, UseEffects.DEFAULT).canSprint();
 * </pre>
 *
 * <p><b>于是顺序差别就解释通了</b>：</p>
 * <ul>
 *   <li><b>先使用 → 后移动</b>：{@code isSprinting()} 还是 false，每 tick 都要过
 *       {@code canStartSprinting()}；而它被 {@code isSlowDueToUsingItem()} 挡住 →
 *       <b>永远起不了跑</b>（只能走路），玩家感受到的就是「减速照旧」。
 *       注意这一步和 {@code itemUseSpeedMultiplier} 无关，所以只钉那个乘数是治不好的。</li>
 *   <li><b>先移动 → 后使用</b>：疾跑<b>已经</b>在跑；而 1.21.11 的
 *       {@code shouldStopRunSprinting()}（偏移 0-43）<b>根本不看 {@code isUsingItem()}</b>
 *       （只看 {@code isSprintingPossible} / {@code hasForwardImpulse} / 碰撞），
 *       所以疾跑不会被打断 → 全速，看起来「正常」。</li>
 * </ul>
 *
 * <p><b>修法</b>：补一处与 {@code itemUseSpeedMultiplier} 一致的窄方法注入 ——
 * 把 {@code isSlowDueToUsingItem()} 的返回值钉成 {@code false}。
 * 它的全部调用点只有 2 处（javap 计数：{@code aiStep} 偏移 345、{@code canStartSprinting} 偏移 32），
 * 都是「使用物品时该不该限制疾跑」这一个语义，钉掉它正好等价于
 * 「使用物品不算减速」，并且顺带修好 1.21.11 里双重敲 W 起跑被
 * {@code sprintTriggerTime = 0} 抹掉的问题。</p>
 *
 * <p><b>为什么删掉原来那处 {@code shouldStopRunSprinting} 的 HEAD 注入</b>：
 * 那处 {@code @ModifyReturnValue(method = "shouldStopSprinting")} 是为
 * MC&nbsp;&le;&nbsp;1.21.4 写的 —— 那时这个方法体里<b>确实</b>有
 * {@code isUsingItem()} 判定。1.21.11 语义变了（见上），再无条件把返回值钉成 false
 * 会连「松开 W / 撞墙就该停跑」一起抹掉（吃东西时松开前进键还会保持疾跑状态），
 * 属于负优化。上面的 {@code isSlowDueToUsingItem} 已经完整覆盖了本功能的意图，
 * 所以这里删掉它，让原版 {@code shouldStopRunSprinting} 保持不动。</p>
 *
 * <p>关闭开关时：{@code itemUseSpeedMultiplier} / {@code isSlowDueToUsingItem} 都原样返回
 * —— 行为逐字节等价于原版。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class MoveRuleUsingItemMixin
{
    /**
     * 使用物品时的移动速度乘数（原版默认来自
     * {@code useItem} 的 {@code DataComponents.USE_EFFECTS} 组件的
     * {@code UseEffects#speedMultiplier()}，吃东西通常是 0.2）。
     *
     * <p>本注入点（RETURN）在 {@code javap -c} 里唯一，不需要 ordinal。</p>
     */
    @ModifyReturnValue(method = "itemUseSpeedMultiplier", at = @At("RETURN"))
    private float xtweak$moveRuleNoUsingItemSlowdown(float original)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_USING_ITEM_SLOWDOWN.getBooleanValue())
        {
            // 只在「原版真的要减速」时记一条：这样日志既证明注入点命中，
            // 又顺便记下原版乘数（吃东西通常是 0.2）——出问题时一眼能看出卡在哪。
            if (original != 1.0F)
            {
                MovementRuleOverrides.logFirstApply("moveRuleNoUsingItemSlowdown",
                        "禁用使用物品减速已生效 —— 已把原版移动乘数 " + original + " 改成 1.0");
            }

            return 1.0F;
        }

        return original;
    }

    /**
     * 「因为正在使用物品所以算减速」这一条判定 —— 钉成 false。
     *
     * <p>{@code javap -p} 核对：{@code private boolean isSlowDueToUsingItem();}
     * —— private 也能注入；{@code javap -c} 里 {@code ireturn} 只有偏移 34 一处，
     * 所以 RETURN 注入点唯一，不需要 ordinal。</p>
     *
     * <p>这是「先使用物品、再开始移动」那条路径漏掉的那一环：它被
     * {@code canStartSprinting()}（偏移 32）与 {@code aiStep}（偏移 345）
     * 共 2 处使用，钉掉之后「使用物品时也能起步疾跑 / 双重敲 W 起跑」。</p>
     */
    @ModifyReturnValue(method = "isSlowDueToUsingItem", at = @At("RETURN"))
    private boolean xtweak$moveRuleNoUsingItemSprintLock(boolean original)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_USING_ITEM_SLOWDOWN.getBooleanValue() && original)
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoUsingItemSlowdownSprint",
                    "禁用使用物品减速已生效 —— 使用物品不再算「减速」，因此可以正常起步疾跑"
                            + "（修复“先使用物品再移动”时减速照旧的问题）");
            return false;
        }

        return original;
    }
}
