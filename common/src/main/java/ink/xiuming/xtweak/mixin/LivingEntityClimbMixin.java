package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import ink.xiuming.xtweak.feature.ClimbAcceleration;
import ink.xiuming.xtweak.feature.ClimbableNoSlowdown;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 攀爬相关注入 —— 「攀爬加速」与「经过可攀爬方块不减速」。
 *
 * <p>两个功能共用同一个方法：{@code LivingEntity.handleOnClimbable(Vec3)}。选它的理由
 * （javap 已核对，见下）：</p>
 *
 * <ul>
 *   <li><b>private + 裸方法名</b>：javap 是 {@code private net.minecraft.world.phys.Vec3 handleOnClimbable(net.minecraft.world.phys.Vec3)}
 *       （intermediary {@code method_18801}）。私有成员不做描述符重映射，所以 {@code method = "handleOnClimbable"}
 *       <b>只写裸名字、不带描述符</b>；产物里会被 loom 直接改写成 {@code method_18801}。</li>
 *   <li><b>返回点唯一</b>：方法只有偏移 107 一个 {@code areturn}，且 {@code onClimbable()} 为假时原样返回入参。</li>
 *   <li><b>不碰 y 的原版语义</b>：偏移 44-54 的 {@code Math.max(y, -0.15)} 与偏移 56-91 的
 *       “蹲下不下滑”都在方法体内部完成，这里只在返回值上做 {@code max} 抬升与 x/z 还原，
 *       不会破坏它们。</li>
 *   <li><b>不动 {@code BlockTags.CLIMBABLE}</b>：只读 {@code onClimbable()} 的结果。</li>
 * </ul>
 *
 * <h2>【本次修复】为什么「经过可攀爬方块不减速」原来完全无效</h2>
 *
 * <p>旧实现只在 {@code @At("RETURN")} 注入一处，并把回调拿到的<b>入参</b> {@code motion}
 * 当成“被 clamp 之前的原始水平速度”：</p>
 *
 * <pre>
 * if (removesHorizontalClamp(player) &amp;&amp; (motion.x != vanilla.x || motion.z != vanilla.z)) { ... }
 * </pre>
 *
 * <p>但 {@code handleOnClimbable} 在唯一那个 {@code areturn} 之前，已经把新构造的
 * {@code Vec3} <b>写回了参数槽本身</b>（javap 偏移 105 {@code astore_1}，
 * 紧接着 106 {@code aload_1} / 107 {@code areturn}）：</p>
 *
 * <pre>
 *  93: new           net/minecraft/world/phys/Vec3
 *  96: dup
 *  97: dload_3          // clamp 之后的 x
 *  98: dload 7          // y
 * 100: dload 5          // clamp 之后的 z
 * 102: invokespecial   Vec3."&lt;init&gt;":(DDD)V
 * 105: astore_1         // ← 覆盖参数槽 1（正好就是回调里读到的那个 motion）
 * 106: aload_1
 * 107: areturn
 * </pre>
 *
 * <p>Mixin 的 {@code @Inject} 回调参数是在<b>注入点现场</b>从局部变量槽里读出来的，
 * 因此在 RETURN 处 {@code motion} 与 {@code cir.getReturnValue()} 是<b>同一个对象</b>
 * （同一个被 clamp 过的 {@code Vec3}）：{@code motion.x != vanilla.x} 恒为假，
 * 那段“解除 clamp”的代码从不执行 —— 功能静默失效。
 * （同一个 mixin 里的「攀爬加速」照常工作，因为它读的是 {@code vanilla.y}，
 * 这也解释了用户看到的「只有 y 轴起作用、水平方向还是被限速」。）</p>
 *
 * <p><b>修法</b>：加一个 {@code @At("HEAD")} 的注入，把<b>尚未被覆盖</b>的真入参快照进
 * 一个 {@code @Unique} 字段；RETURN 处用这个快照还原 x/z。HEAD 一定早于方法体里的
 * {@code astore_1}，所以快照就是“clamp 之前”的原始 deltaMovement
 * （调用点见 {@code handleRelativeFrictionAndCalculateMovement} 偏移 0-30：
 * {@code moveRelative(...)} 之后 {@code setDeltaMovement(handleOnClimbable(getDeltaMovement()))}）。</p>
 *
 * <p><b>为什么不按 better-climbing 那样注入 {@code Vec3.<init>} / {@code Mth.clamp}</b>：
 * 那个 {@code @ModifyArg(index = 1)} 靠“方法里恰好只有一个 {@code Vec3.<init>}”命中，
 * 语义依赖编译器排布；而 {@code Mth.clamp} 在本方法里出现两次，单个
 * {@code @WrapOperation} 只拦得到 x，是该功能已知的半成品 bug。这里用纯 Mixin
 * 的 {@code @Inject}，不需要 MixinExtras，也就没有 {@code ordinal} 歧义。</p>
 *
 * <p><b>与现有 {@code LivingEntityMixin}（全向移动）不冲突</b>：那个类注入的是
 * {@code handleRelativeFrictionAndCalculateMovement} 里 {@code moveRelative} 的
 * {@code @ModifyArg(index = 0)} 与 {@code jumpFromGround}；本类只改 {@code handleOnClimbable}
 * 的返回值，两者是不同方法、不同数据流。</p>
 *
 * <p><b>只作用于本机玩家</b>：{@code instanceof LocalPlayer} 一道门槛同时解决两件事 ——
 * 其它实体的物理由服务端权威（改它们的本地速度只会造成视觉抖动），
 * 而集成服务器里跑服务端逻辑的那个玩家不是 {@code LocalPlayer}，天然被排除。</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityClimbMixin
{
    /** 「攀爬加速」的连续上爬计时器（每实例一份，rebase 到 {@code LivingEntity} 上）。 */
    @Unique
    private int xtweak$climbUpTicks;

    /**
     * {@code handleOnClimbable} 的入参快照 —— 即“两处 {@code Mth.clamp} 之前”的
     * deltaMovement。必须在 HEAD 处抓：方法体偏移 105 的 {@code astore_1} 会把参数槽覆盖掉。
     */
    @Unique
    private Vec3 xtweak$climbInputMotion;

    /**
     * 原版 {@code LivingEntity.jumping}（javap {@code protected boolean jumping}，
     * intermediary {@code field_6282}）—— 就是 {@code handleRelativeFrictionAndCalculateMovement}
     * 偏移 38-49 判定“主动上爬”时读的那个字段，由 {@code LocalPlayer.applyInput()} 从
     * {@code input.keyPresses.jump()} 写入。
     */
    @Shadow
    protected boolean jumping;

    /**
     * 在方法体任何指令之前抓下真正的入参。
     *
     * <p>非 cancellable、无返回值改写，纯粹是给 {@link #xtweak$modifyClimbableMovement}
     * 提供“clamp 之前的水平速度”。</p>
     *
     * <p><b>⚠ 参数必须是 {@code CallbackInfoReturnable} 而不是 {@code CallbackInfo}</b>：
     * 目标方法 {@code handleOnClimbable(Vec3)} 的返回类型是 {@code Vec3}，
     * Mixin 对「有返回值的目标方法」强制要求回调收 {@code CallbackInfoReturnable}，
     * 否则在 <b>APPLY 阶段</b>抛
     * {@code InvalidInjectionException: Invalid descriptor ... CallbackInfoReturnable is required!}
     * —— 这是<b>运行期（启动）错误</b>，编译和产物扫描都发现不了（本工程 2026-10-16 因此崩过一次）。
     * 反正这里也不改返回值，只是把入参快照存下来。</p>
     */
    @Inject(method = "handleOnClimbable", at = @At("HEAD"))
    private void xtweak$captureClimbInput(Vec3 motion, CallbackInfoReturnable<Vec3> cir)
    {
        this.xtweak$climbInputMotion = motion;
    }

    @ModifyReturnValue(method = "handleOnClimbable", at = @At("RETURN"))
    private Vec3 xtweak$modifyClimbableMovement(Vec3 vanilla)
    {
        LivingEntity self = (LivingEntity) (Object) this;

        if ((self instanceof LocalPlayer) == false)
        {
            return vanilla;
        }

        LocalPlayer player = (LocalPlayer) self;

        // 方法体第一件事就是 onClimbable()（javap 偏移 0-4），为假时原样返回入参：
        // 那种情况下没有任何东西可改。
        if (player.onClimbable() == false)
        {
            return vanilla;
        }

        double x = vanilla.x;
        double y = vanilla.y;
        double z = vanilla.z;
        boolean changed = false;

        // ---------- 经过可攀爬方块不减速 ----------
        // 用 HEAD 抓到的快照（== 被 clamp 之前的原始水平速度），而不是回调里的 motion：
        // 后者在偏移 105 已经被 astore_1 覆盖成 clamp 之后的值，与 vanilla 恒等。
        Vec3 input = this.xtweak$climbInputMotion;

        if (input != null && ClimbableNoSlowdown.removesHorizontalClamp(player)
                && (input.x != vanilla.x || input.z != vanilla.z))
        {
            x = input.x;
            z = input.z;
            changed = true;
        }

        // ---------- 攀爬加速 ----------
        if (ClimbAcceleration.isEnabled())
        {
            boolean climbingUp = ClimbAcceleration.isActivelyClimbingUp(player, this.jumping);
            this.xtweak$climbUpTicks = ClimbAcceleration.advanceClimbUpTicks(this.xtweak$climbUpTicks, climbingUp);

            double boosted = ClimbAcceleration.acceleratedY(player, this.xtweak$climbUpTicks, y);

            // 只会抬高，不会压低（保住 jumpFromGround 的 0.42 与“蹲下不下滑”的 0）
            if (boosted > y + ClimbAcceleration.epsilon())
            {
                y = boosted;
                changed = true;
            }
        }
        else
        {
            this.xtweak$climbUpTicks = 0;
        }

        return changed ? new Vec3(x, y, z) : vanilla;
    }
}
