package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 禁用粘液块减速（{@code stepOn} 那一半）+ 禁用粘液块弹跳（子开关 {@code moveRuleNoSlimeBounce}）
 * —— 该规则的 {@code slimeBlockSlowDownDisabled} 并拆开弹跳。
 *
 * <h2>目标类型</h2>
 *
 * <p>{@code javap -p} 核对 1.21.11 官方映射 jar：
 * {@code public class net.minecraft.world.level.block.SlimeBlock extends HalfTransparentBlock}
 * —— <b>是 class</b>（不是 interface）。</p>
 *
 * <h2>本实现覆盖了哪几处（逐条）</h2>
 *
 * <p>「禁用粘液块减速」这一类行为分散在几个注入点，注册在 {@code xtweak-common.mixins.json}
 * 的 {@code client} 数组里：</p>
 * <ol>
 *   <li>{@code @Mixin(Block.class)} 上的三个 {@code @ModifyReturnValue}：
 *       {@code getSlipperiness} / {@code getVelocityMultiplier} /
 *       {@code getJumpVelocityMultiplier}，命中 {@code instanceof SlimeBlock} 时返回
 *       {@code Blocks.TNT} 的对应值（= 0.6f / 1.0f / 1.0f）；</li>
 * </ol>
 *
 * <p>本实现判定「该不该拦」的方式是
 * 开关 + 在每个方法自己的回调里用 {@code instanceof LocalPlayer} 收窄：
 * {@code Block.getSlipperiness()} 这一层<b>拿不到 Entity 参数</b>，
 * 所以不能只看实体；而 {@code stepOn} / {@code updateEntityMovementAfterFallOn}
 * 都能拿到 {@code entity}，就在回调里直接判本地玩家，更精确、也不依赖线程模型。</p>
 *
 * <h2>1.21.11 逐字节核对（javap -p -c）</h2>
 *
 * <pre>
 * // SlimeBlock#stepOn(Level, BlockPos, BlockState, Entity)  —— 偏移 0
 * double d = Math.abs(entity.getDeltaMovement().y);                // 0..11
 * if (d &lt; 0.1 &amp;&amp; !entity.isSteppingCarefully()) {             // 13..27  &lt;-- 本实现改这个谓词
 *     double e = 0.4 + d * 0.2;                                     // 30..40
 *     entity.setDeltaMovement(entity.getDeltaMovement().multiply(e, 1.0, e));   // 42..57
 * }
 * super.stepOn(level, pos, state, entity);                          // 60..66  &lt;-- HalfTransparentBlock → Block
 *
 * // Block#stepOn(Level, BlockPos, BlockState, Entity)  —— 全方法只有一条指令
 * 0: return
 *
 * // SlimeBlock#fallOn(Level, BlockState, BlockPos, Entity, double)
 * if (!entity.isSuppressingBounce()) {                              // 0..5   &lt;-- 本实现改这个谓词
 *     entity.causeFallDamage(d, 0.0F, level.damageSources().fall()); // 8..23
 * }
 * return;
 *
 * // SlimeBlock#updateEntityMovementAfterFallOn(BlockGetter, Entity)
 * if (entity.isSuppressingBounce()) {                               // 0..4   &lt;-- 本实现改这个谓词
 *     super.updateEntityMovementAfterFallOn(blockGetter, entity);    // 7..13
 * } else {
 *     this.bounceUp(entity);                                        // 16..18
 * }
 * return;
 *
 * // SlimeBlock#bounceUp(Entity) —— private，全类只有上面那 1 处调用点
 * if (delta.y &lt; 0) { d = entity instanceof LivingEntity ? 1.0 : 0.8;
 *                     entity.setDeltaMovement(delta.x, -delta.y * d, delta.z); }
 *
 * // Block#updateEntityMovementAfterFallOn(BlockGetter, Entity)  —— 就是 super 分支的实体
 * entity.setDeltaMovement(entity.getDeltaMovement().multiply(1.0, 0.0, 1.0));
 * </pre>
 *
 * <p><b>关键结论 1（这一版修正的 bug）</b>：
 * {@code isSuppressingBounce()} 为 true 时走的是 {@code super} 分支，
 * 它会执行 {@code Block#updateEntityMovementAfterFallOn} 的
 * {@code setDeltaMovement(delta.multiply(1, 0, 1))}，也就是<b>把竖直速度清零</b>。
 * 所以「禁用弹跳」<u>不等于</u>「把 {@code bounceUp} 取消掉就完事」——
 * 直接在 {@code bounceUp} 的 HEAD 上 {@code cancel} 会让 {@code updateEntityMovementAfterFallOn}
 * 提前返回，<b>竖直速度保持原来的负值没人清零</b>，与原版潜行分支并不等价
 * （落地后 {@code onGround()==true} 但 {@code deltaMovement.y} 仍是下落速度）。
 * 上一版就是这么写的（而且它的注释与语言文件还声称「竖直速度归零照常」），
 * 现在已经改成在 {@code updateEntityMovementAfterFallOn} 的 HEAD 上取消，
 * <b>并显式补上 {@code super} 分支那一句清零</b>，逐语义对应。</p>
 *
 * <p><b>关键结论 2（为什么本实现不碰 {@code fallOn}）</b>：
 * 上一版的理由是「跳过 {@code causeFallDamage} 会让 {@code fallDistance} 不被清零」——
 * 这是<b>错的</b>。javap 核对 {@code Entity#checkFallDamage(double,boolean,BlockState,BlockPos)}：</p>
 * <pre>
 * if (!isInWater() &amp;&amp; d &lt; 0) fallDistance -= d;                  // 0..24
 * if (onGround) {                                                  // 25..26
 *     if (fallDistance &gt; 0) {                                     // 29..35
 *         state.getBlock().fallOn(level, state, pos, this, fallDistance);   // 38..56
 *         level.gameEvent(HIT_GROUND, ...);                        // 59..95
 *     }
 *     this.resetFallDistance();                                    // 98..99  &lt;-- 无条件执行
 * }
 * </pre>
 * <p>{@code resetFallDistance()} 在 {@code fallOn} 之后<b>无条件</b>执行，
 * 与 {@code fallOn} 里做了什么完全无关 —— 所以拦不拦 {@code SlimeBlock#fallOn}，
 * {@code fallDistance} 都会被清零。再加上那条被跳过的调用本身的伤害倍率是
 * <b>常量 0.0F</b>（{@code causeFallDamage(d, 0.0F, ...)} →
 * {@code calculateFallDamage} = {@code Mth.ceil((d - 3 - jumpBoost) * 0.0F)} = 0
 * → {@code if (i > 0)} 不成立 → 不 {@code hurt}），
 * 所以拦不拦 {@code fallOn} 在 1.21.11 里<b>没有任何可观测差别</b>
 * （既不减伤、也不影响 fallDistance，最多少一次
 * {@code propagateFallToPassengers} 的 0 倍传播）。
 * 本实现<b>刻意不加这一处注入</b>：零行为收益、多一个注入点。
 * 这是本实现唯一的「刻意不做」，不是遗漏。</p>
 *
 * <p><b>关键结论 3（顺带纠正一个常见误解）</b>：
 * 「蜂蜜块落地不受伤」是记错了 —— javap 核对 {@code HoneyBlock#fallOn} 是
 * {@code causeFallDamage(d, 0.2F, fall)}（<b>20% 伤害</b>）+ 下滑音效 + 54 号实体事件；
 * 真正「落地伤害为 0」的是<b>粘液块</b>（{@code 0.0F}）。两者本实现都不碰。</p>
 *
 * <h2>另外两条对粘液块是空操作（本实现不实现）</h2>
 *
 * <p>javap 核对 {@code Blocks.<clinit>} 与 {@code BlockBehaviour$Properties#&lt;init&gt;}：</p>
 * <ul>
 *   <li>{@code slime_block} 只写了 {@code friction(0.8f)}，<b>没有</b> {@code speedFactor} /
 *       {@code jumpFactor}；{@code BlockBehaviour$Properties} 的默认值是
 *       {@code friction 0.6f / speedFactor 1.0f / jumpFactor 1.0f}；</li>
 * </ul>
 *
 * <h2>纯客户端 / 与服务端的关系</h2>
 *
 * <p>{@code stepOn} 与 {@code updateEntityMovementAfterFallOn} 在客户端、集成服务端、
 * 专用服务端都会被调用。这里显式守卫 {@code instanceof LocalPlayer}，所以：</p>
 * <ul>
 *   <li>专用服务端：本 mixin 根本没注册（{@code xtweak-common.mixins.json} 的 {@code client} 数组）；</li>
 *   <li>集成服务端：服务端玩家是 {@code ServerPlayer}，不是 {@code LocalPlayer}，不受影响
 *       —— 服务端物理仍照原版算，只有本机客户端的预测变了，这是<b>刻意的</b>
 *       （玩家位置是客户端权威，纯客户端 mod 只能改自己的预测）；</li>
 *   <li>别的玩家（{@code RemotePlayer}）与生物都不受影响。</li>
 * </ul>
 *
 * <h2>与同类功能共存的论证</h2>
 *
 * <p>本 mixin 全部使用 {@code @Inject}（回调类注入器），而不是
 * {@code @ModifyReturnValue} / {@code @ModifyExpressionValue}（重定向族）。
 * 重定向族在同一个指令上叠加会产生 {@code Redirect conflict}，
 * 而回调类注入器可以任意叠加：</p>
 */
@Mixin(SlimeBlock.class)
public abstract class MoveRuleSlimeMixin
{
    /**
     * 粘液块不再对本机玩家做 {@code stepOn} 里的水平减速。
     *
     * <p>等价性：把 {@code isSteppingCarefully()} 钉成 {@code true}，
     * 于是 {@code if (d &lt; 0.1 &amp;&amp; !isSteppingCarefully())} 整块被跳过，随后仍然调
     * {@code super.stepOn(...)}。javap 实测 {@code HalfTransparentBlock} 没有覆写 {@code stepOn}，
     * 而 {@code Block#stepOn} 的整个方法体只有一条 {@code return}（空实现），
     * 所以「在 HEAD 取消」与「让谓词恒为 true」在原版环境下<b>完全等价</b>。</p>
     *
     * <p>唯一的差别（写在这里而不是藏着）：如果<b>第三方 mod</b>往 {@code Block.stepOn} 里注入了东西，
     * 另一条思路会照常调用它（谓词只跳过了减速块），本实现会一起跳过。1.21.11 原版 {@code Block.stepOn}
     * 是空的，所以原版环境下没有差别。</p>
     *
     * <p>HEAD 注入点唯一（{@code stepOn} 只有 1 个方法头），不需要 ordinal。
     * 完整参数表 {@code (Level, BlockPos, BlockState, Entity)} + {@code CallbackInfo}。</p>
     */
    @Inject(method = "stepOn", at = @At("HEAD"), cancellable = true)
    private void xtweak$moveRuleNoSlimeStepSlowdown(Level level, BlockPos pos, BlockState state, Entity entity,
                                                CallbackInfo ci)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_SLIME_SLOWDOWN.getBooleanValue() == false)
        {
            return;
        }

        if (MovementRuleOverrides.isLocalPlayer(entity))
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoSlimeStepOn",
                    "X-Tweak: 禁用粘液块减速已生效 —— stepOn 里的水平减速对本机玩家被取消");
            ci.cancel();
        }
    }

    /**
     * 粘液块不再把本机玩家弹起来（子开关 {@code moveRuleNoSlimeBounce}）。
     *
     * <p>拦截点选在 {@code updateEntityMovementAfterFallOn} 的 HEAD，而不是 {@code bounceUp} 的 HEAD
     * —— 因为要复现的是 {@code isSuppressingBounce()} 这个<b>分支条件</b>为 true 时的完整效果，
     * 被跳过的不只是 {@code bounceUp}，还包括「走了 {@code else} 分支」这件事本身。
     * 对应的完整动作是：</p>
     * <pre>
     * entity.setDeltaMovement(entity.getDeltaMovement().multiply(1.0, 0.0, 1.0));   // = super 分支
     * // 且不调用 bounceUp
     * </pre>
     * <p>清零这一句由 {@link MovementRuleOverrides#applySuppressedBounce(Entity)} 重现
     * （逐字节镜像 {@code Block#updateEntityMovementAfterFallOn}），然后 {@code ci.cancel()}。</p>
     *
     * <p>{@code updateEntityMovementAfterFallOn} 在 {@code SlimeBlock} 里是自己的方法
     * （javap 实测 javap -p 里 {@code public void updateEntityMovementAfterFallOn(BlockGetter, Entity)}），
     * HEAD 注入点唯一，不需要 ordinal。</p>
     */
    @Inject(method = "updateEntityMovementAfterFallOn", at = @At("HEAD"), cancellable = true)
    private void xtweak$moveRuleNoSlimeBounce(BlockGetter level, Entity entity, CallbackInfo ci)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_SLIME_SLOWDOWN.getBooleanValue() == false
                || PersonalConfig.MoveRuleSlime.BOUNCE.getBooleanValue() == false)
        {
            return;
        }

        if (MovementRuleOverrides.isLocalPlayer(entity))
        {
            MovementRuleOverrides.applySuppressedBounce(entity);
            ci.cancel();
        }
    }
}
