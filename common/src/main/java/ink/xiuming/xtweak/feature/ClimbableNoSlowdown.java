package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.world.entity.LivingEntity;

/**
 * 经过可攀爬方块不减速 —— 取消 {@code handleOnClimbable} 里对水平速度的 ±0.15 限速。
 *
 * <p><b>另一条做法与它的 bug</b>：用
 * {@code @WrapOperation} 拦住 {@code Mth.clamp(DDD)D} 直接返回未压缩的速度：</p>
 *
 * <pre>
 * &#64;WrapOperation(method = "handleOnClimbable(&hellip;)&hellip;",
 *     at = &#64;At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(DDD)D"))
 * private double ...(double speed, double min, double max, Operation&lt;Double&gt; original) {
 *     if (!level().isClientSide()) return original.call(speed, min, max);
 *     if (!this.onGround() && this.isCrouching()) return original.call(speed, min, max);
 *     else return speed;
 * }
 * </pre>
 *
 * <p><b>它是半成品</b>：javap 显示 {@code LivingEntity.handleOnClimbable} 里 {@code Mth.clamp} 出现
 * <b>两次</b> —— 偏移 25 压 x、偏移 39 压 z：</p>
 *
 * <pre>
 *   15: aload_1 / 16: getfield Vec3.x / 19-22: ldc2_w -0.15 / 0.15 / 25: invokestatic Mth.clamp(DDD)D / 28: dstore_3
 *   29: aload_1 / 30: getfield Vec3.z / 33-36: ldc2_w -0.15 / 0.15 / 39: invokestatic Mth.clamp(DDD)D / 42: dstore 5
 * </pre>
 *
 * <p>{@code @WrapOperation} 的 {@code @At} 不写 {@code ordinal} 时只命中第一处，
 * 于是 z 轴照样被限到 ±0.15 —— “不减速”其实只解除了一半。</p>
 *
 * <p><b>本实现</b>：不做两处 {@code @WrapOperation}/&#64;Redirect（那是 MixinExtras 依赖 +
 * {@code ordinal} 语义），而是在 {@code handleOnClimbable} 的 {@code @At("RETURN")} 处整体替换返回值，
 * 把 x/z 换回“两处 {@code Mth.clamp} 之前”的 deltaMovement —— 等于<b>一次解除 x 与 z 两处 clamp</b>，
 * 而且恢复的是“本来该有的水平速度”，不是把速度放大到非法量级。</p>
 *
 * <p><b>2026-10 修复</b>：那个“clamp 之前的原始速度”<b>必须在 {@code @At("HEAD")} 处抓</b>。
 * {@code handleOnClimbable} 在唯一的 {@code areturn} 之前有 {@code astore_1}
 * （javap 偏移 105），会把新构造的 {@code Vec3} 写回参数槽；而 Mixin 的 {@code @Inject}
 * 回调参数是在注入点现场从局部变量槽读取的，所以 RETURN 处的入参和返回值是同一个对象，
 * 旧写法 {@code motion.x != vanilla.x} 恒为假、功能静默失效。
 * 证据与完整字节码见 {@code mixin/LivingEntityClimbMixin}。</p>
 *
 * <p><b>保留原版行为</b>：{@code y} 分量完全不碰 —— 偏移 44-54 的 {@code max(y, -0.15)} 与
 * 偏移 56-91 的“蹲下不下滑”自然保留；另外按 Shift
 * （{@code isSuppressingSlidingDownLadder()}，javap {@code method_21754}）时整段保持原版，
 * 这样“蹲在梯子上”的位移与手感与原版逐 tick 相同。</p>
 *
 * <p><b>纯客户端</b>：只影响本地 {@code handleOnClimbable} 的返回值 → 本地 {@code move()} 位移；
 * 服务端不跑玩家物理（{@code Player.isEffectiveAi()} 服务端为 false），只做位置校验。</p>
 */
public final class ClimbableNoSlowdown
{
    private ClimbableNoSlowdown()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CLIMBABLE_NO_SLOWDOWN.getBooleanValue();
    }

    /**
     * @return true 表示应该把被 clamp 掉的水平速度还原（即“解除减速”）
     */
    public static boolean removesHorizontalClamp(LivingEntity entity)
    {
        return isEnabled() && entity.isSuppressingSlidingDownLadder() == false;
    }
}
