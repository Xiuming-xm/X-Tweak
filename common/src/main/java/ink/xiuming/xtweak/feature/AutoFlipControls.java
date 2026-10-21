package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * <b>自动翻转操作</b>（2026-10-17 新增）—— 滑翔时俯仰翻过 ±90°（上下颠倒）后，
 * 把「前进方向」与「鼠标左右转向」一起补偿，让倒飞变成可以持续转圈的飞行特技。
 *
 * <h2>1. 为什么颠倒之后会「反向飞」（javap 实证，1.21.11 官方映射）</h2>
 *
 * <pre>
 * // net.minecraft.world.entity.Entity#getLookAngle()
 *  0: aload_0 / 1: aload_0 / 2: invokevirtual getXRot:()F
 *  5: aload_0 / 6: invokevirtual getYRot:()F
 *  9: invokevirtual calculateViewVector:(FF)Lnet/minecraft/world/phys/Vec3;
 *
 * // net.minecraft.world.entity.Entity#calculateViewVector(float xRot, float yRot)
 *  0: fload_1 * 0.017453292f → f3        (pitch 弧度)
 *  6: fload_2 / 7: fneg * 0.017453292f → f4   (-yaw 弧度)
 * 14..20: f5 = Mth.cos(f4)               (cos yaw)
 * 22..28: f6 = Mth.sin(f4)               (sin yaw)
 * 30..35: f7 = Mth.cos(f3)               (cos pitch)   ← 关键
 * 37..42: f8 = Mth.sin(f3)               (sin pitch)
 * 44..64: new Vec3(f6 * f7, -f8, f5 * f7)
 * </pre>
 *
 * <p>所以 {@code lookAngle = (-sin(yaw)·cos(pitch), -sin(pitch), cos(yaw)·cos(pitch))}：
 * <b>水平分量整体带 {@code cos(pitch)}</b>。{@code EntityTurnMixin}（禁用相机旋转限制）
 * 已经能把 pitch 放宽到 ±180 ⇒ {@code cos(pitch) < 0} 时水平前进方向直接翻转，
 * 这就是「转超过 180 度会反向飞」的来源。</p>
 *
 * <h2>2. 补偿公式</h2>
 *
 * <p>滑翔的移动计算在 {@code LivingEntity.updateFallFlyingMovement(Vec3)}，javap 实测
 * 它对 {@code getLookAngle()} 的用法是：</p>
 *
 * <pre>
 *  0: aload_0 / 1: invokevirtual getLookAngle:()Lnet/minecraft/world/phys/Vec3;   ← 本功能唯一改动点
 *  4: astore_2                                     // look = 视线
 *  5..13: f3 = getXRot() * 0.017453292f            // pitch 弧度（垂直升力仍用 sin(f3)）
 * 14..36: d4 = sqrt(look.x² + look.z²)            // 水平长度（只用 x/z）
 * ...（后面所有用到 look 的地方都只取 .x / .z，并除以 d4 归一化）
 * </pre>
 *
 * <p>因此<b>只需要把水平分量的符号补回来</b>：</p>
 *
 * <pre>
 * 颠倒时（cos(pitch) &lt; 0）：look' = (-look.x, look.y, -look.z)
 * 其余任何时候：            look' = look（同一个对象，等价）
 * </pre>
 *
 * <p>{@code look.y} 原样保留 ⇒ 垂直方向仍然等价于 {@code -sin(pitch)}（而且这段代码
 * 根本不用 {@code look.y}，升力走的是 {@code getXRot()} 的 sin）。水平部分随后会被
 * {@code d4} 归一化，所以「反号」就够了，不需要乘任何系数。</p>
 *
 * <h2>3. 转向补偿</h2>
 *
 * <p>颠倒时画面上下翻转，屏幕上的「左右」与世界里的「左右」方向相反。
 * {@code EntityTurnMixin} 的 {@code turn} 注入里再对鼠标 yaw 增量取反一次
 * （{@link #adjustYawDelta}），这样转圈时左右手感和正常视角一致。</p>
 *
 * <h2>4. 生效条件（三个都满足才动，否则逐字等于原版）</h2>
 * <ol>
 *   <li>开关打开；</li>
 *   <li>实体是<b>本地玩家</b>且 {@code isFallFlying()}（正在滑翔）；</li>
 *   <li>{@code cos(pitch) < 0}（上下颠倒）—— 没翻过 90° 时补偿量恒为 0。</li>
 * </ol>
 *
 * <p><b>依赖「禁用相机旋转限制」</b>：pitch 被原版夹在 ±90° 时 {@code cos(pitch)}
 * 永远 ≥ 0，本功能不会触发；只有把俯仰放宽过 90° 才可能颠倒。两者都关时与原版等价。</p>
 *
 * <h2>5. 已知限制 / 物理后果</h2>
 *
 * <ul>
 *   <li><b>倒飞变循环飞行</b>：颠倒后前进方向不再被 cos 的负号翻转，于是「抬头拉杆」
 *       会变成<b>向前上方</b>的持续爬升/绕圈，而不是突然倒着飞。水平速度仍受原版滑翔
 *       公式（{@code look.x/d4 × 水平速度}）限制，不会凭空加速；</li>
 *   <li><b>可能持续爬升</b>：原版滑翔的升力来自 {@code -sin(pitch)}，倒过来之后这一项
 *       与正常姿态符号相反，配合补偿后的前进方向，长时间保持颠倒会表现为
 *       「一直往上抬」的轨迹 —— 这是需求想要的「转一圈」手感，但会脱离正常滑翔剖面；</li>
 *   <li><b>纯客户端</b>：只改本地实体算出来的移动向量与本地 yaw，<b>不发任何包</b>；
 *       服务端仍按你真实上报的位置/朝向校正，遇到严格的反作弊或位置校验时
 *       可能出现回弹（与原版滑翔本身的客户端预测性质一致）；</li>
 *   <li><b>不处理</b>：第一人称手臂/模型翻转、roll 滚转、颠倒入场/退场时的画面平滑；
 *       这些不在「一个开关」的范围内。</li>
 * </ul>
 *
 * <p><b>未实机验证</b>：只经过 javap 证据、静态注入点审计与编译验证，没有进游戏飞过。</p>
 */
public final class AutoFlipControls
{
    /** 功能标识（日志 / 界面用）—— 与<b>父开关</b>的配置名一致（本项是它的子项）。 */
    public static final String FEATURE_ID = "unlockedCamera";

    private AutoFlipControls()
    {
    }

    /**
     * 是否生效 —— <b>两把钥匙</b>（2026-10-18 ①）。
     *
     * <p>本功能原来的独立开关 {@code autoFlipControls} 已降级成
     * {@code PersonalConfig.UnlockedCamera.AUTO_FLIP}（{@code unlockedCameraAutoFlip}）。
     * 现在必须：</p>
     *
     * <ol>
     *   <li><b>父开关</b> {@link XTweakConfigs.Features#UNLOCKED_CAMERA}（{@code unlockedCamera}）打开
     *       —— 否则俯仰被原版夹在 ±90°，本项即使打开也不会触发；父关闭时本项必须<b>不生效</b>；</li>
     *   <li><b>本项</b> {@code unlockedCameraAutoFlip} 也打开。</li>
     * </ol>
     *
     * <p>两个都成立才返回 true；任何一个为 false 时下面的补偿函数逐字返回原值（与原版等价）。</p>
     */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.UNLOCKED_CAMERA.getBooleanValue()
                && PersonalConfig.UnlockedCamera.AUTO_FLIP.getBooleanValue();
    }

    /**
     * 当前俯仰是否处于「上下颠倒」——{@code cos(pitch) < 0}。
     *
     * <p>与 {@code Entity.calculateViewVector} 里的 {@code Mth.cos(xRot * 0.017453292f)}
     * 同一个口径（{@link Mth#DEG_TO_RAD} = {@code 0.017453292f}）。</p>
     */
    public static boolean isInverted(Entity entity)
    {
        return Mth.cos(entity.getXRot() * Mth.DEG_TO_RAD) < 0.0F;
    }

    /**
     * 移动方向补偿：把 {@code getLookAngle()} 的水平分量反号（仅颠倒 + 滑翔 + 开关开）。
     *
     * <p>不满足条件时<b>原样返回同一个 {@link Vec3} 实例</b>，保证关闭时与原版等价。</p>
     */
    public static Vec3 compensateLookAngle(LivingEntity entity, Vec3 lookAngle)
    {
        if (lookAngle == null || (entity instanceof LocalPlayer) == false)
        {
            return lookAngle;
        }

        if (isEnabled() == false || entity.isFallFlying() == false || isInverted(entity) == false)
        {
            return lookAngle;
        }

        return new Vec3(-lookAngle.x, lookAngle.y, -lookAngle.z);
    }

    /**
     * 转向补偿：颠倒时把鼠标 yaw 增量取反。
     *
     * <p>只影响「本 tick 鼠标转了多少」，不影响绝对 yaw，也不改变 pitch。</p>
     */
    public static double adjustYawDelta(LocalPlayer player, double yawDelta)
    {
        if (player == null || isEnabled() == false)
        {
            return yawDelta;
        }

        if (player.isFallFlying() == false || isInverted(player) == false)
        {
            return yawDelta;
        }

        return -yawDelta;
    }
}
