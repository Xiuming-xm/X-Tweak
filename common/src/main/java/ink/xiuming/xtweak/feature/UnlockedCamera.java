package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.util.Mth;

/**
 * <b>禁用相机旋转限制</b>（2026-10-17 新增）—— 把俯仰角（pitch / {@code xRot}）的 ±90° 夹取
 * 放宽到可配置的上限。
 *
 * <h2>1. javap 实测的夹取位置（1.21.11 官方映射）</h2>
 *
 * <pre>
 * // net.minecraft.world.entity.Entity#setXRot(float)
 *  17: aload_0
 *  18: fload_1
 *  19: ldc_w  360.0f
 *  22: frem                      // xRot % 360
 *  23: ldc_w  -90.0f
 *  26: ldc_w   90.0f
 *  29: invokestatic Math.clamp  // ← 第一处夹取
 *  32: putfield xRot
 *
 * // net.minecraft.world.entity.Entity#turn(double yRotDelta, double xRotDelta)
 *  16: aload_0 / 18: getXRot / 21: fload 5 / 23: fadd / 24: invokevirtual setXRot
 *  38: aload_0 / 39: aload_0 / 40: getXRot / 43: ldc_w -90.0f / 46: ldc_w 90.0f
 *  49: invokestatic Mth.clamp     // ← 第二处夹取（xRot）
 *  52: invokevirtual setXRot
 *  77..91: xRotO += delta，再用 Mth.clamp(..., -90.0f, 90.0f) 夹一次 xRotO  // ← 第三处
 * </pre>
 *
 * <p>鼠标视角的调用链（javap 逐层确认）：{@code MouseHandler.turnPlayer(double)}
 * 末尾 {@code Minecraft.player.turn(d, e)} → {@code LocalPlayer} 没有覆写 →
 * {@code Entity.turn}。{@code Camera.setup} 只是读 {@code Entity.getViewXRot(partialTick)}
 * （对 {@code xRotO → xRot} 做插值），自己不再夹取。所以<b>只放宽 {@code setXRot} 不够</b>：
 * {@code turn} 自己还会把结果再夹回 ±90。</p>
 *
 * <h2>2. 实现（只在开关打开时生效）</h2>
 *
 * <p>{@link ink.xiuming.xtweak.mixin.EntityTurnMixin} 在 {@code Entity.turn} 与
 * {@code Entity.setXRot} 的 {@code HEAD} 各注入一次，且都只对 {@code LocalPlayer} 生效
 * （别的实体的俯仰仍按原版 ±90 处理，避免把服务端同步来的角度也放开）：</p>
 *
 * <ul>
 *   
 *   <li>{@code setXRot}：取消原方法，用 {@link #clampPitch(float)} 写入 {@code xRot} 字段。
 *       非有限值仍交给原版（它会 {@code Util.logAndPauseIfInIde}）。</li>
 * </ul>
 *
 * <p>开关关掉时两个注入点都<b>第一行返回</b>，不调用、不写任何字段 —— 与原版等价。</p>
 *
 * <h2>3. 已知表现（不是崩溃）</h2>
 *
 * <ul>
 *   
 *   
 *   <li>移动方向仍按水面水平面计算，倒着看时「W」在画面里可能像是往后退 —— 这是
 *       原版移动模型的固有结果。</li>
 * </ul>
 *
 * <p><b>纯客户端 / 纯本地</b>：只改客户端实体自己的角度字段，不发任何包；服务端视角里
 * 你的俯仰仍然只是原版允许的范围（移动/命中判定用的是视线向量，长度恒为 1，不受影响）。</p>
 */
public final class UnlockedCamera
{
    /** 功能标识（日志 / 故障隔离用）—— 与总开关配置名一致。 */
    public static final String FEATURE_ID = "unlockedCamera";

    /** 原版夹取上限（度）：子设置的最小值就是它。 */
    public static final float VANILLA_LIMIT = 90.0F;

    /** 与 {@code PersonalConfig.UnlockedCamera.PITCH_LIMIT} 的 max 一致，只用于兜底。 */
    private static final float HARD_MAX_LIMIT = 1800.0F;

    private UnlockedCamera()
    {
    }

    /** 总开关。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.UNLOCKED_CAMERA.getBooleanValue();
    }

    /**
     * 当前允许的俯仰角上限（度）。
     *
     * <p>配置范围本身就是 90~1800，这里再夹一次只是防御性兜底（配置被手改成越界值时
     * 不会把 {@code xRot} 写成 NaN 或无限大）。</p>
     */
    public static float pitchLimit()
    {
        int configured = PersonalConfig.UnlockedCamera.PITCH_LIMIT.getIntegerValue();

        return Mth.clamp((float) configured, VANILLA_LIMIT, HARD_MAX_LIMIT);
    }

    /**
     * 按当前上限夹取一个俯仰值（{@code setXRot} 用）。
     *
     * <p>上限 ≤ 360 时先做 {@code % 360}，与原版 {@code setXRot} 的取模口径一致
     * （{@code /tp} 之类传进来的 450° 会先折成 90°）；上限 &gt; 360 时不做取模，
     * 否则「允许翻好几圈」就没有意义了。</p>
     */
    public static float clampPitch(float pitch)
    {
        float limit = pitchLimit();

        if (limit <= 360.0F)
        {
            pitch = pitch % 360.0F;
        }

        return Mth.clamp(pitch, -limit, limit);
    }
}
