package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * 攀爬加速 —— 在原版可攀爬方块（梯子 / 藤蔓 / 脚手架）上主动上爬时爬得更快。
 *
 * <p><b>本功能的核心算式</b>：把原版常量乘一个倍率、并用 {@code clampedMap} 在 3 秒内爬到 2 倍，再 {@code Math.max}
 * 保住跳跃初速：</p>
 *
 * <pre>
 * double increasedVanillaClimbSpeed = vanillaClimbSpeed * 1.25;                 // 0.2 -> 0.25
 * double climbYSpeed = Mth.clampedMap(climbUpTicks, 0, 60, increasedVanillaClimbSpeed, increasedVanillaClimbSpeed * 2);
 * return Math.max(this.getDeltaMovement().y, climbYSpeed);                      // 不吃掉跳跃
 * </pre>
 *
 * <p><b>为什么不用「改构造器参数」那种注入点</b>：{@code @ModifyArg(target = "Lnet/minecraft/world/phys/Vec3;&lt;init&gt;(DDD)V", index = 1)}
 * 挂在 {@code handleRelativeFrictionAndCalculateMovement} 上，靠“这个方法里恰好只有构造器”命中
 * 偏移 73 的 {@code (x, 0.2, z)}；一旦 MC 改动方法结构就会静默漂移到别的构造器。
 * 而且本工程现有的
 * {@code LivingEntityMixin} 已经对<b>同一个方法</b>的 {@code moveRelative} 做了 {@code @ModifyArg(index = 0)}，
 * 再叠一个含糊的构造器注入，将来更难排查。</p>
 *
 * <p>本实现改成最稳的一处：{@code @Inject(method = "handleOnClimbable", at = @At("RETURN"), cancellable = true)}
 * （该方法在 1.21.11 是 <b>private</b>，javap：{@code private Vec3 handleOnClimbable(Vec3)}，
 * intermediary {@code method_18801}；私有方法用<b>裸方法名</b>注入，不写描述符）。</p>
 *
 * <p><b>javap 证据与语义</b>（1.21.11 官方映射）：</p>
 * <ul>
 *   <li>{@code LivingEntity.handleOnClimbable} 偏移 0-4 先判 {@code onClimbable()}，为假直接
 *       原样返回入参（偏移 106 {@code areturn}）——所以这里也只用 {@code onClimbable()} 作门槛。</li>
 *   <li>偏移 44-54 {@code d7 = Math.max(var1.y, -0.15)}（下滑下限）、偏移 56-91 是“蹲下不下滑”
 *       （{@code isSuppressingSlidingDownLadder()} 且是 {@code Player} 且不在脚手架上时把 y 压成 0），
 *       偏移 93 才是 {@code new Vec3(d3, d7, d5)}。</li>
 *   <li>原版“主动上爬”的那个 <b>0.2</b> 常量不在本方法里，而在
 *       {@code handleRelativeFrictionAndCalculateMovement} 偏移 38-91：
 *       {@code (horizontalCollision || jumping) && onClimbable()} 时
 *       {@code motion = new Vec3(motion.x, 0.2, motion.z)}（偏移 81 {@code ldc2_w 0.2d}）。
 *       也就是说“爬上去”靠的是这个 0.2，而它在 {@code handleOnClimbable} <b>之后</b>才写入 ——
 *       所以本功能在 RETURN 处抬高的 y 恰好是本 tick {@code move()} 实际使用的值，
 *       而偏移 93 之后那段 0.2 覆盖只影响下一 tick 的起始速度。</li>
 *   <li>于是本功能的倍率是“相对原版 0.2 常量”的倍率：默认 1.5 → 0.3。注意
 *       {@code travelInAir}（javap 偏移 46-53、118-125、199+）之后还会扣重力
 *       （{@code getEffectiveGravity()}，玩家 0.08）并乘 0.98 阻尼，所以<b>实际每 tick 位移
 *       不与该倍率线性对应</b>：原版稳定上爬约 0.1176 格/ tick，默认档约 0.3 格/ tick。</li>
 * </ul>
 *
 * <p><b>保留原版行为</b>：</p>
 * <ul>
 *   <li>输出一律 {@code Math.max(原版返回值, 曲线值)}，永远不会比原版慢，
 *       也不会把 {@code jumpFromGround} 给出的上升速度压回去。</li>
 *   <li>只有本 tick“原版自己也会把你往上推”（{@code horizontalCollision || jumping} 且
 *       {@code onClimbable()}）才加速：挂在梯子上不动、或只是贴着梯子下滑时不产生任何速度，
 *       避免变成“碰到梯子就自动上浮”。</li>
 *   <li>{@code isSuppressingSlidingDownLadder()}（按 Shift）时不加速 —— 原版这时会把 y 压成 0，
 *       抬起来就等于破坏“蹲在梯子上不下滑”。</li>
 *   <li>曲线从<b>原版常量 0.2</b> 起步（{@code clampedMap(ticks, 0, 60, 0.2, 0.2×倍率)}），
 *       刚贴上去时与不装模组基本一致，连续上爬 3 秒才到峰值。</li>
 * </ul>
 */
