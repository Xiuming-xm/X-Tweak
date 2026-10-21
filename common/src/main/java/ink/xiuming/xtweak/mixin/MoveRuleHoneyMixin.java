package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.HoneyBlock;

/**
 * 禁用蜂蜜块的「黏着 / 沿墙下滑」效果 —— 开关 {@code moveRuleNoHoneyStick}
 * （父开关 {@code moveRuleNoHoneySlowdown} 下的子设置）。
 *
 * <h2>目标类型</h2>
 *
 * <p>{@code javap -p} 核对 1.21.11 官方映射 jar：
 * {@code public class net.minecraft.world.level.block.HoneyBlock extends HalfTransparentBlock}
 * —— <b>是 class</b>（不是 interface）。</p>
 *
 * <h2>先说清楚：这一项是「只做方块系数」那条路 <u>没</u>覆盖的</h2>
 *
 * <p>只做方块系数的那条路只有一个 mixin，它 {@code @Mixin(Block.class)}，里面只有三个
 * {@code @ModifyReturnValue}：{@code getSlipperiness} / {@code getVelocityMultiplier} /
 * {@code getJumpVelocityMultiplier}。也就是说它对蜂蜜块只做了「三个方块系数」，
 * <b>完全没有碰 {@code HoneyBlock} 这个类</b>，下滑/黏着一个字都没改。
 * 那三条在本实现里的对应实现是：</p>
 * <ul>
 *   <li>{@code getVelocityMultiplier}（= {@code Block#getSpeedFactor}，蜂蜜块 0.4f）
 *       与 {@code getJumpVelocityMultiplier}（= {@code Block#getJumpFactor}，蜂蜜块 0.5f）
 *       → {@link MoveRuleBlockFactorMixin} + {@link MovementRuleOverrides#overrideSpeedFactor}
 *       / {@link MovementRuleOverrides#overrideJumpFactor}；</li>
 * </ul>
 *
 * <p><b>本 mixin 是补上「方块系数覆盖不到的那一半」</b>（默认关，任务要求的子设置）。
 * 它的语义按下面这段原版代码精确定义。</p>
 *
 * <h2>1.21.11 的蜂蜜块黏着逻辑（javap -p -c HoneyBlock 逐字节核对）</h2>
 *
 * <pre>
 * protected void entityInside(BlockState, Level, BlockPos, Entity, InsideBlockEffectApplier, boolean) {
 *     if (this.isSlidingDown(pos, entity)) {          // 偏移 4   &lt;-- 唯一调用点
 *         this.maybeDoSlideAchievement(entity, pos);  // 偏移 14  （只对 ServerPlayer 起作用，客户端是空转）
 *         this.doSlideMovement(entity);               // 偏移 20  &lt;-- 真正的「黏着 / 往下滑」
 *         this.maybeDoSlideEffects(level, entity);    // 偏移 27  （下滑音效 / 粒子）
 *     }
 *     super.entityInside(...);                        // 偏移 40  &lt;-- 照常执行
 * }
 *
 * private boolean isSlidingDown(BlockPos pos, Entity entity) {   // private，全类只有上面 1 处调用
 *     if (entity.onGround()) return false;                        // 站着不算下滑
 *     if (entity.getY() &gt; pos.getY() + 0.9375 - 1.0E-7) return false;
 *     if (getOldDeltaY(entity.getDeltaMovement().y) &gt;= -0.08) return false;
 *     double dx = Math.abs(pos.getX() + 0.5 - entity.getX());
 *     double dz = Math.abs(pos.getZ() + 0.5 - entity.getZ());
 *     double r  = 0.4375 + entity.getBbWidth() / 2.0;
 *     return dx + 1.0E-7 &gt; r || dz + 1.0E-7 &gt; r;
 * }
 *
 * private void doSlideMovement(Entity entity) {
 *     Vec3 v = entity.getDeltaMovement();
 *     if (getOldDeltaY(v.y) &lt; -0.13) { ... entity.setDeltaMovement(v.x * k, getNewDeltaY(-0.05), v.z * k); }
 *     else                            { ... entity.setDeltaMovement(v.x, getNewDeltaY(-0.05), v.z); }
 *     entity.resetFallDistance();                                 // &lt;-- 下滑自带的「摔落距离清零」
 * }
 * </pre>
 *
 * <p>把 {@code isSlidingDown} 的返回值钉成 false，等价于「蜂蜜块侧面不再判定你在沿墙下滑」：
 * 下滑位移、下滑成就、下滑音效/粒子三件事一起被跳过，而 {@code super.entityInside} 照常执行。
 * 这比「在 {@code entityInside} 的 HEAD 直接 cancel」更窄（后者会连 {@code super} 一起吃掉）。</p>
 *
 * <p><b>必须写进 tooltip 的副作用</b>：{@code doSlideMovement} 末尾那句
 * {@code entity.resetFallDistance()} 是原版「贴蜂蜜墙慢慢滑下去不会摔伤」的机制。
 * 关掉下滑之后它<b>也不再执行</b>，所以贴蜂蜜墙下坠会像贴着普通墙下坠一样累计
 * {@code fallDistance}，落地时按正常摔落结算。这是「禁用黏着」的应有之义
 * （不再下滑 = 普通下落），不是 bug，但一定要在 tooltip 里讲清楚。</p>
 *
 * <p>另外顺带纠正一个容易记错的点：<b>蜂蜜块落地是会受伤的</b>。
 * javap 核对 {@code HoneyBlock#fallOn(Level,BlockState,BlockPos,Entity,double)} 的逻辑是
 * 「放 {@code HONEY_BLOCK_SLIDE} 音效 → 服务端广播 54 号实体事件 →
 * {@code entity.causeFallDamage(fallDistance, 0.2F, damageSources().fall())}」，
 * 也就是按 <b>20%</b> 结算；真正「落地伤害为 0」的是<b>粘液块</b>
 * （{@code SlimeBlock#fallOn} 用的是 {@code 0.0F}）。
 * 本 mixin 不碰 {@code fallOn}，本组功能也不改蜂蜜块的落地伤害。</p>
 *
 * <h2>为什么用 {@code @Inject} 而不是 {@code @ModifyExpressionValue}</h2>
 *
 * <p>本工程 common 子项目没有 MixinExtras；而且为了与同类功能共存，本实现只用回调类注入器。
 * {@code @Inject(method = "isSlidingDown", at = @At("HEAD"), cancellable = true)}
 * 是 HEAD 注入（javap 实测该方法只有 1 个方法头），不依赖指令匹配，也就没有 ordinal 问题。
 * 而且它与「三个方块系数」那一路的目标根本不重叠：那三个 {@code @ModifyReturnValue} 在
 * {@code Block} 类的 {@code getFriction}/{@code getSpeedFactor}/{@code getJumpFactor} 上，
 * 本 mixin 在 {@code HoneyBlock#isSlidingDown} 上 —— 目标类、目标方法两两不同。</p>
 *
 * <h2>纯客户端 / 服务端一致性说明</h2>
 *
 * <p>{@code entityInside} 在客户端、集成服务端、专用服务端都会被调用。
 * 这里显式守卫 {@code entity instanceof LocalPlayer}，所以：</p>
 * <ul>
 *   <li>专用服务端：本 mixin 根本没注册（{@code xtweak-common.mixins.json} 的 {@code client} 数组）；</li>
 *   
 *   <li>别的玩家（{@code RemotePlayer}）与生物都不受影响。</li>
 * </ul>
 */
