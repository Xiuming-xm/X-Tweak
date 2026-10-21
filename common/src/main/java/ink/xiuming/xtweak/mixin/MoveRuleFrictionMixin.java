package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.world.entity.LivingEntity;

/**
 * 禁用冰块打滑（消除冰面滑度）+ 禁用粘液块减速（摩擦系数那一半）——
 * 该规则的 {@code iceSlipperinessDisabled} 与 {@code slimeBlockSlowDownDisabled} 的一部分。
 *
 * <h2>目标类型</h2>
 *
 * <p>{@code javap -p} 核对 1.21.11 官方映射 jar：
 * {@code public abstract class net.minecraft.world.entity.LivingEntity extends Entity}
 * —— <b>是 class</b>。</p>
 *
 * <h2>实现怎么做的</h2>
 *
 * <p>本工程的目标版本是 1.21.11 + Java 21 + Mojang 官方映射。
 * 另外两条思路是：</p>
 * <ul>
 *   <li>在 {@code travelInAir} 上对 {@code Block#getFriction()} 做重定向，
 *       冰家族返回 {@code Blocks.GRAY_CONCRETE.getFriction()}（0.6）；</li>
 *   <li>在 {@code Block#getFriction()} 的返回值上做回调，
 *       {@code instanceof SlimeBlock} 时返回 {@code Blocks.TNT.getFriction()}（0.6）。</li>
 * </ul>
 *
 * <h2>涉及的完整签名</h2>
 *
 * <p>{@code LivingEntity#travelInAir(Vec3)}
 * （<b>private</b>，intermediary {@code method_…}，
 * javap 实测 {@code private void travelInAir(net.minecraft.world.phys.Vec3);}）。
 * {@code Block#getFriction()F}
 * （intermediary {@code method_9499}，official {@code g}）。</p>
 *
 * <h2>为什么必须是「改局部变量」而不是「改调用参数」或「重定向」</h2>
 *
 * <p>{@code javap -p -c -l LivingEntity#travelInAir} 实测（LVT 原文）：</p>
 * <pre>
 * LocalVariableTable:
 *   Start  Length  Slot  Name   Signature
 *       0     228     0  this   Lnet/minecraft/world/entity/LivingEntity;
 *       0     228     1  vec3   Lnet/minecraft/world/phys/Vec3;
 *       5     223     2 blockPos Lnet/minecraft/core/BlockPos;
 *      31     197     3     f   F            &lt;-- 本 tick 的地面摩擦系数
 *      38     190     4     g   F
 * </pre>
 * <p>对应字节码：</p>
 * <pre>
 *  5: aload_0
 *  6: invokevirtual onGround:()Z
 *  9: ifeq          29
 * 12: aload_0
 * 13: invokevirtual level:()Lnet/minecraft/world/level/Level;
 * 16: aload_2
 * 17: invokevirtual Level.getBlockState:(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;
 * 20: invokevirtual BlockState.getBlock:()Lnet/minecraft/world/level/block/Block;
 * 23: invokevirtual Block.getFriction:()F          &lt;-- 重定向那一派在这里下手
 * 26: goto          30
 * 29: fconst_1
 * 30: fstore_3                                     &lt;-- 本 mixin 改这里（局部变量 f）
 * 31: fload_3
 * 32: ldc_w         float 0.91f
 * 35: fmul
 * 36: fstore        4                             &lt;-- g = f * 0.91，随后是水平阻力
 * 38: aload_0
 * 39: aload_1
 * 40: fload_3
 * 41: invokevirtual handleRelativeFrictionAndCalculateMovement:(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;
 * </pre>
 *
 * <p>这个局部变量被用了<b>两次</b>：作为参数传给
 * {@code handleRelativeFrictionAndCalculateMovement}（输入加速度），
 * 以及乘进 {@code g} 做水平阻力。只改调用参数会留下「冰面仍然很滑」的后一半，
 * 所以必须改局部变量本身。</p>
 *
 * <p>而 {@code @Redirect} 那句 {@code Block.getFriction()} <b>绝对不能用</b>：
 * 重定向类注入器是<b>无条件应用</b>的，若别的模组在同一个指令上也放了重定向，
 * 叠上去就是 {@code Redirect conflict} 启动崩溃。
 * {@code @ModifyVariable} 是回调类注入器，和它完全不冲突。</p>
 *
 * <h2>注入点唯一性</h2>
 *
 * <p>{@code fstore_3} 在 {@code travelInAir} 里<b>只出现一次</b>（偏移 30，
 * 两条分支 {@code goto} 到这里汇合），所以 <b>不需要 ordinal 来区分指令</b>；
 * 这里的 {@code ordinal = 0} 是 {@code @ModifyVariable} 用来选<b>局部变量</b>的
 * （本方法里 float 型局部变量依次是 slot 3 = {@code f}、slot 4 = {@code g}、slot 9 = {@code h}，
 * ordinal 0 即 slot 3），不是 {@code @At} 的 ordinal。</p>
 *
 * <h2>纯客户端</h2>
 *
 * <p>守卫三道：开关关 → 直接原样返回；{@code instanceof LocalPlayer}；
 * {@code onGround()}（不落地时原版这一处是常量 1.0f，跟方块无关，
 * 改了反而会造成「站在冰旁边空中也变沉」的偏差）。</p>
 */
@Mixin(LivingEntity.class)
public abstract class MoveRuleFrictionMixin
{
    /**
     * 替换 {@code travelInAir} 里的地面摩擦系数局部变量。
     *
     * @param friction 原版这一次算出来的摩擦系数（落地时来自脚下方块，否则 1.0f）
     * @return 冰 / 粘液块在开关打开时换成普通地面摩擦 0.6f，其余情况原样返回
     */
    @ModifyVariable(method = "travelInAir", at = @At("STORE"), ordinal = 0)
    private float xtweak$moveRuleGroundFriction(float friction)
    {
        return MovementRuleOverrides.overrideGroundFriction((LivingEntity) (Object) this, friction);
    }
}