public final class ClimbAcceleration
{
    /**
     * 原版“主动上爬”写进 y 的常量。
     *
     * <p>javap：{@code handleRelativeFrictionAndCalculateMovement} 偏移 81 的 {@code ldc2_w 0.2d}。</p>
     */
    private static final double VANILLA_CLIMB_UP_SPEED = 0.2D;

    /** 爬满所需的连续上爬 tick 数（60 tick = 3 秒，照 better-climbing 的 {@code clampedMap(..., 0, 60, ...)}）。 */
    private static final int RAMP_TICKS = 60;

    /** 俯角超过它就不再加速：低头一般是想往下爬（better-climbing 正是用俯仰角区分上下行）。 */
    private static final float MAX_ACCELERATION_PITCH = 20.0F;

    /** 倍率硬上限（与配置 max 一致）。 */
    private static final double MAX_MULTIPLIER = 1.5D;

    private static final double EPSILON = 1.0E-4D;

    private ClimbAcceleration()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CLIMB_ACCELERATION.getBooleanValue();
    }

    /**
     * 本 tick 是否算“主动上爬”。
     *
     * <p>重现 {@code handleRelativeFrictionAndCalculateMovement} 偏移 38-49 的判定
     * {@code (horizontalCollision || jumping) && onClimbable()} —— 用的就是原版那个
     * {@code jumping} 字段（{@code LivingEntity.jumping}，{@code field_6282}，
     * 由 {@code LocalPlayer.applyInput()} 从 {@code input.keyPresses.jump()} 写入，
     * 在 {@code aiStep()} 里早于 {@code travel()} 执行）。</p>
     *
     * @param jumping {@code LivingEntity.jumping} 字段（mixin 里用 {@code @Shadow} 读出来）
     */
    public static boolean isActivelyClimbingUp(LivingEntity entity, boolean jumping)
    {
        return entity.onClimbable() && (entity.horizontalCollision || jumping);
    }

    /**
     * 连续上爬计时器步进：断一次就归零，封顶 {@value #RAMP_TICKS}。
     */
    public static int advanceClimbUpTicks(int current, boolean climbingUp)
    {
        return climbingUp ? Math.min(current + 1, RAMP_TICKS) : 0;
    }

    /**
     * 本 tick 应该用的 y 速度。
     *
     * <p><b>只有“原版自己也会把你往上推”的 tick 才加速</b>：{@code climbUpTicks > 0}
     * 等价于 {@link #isActivelyClimbingUp} 本 tick 为真（计时器每 tick 重算，断一次就归零）。
     * 少了这一条，光是“身上有可攀爬方块”就会把 y 顶到 0.2 —— 站在梯子上不动也会自己往上飘，
     * 那是凭空造速度，不是“加速”。</p>
     *
     * @param climbUpTicks 已连续上爬的 tick 数（&gt; 0 才代表本 tick 正在主动上爬）
     * @param vanillaY     {@code handleOnClimbable} 的原版返回值（已含 {@code max(y, -0.15)} / 蹲下压 0）
     * @return {@code max(vanillaY, 曲线值)}，曲线从原版常量 0.2 起、在 {@value #RAMP_TICKS} tick 内
     *         升到 {@code min(0.2×倍率, 速度上限)}
     */
    public static double acceleratedY(LivingEntity entity, int climbUpTicks, double vanillaY)
    {
        if (climbUpTicks <= 0 || shouldAccelerate(entity) == false)
        {
            return vanillaY;
        }

        double multiplier = Mth.clamp(PersonalConfig.ClimbAcceleration.MULTIPLIER.getDoubleValue(), 1.0D, MAX_MULTIPLIER);
        double maxSpeed = Math.max(0.0D, PersonalConfig.ClimbAcceleration.MAX_SPEED.getDoubleValue());

        // 曲线两端都被上限夹一次：上限低于原版 0.2 时本功能自然退化成“不干预”
        double base = Math.min(VANILLA_CLIMB_UP_SPEED, maxSpeed);
        double target = Math.min(VANILLA_CLIMB_UP_SPEED * multiplier, maxSpeed);
        double want = Mth.clampedMap(climbUpTicks, 0, RAMP_TICKS, base, target);

        return Math.max(vanillaY, want);
    }

    /**
     * 是否允许抬高 y：在可攀爬方块里 + 没按 Shift 抑制下滑 + 没在低头。
     */
    public static boolean shouldAccelerate(LivingEntity entity)
    {
        if (isEnabled() == false || entity.onClimbable() == false)
        {
            return false;
        }

        if (entity.isSuppressingSlidingDownLadder())
        {
            return false;
        }

        return entity.getXRot() <= MAX_ACCELERATION_PITCH;
    }

    /** 浮点容差（mixin 里判断“有没有真的抬高”用）。 */
    public static double epsilon()
    {
        return EPSILON;
    }
}