@Mixin(HoneyBlock.class)
public abstract class MoveRuleHoneyMixin
{
    /**
     * 本机玩家不再被蜂蜜块判定为「沿墙下滑」。
     *
     * <p>开关链：父开关 {@code moveRuleNoHoneySlowdown} 必须打开，
     * 子开关 {@code moveRuleNoHoneyStick} 才可能生效（
     * {@code ConfigBooleanHotkeyedWithSettings} 的子设置只在展开后显示，
     * 但为了语义清晰，这里两个都判）。</p>
     *
     * <p>HEAD 注入点唯一（javap 实测 {@code isSlidingDown} 只有 1 个方法头），不需要 ordinal。
     * 参数表 {@code (BlockPos, Entity)} + {@code CallbackInfoReturnable<Boolean>}，与
     * {@code private boolean isSlidingDown(BlockPos, Entity)} 对应（private 方法也可以注入）。</p>
     */
    @Inject(method = "isSlidingDown", at = @At("HEAD"), cancellable = true)
    private void xtweak$moveRuleNoHoneyStick(BlockPos pos, Entity entity, CallbackInfoReturnable<Boolean> cir)
    {
        if (XTweakConfigs.Features.MOVE_RULE_NO_HONEY_SLOWDOWN.getBooleanValue() == false
                || PersonalConfig.MoveRuleHoney.STICK.getBooleanValue() == false)
        {
            return;
        }

        if (MovementRuleOverrides.isLocalPlayer(entity))
        {
            MovementRuleOverrides.logFirstApply("moveRuleNoHoneyStick",
                    "X-Tweak: 禁用蜂蜜块黏着已生效 —— isSlidingDown() 对本机玩家按 false 处理"
                            + "（不再沿墙下滑，同时也不再有下滑自带的摔落距离清零）");
            cir.setReturnValue(false);
        }
    }
}
