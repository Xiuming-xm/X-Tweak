package ink.xiuming.xtweak.feature;

import org.joml.SimplexNoise;
import org.joml.Vector2d;
import org.joml.Vector3d;

/**
 * <b>相机微偏移 —— CameraOverhaul 算法的完整移植</b>（2026-10-23 重写）。
 *
 * <h2>为什么重写</h2>
 *
 * <p>原实现是自己凑的一套（速度→角度、死区、activity 平滑），毛病很多且难描述。
 * 现在完全按参考实现 {@code 参考-CameraOverhaul}（Mirsario，GPL-3.0）的算法重写，
 * 每个量都对应它里面的一个方法，因此行为可预期、参数有据可循。</p>
 *
 * <h2>算法结构（与参考实现一一对应）</h2>
 *
 * <ol>
 *   <li><b>上下文切换</b>（{@code updateContext}）：根据状态挑一组参数
 *       （步行 / 疾跑 / 游泳 / 飞行 / 坐骑 / 载具），用
 *       {@code dampStep(contextTransitionSmoothing, dt)} 平滑插值过去；</li>
 *   <li><b>相机平滑</b>（{@code cameraSmoothingOffset}）：把鼠标的真实角度变化
 *       累加成连续流 {@code contYaw/contPitch}，再用指数平滑得到 {@code smYaw/smPitch}，
 *       偏移 = 平滑值 − 当前值；</li>
 *   <li><b>噪声摇动</b>（{@code noiseOffset}）：{@code SimplexNoise} 三路采样，
 *       带淡入淡出（转头/移动/交互会打断）；</li>
 *   <li><b>竖直速度俯仰</b>（{@code verticalVelocityPitchOffset}）：带阈值过滤，
 *       避免史莱姆方块抖动；</li>
 *   <li><b>前向速度俯仰</b>（{@code forwardVelocityPitchOffset}）；</li>
 *   <li><b>转头翻滚</b>（{@code turningRollOffset}）：累加 + 衰减 + easeInOutCubic 整形；</li>
 *   <li><b>侧移翻滚</b>（{@code strafingRollOffset}）。</li>
 * </ol>
 *
 * <h2>所有平滑都用「帧率无关」的 damp</h2>
 *
 * <p>{@code dampStep(s, dt) = 1 - (s*s)^dt}，{@code lerp(a, b, step)} ——
 * 这是参考实现的核心，也是「回正平滑、不跳变」的关键：
 * <b>每一帧都在向目标逼近，而不是靠开关式硬切</b>。</p>
 */
public final class CameraOffset
{
    // ── 时间（对应参考实现的 TimeSystem）──────────────────────────────

    private static long prevNanos;
    private static double deltaTime;
    private static double accumulatedTime;

    /** 推进时间；每帧调用一次。 */
    public static void updateTime()
    {
        long now = System.nanoTime();

        if (prevNanos <= 0L)
        {
            prevNanos = now - 1L;
        }

        deltaTime = Math.min(0.1D, (now - prevNanos) / 1_000_000_000.0D);
        prevNanos = now;
        accumulatedTime += deltaTime;
    }

    // ── 数学工具（对应参考实现 MathUtils）─────────────────────────────

    static double clamp(double v, double min, double max)
    {
        return v < min ? min : (v > max ? max : v);
    }

    static double clamp01(double v)
    {
        return v < 0.0D ? 0.0D : (v > 1.0D ? 1.0D : v);
    }

    static double lerp(double a, double b, double t)
    {
        return a + (b - a) * clamp01(t);
    }

    /** 帧率无关的平滑步长。 */
    static double dampStep(double smoothing, double dt)
    {
        return 1.0D - Math.pow(Math.max(0.0D, Math.min(1.0D, smoothing))
                * Math.max(0.0D, Math.min(1.0D, smoothing)), dt);
    }

    static double damp(double src, double dst, double smoothing, double dt)
    {
        return lerp(src, dst, dampStep(smoothing, dt));
    }

    static double stepTowards(double current, double target, double step)
    {
        if (current < target)
        {
            return Math.min(current + step, target);
        }

        return current > target ? Math.max(current - step, target) : current;
    }

    /** 把单帧角度步长折到 (-180, 180)，防止跨 360 边界时爆掉。 */
    static double unwrapStep(double d)
    {
        d = d % 360.0D;

        if (d <= -180.0D)
        {
            d += 360.0D;
        }
        else if (d > 180.0D)
        {
            d -= 360.0D;
        }

        return d;
    }

    static double wrapDiff(double d)
    {
        return unwrapStep(d);
    }

    // ── 上下文参数（对应 ConfigData.General / Contextual）──────────────

    /** 每种状态一组参数。 */
    public static final class Context
    {
        public double strafingRollFactor = 10.0D;
        public double forwardVelocityPitchFactor = 7.0D;
        public double verticalVelocityPitchFactor = 2.5D;
        public double horizontalVelocitySmoothingFactor = 1.0D;
        public double verticalVelocitySmoothingFactor = 1.0D;
        public double cameraSmoothing;

        void set(Context other)
        {
            this.strafingRollFactor = other.strafingRollFactor;
            this.forwardVelocityPitchFactor = other.forwardVelocityPitchFactor;
            this.verticalVelocityPitchFactor = other.verticalVelocityPitchFactor;
            this.horizontalVelocitySmoothingFactor = other.horizontalVelocitySmoothingFactor;
            this.verticalVelocitySmoothingFactor = other.verticalVelocitySmoothingFactor;
            this.cameraSmoothing = other.cameraSmoothing;
        }

        void lerpTo(Context from, Context to, double step)
        {
            this.strafingRollFactor = lerp(from.strafingRollFactor, to.strafingRollFactor, step);
            this.forwardVelocityPitchFactor = lerp(from.forwardVelocityPitchFactor,
                    to.forwardVelocityPitchFactor, step);
            this.verticalVelocityPitchFactor = lerp(from.verticalVelocityPitchFactor,
                    to.verticalVelocityPitchFactor, step);
            this.horizontalVelocitySmoothingFactor = lerp(from.horizontalVelocitySmoothingFactor,
                    to.horizontalVelocitySmoothingFactor, step);
            this.verticalVelocitySmoothingFactor = lerp(from.verticalVelocitySmoothingFactor,
                    to.verticalVelocitySmoothingFactor, step);
            this.cameraSmoothing = lerp(from.cameraSmoothing, to.cameraSmoothing, step);
        }
    }

    // 六种状态（默认值完全照抄参考实现 ConfigData 的构造器）
    private static final Context WALKING = new Context();
    private static final Context SPRINTING = new Context();
    private static final Context SWIMMING = new Context();
    private static final Context FLYING = new Context();
    private static final Context MOUNTS = new Context();
    private static final Context VEHICLES = new Context();

    static
    {
        SPRINTING.strafingRollFactor = 12.5D;
        SPRINTING.forwardVelocityPitchFactor = 9.5D;

        FLYING.strafingRollFactor *= -1.0D;

        SWIMMING.strafingRollFactor *= -3.0D;
        SWIMMING.forwardVelocityPitchFactor *= 3.0D;
        SWIMMING.verticalVelocityPitchFactor *= 3.0D;

        MOUNTS.strafingRollFactor *= 2.0D;
        MOUNTS.forwardVelocityPitchFactor *= 0.5D;

        VEHICLES.strafingRollFactor *= 0.5D;
        VEHICLES.forwardVelocityPitchFactor *= 0.5D;
        VEHICLES.verticalVelocityPitchFactor *= 2.0D;

        SPRINTING.cameraSmoothing = 0.6D;
        SWIMMING.cameraSmoothing = 1.5D;
        FLYING.cameraSmoothing = 1.0D;
        MOUNTS.cameraSmoothing = 1.0D;
        VEHICLES.cameraSmoothing = 0.0D;
    }

    // ── 通用参数（对应 ConfigData.General）────────────────────────────

    private static final double CONTEXT_TRANSITION_SMOOTHING = 0.1D;
    // ---- 以下四项改为「读配置 × 参考实现的基准值」（2026-10-23 重做配置）----
    //
    // 参考实现把这几项放在 ConfigData.General 里；本工程对应到
    // PersonalConfig.CameraOffset 的 TURN / SWAY / PITCH / ROLL 四项，
    // 再乘一个总强度 STRENGTH。数值都乘在参考实现的基准值上，
    // 所以「配置 = 1.0」时行为与参考实现一致。

    /** 总强度（用户可调，默认 0.6）。 */
    private static double strength()
    {
        return ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.STRENGTH.getDoubleValue();
    }

    /** 转头翻滚倍率（默认 0.7）。 */
    private static double turnFactor()
    {
        return ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.TURN.getDoubleValue() * strength();
    }

    /** 闲置摇动倍率（默认 0.3）。 */
    private static double swayFactor()
    {
        return ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.SWAY.getDoubleValue() * strength();
    }

    private static final double TURNING_ROLL_ACCUMULATION = 1.0D;
    private static final double TURNING_ROLL_SMOOTHING = 1.0D;
    private static final double CAMERA_SWAY_INTENSITY = 0.60D;
    private static final double CAMERA_SWAY_FREQUENCY = 0.16D;
    private static final double CAMERA_SWAY_FADE_IN_DELAY = 0.15D;
    private static final double CAMERA_SWAY_FADE_IN_LENGTH = 5.0D;
    private static final double CAMERA_SWAY_FADE_OUT_LENGTH = 0.75D;

    /** 速度俯仰倍率（默认 0.5）。 */
    private static double pitchFactor()
    {
        return ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.PITCH.getDoubleValue() * strength();
    }

    /** 侧移翻滚倍率（默认 0.5）。 */
    private static double rollFactor()
    {
        return ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.ROLL.getDoubleValue() * strength();
    }

    private static final double BASE_VERTICAL_PITCH_SMOOTHING = 0.00004D;
    private static final double VERTICAL_PITCH_THRESHOLD = 0.4D;
    private static final double BASE_FORWARD_PITCH_SMOOTHING = 0.008D;
    private static final double BASE_TURNING_ROLL_ACCUMULATION = 0.0048D;
    private static final double BASE_TURNING_ROLL_INTENSITY = 1.25D;
    private static final double BASE_TURNING_ROLL_SMOOTHING = 0.0825D;
    private static final double BASE_STRAFING_ROLL_SMOOTHING = 0.008D;
    private static final double CAMERASWAY_FADING_SMOOTHNESS = 3.0D;
    private static final double BASE_MOUSE_SMOOTHING = 16.0D;
    private static final double MOUSE_SMOOTHING_THRESHOLD = 0.001D;

    // ── 运行时状态 ───────────────────────────────────────────────────

    private static final Context ctxCfg = new Context();

    private static final Vector3d prevCameraEulerRot = new Vector3d();
    private static final Vector3d prevEntityVelocity = new Vector3d();

    private static double lastActionTime;
    private static int prevPerspective = -1;

    /** 输出：位置偏移（3）+ 欧拉角偏移（3）。 */
    private static final double[] offset = new double[6];

    private static double prevVerticalVelocityPitchOffset;
    private static double prevForwardVelocityPitchOffset;
    private static double turningRollTargetOffset;
    private static double prevStrafingRollOffset;

    private static double cameraSwayFactor;
    private static double cameraSwayFactorTarget;

    private static boolean msInit;
    private static double prevYawNorm;
    private static double prevPitchNorm;
    private static double contYaw;
    private static double contPitch;
    private static double smYaw;
    private static double smPitch;

    private static boolean initialized;

    private CameraOffset()
    {
    }

    /** 重置所有状态（视角档位切换 / 关功能 / 换世界时调用）。 */
    public static void reset()
    {
        prevVerticalVelocityPitchOffset = 0.0D;
        prevForwardVelocityPitchOffset = 0.0D;
        turningRollTargetOffset = 0.0D;
        prevStrafingRollOffset = 0.0D;
        cameraSwayFactor = 0.0D;
        cameraSwayFactorTarget = 0.0D;
        msInit = false;
        initialized = false;
        prevPerspective = -1;
        prevCameraEulerRot.set(0.0D, 0.0D, 0.0D);
        prevEntityVelocity.set(0.0D, 0.0D, 0.0D);

        for (int i = 0; i < offset.length; i++)
        {
            offset[i] = 0.0D;
        }
    }

    /**
     * 相机帧更新（对应参考实现的 {@code onCameraUpdate}）。
     *
     * @param velocity     实体速度（x/y/z）
     * @param cameraYaw    相机偏航角（度）
     * @param cameraPitch  相机俯仰角（度）
     * @param perspective  视角：0 = 第一人称，1 = 第三人称，2 = 第三人称反向
     * @param firstPersonOk  第一人称是否启用
     * @param thirdPersonOk  第三人称是否启用
     * @return 是否产生了偏移（false 时调用方不应叠加）
     */
    public static boolean onCameraUpdate(double velX, double velY, double velZ,
            double cameraYaw, double cameraPitch, int perspective,
            boolean firstPersonOk, boolean thirdPersonOk)
    {
        updateTime();

        // ---- 上下文判定（对应 updateContext）----
        Ctx ctx = detectContext(velX, velY, velZ);
        Context target = switch (ctx)
        {
            case SPRINTING -> SPRINTING;
            case SWIMMING -> SWIMMING;
            case FLYING -> FLYING;
            case MOUNTS -> MOUNTS;
            case VEHICLES -> VEHICLES;
            default -> WALKING;
        };

        if (initialized == false)
        {
            ctxCfg.set(target);
            initialized = true;
        }
        else
        {
            double smoothing = CONTEXT_TRANSITION_SMOOTHING > 0.0D
                    ? dampStep(CONTEXT_TRANSITION_SMOOTHING, deltaTime) : 1.0D;

            ctxCfg.lerpTo(ctxCfg, target, dampStep(1.0D - smoothing, deltaTime));
        }

        // ---- 清零本帧输出 ----
        for (int i = 0; i < 6; i++)
        {
            offset[i] = 0.0D;
        }

        boolean firstPerson = perspective == 0;

        if ((firstPerson == false && thirdPersonOk == false)
                || (firstPerson && firstPersonOk == false))
        {
            return false;
        }

        // 视角切换时不要让状态机"炸掉"（参考实现同样处理）
        if (perspective != prevPerspective)
        {
            msInit = false;
            prevPerspective = perspective;
        }

        // ---- 记录"玩家刚刚有动作"（打断摇动）----
        if (prevEntityVelocity.x != velX || prevEntityVelocity.y != velY
                || prevEntityVelocity.z != velZ
                || prevCameraEulerRot.y != cameraYaw || prevCameraEulerRot.x != cameraPitch)
        {
            lastActionTime = accumulatedTime;
        }

        // ---- XY：相机平滑 + 噪声摇动 ----
        cameraSmoothingOffset(cameraYaw, cameraPitch);
        noiseOffset();

        // ---- X：竖直 / 前向速度俯仰 ----
        verticalVelocityPitchOffset(velX, velY, velZ, cameraYaw);
        forwardVelocityPitchOffset(velX, velY, velZ, cameraYaw);

        // ---- Z：转头 / 侧移翻滚 ----
        turningRollOffset(cameraYaw, perspective);
        strafingRollOffset(velX, velY, velZ, cameraYaw);

        prevEntityVelocity.set(velX, velY, velZ);
        prevCameraEulerRot.set(cameraPitch, cameraYaw, 0.0D);

        return true;
    }

    /** 把某条偏移累加进输出。 */
    private static void addRot(double pitch, double yaw, double roll)
    {
        offset[3] += pitch;
        offset[4] += yaw;
        offset[5] += roll;
    }

    private static void addPos(Vector3d v)
    {
        offset[0] += v.x;
        offset[1] += v.y;
        offset[2] += v.z;
    }

    /** 输出数组（长度 6：pos xyz + euler pitch/yaw/roll）。 */
    public static double[] offset()
    {
        return offset;
    }

    // ── 上下文检测 ───────────────────────────────────────────────────

    private enum Ctx
    {
        WALKING, SPRINTING, SWIMMING, FLYING, MOUNTS, VEHICLES
    }

    private static Ctx detectContext(double velX, double velY, double velZ)
    {
        var minecraft = net.minecraft.client.Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null)
        {
            return Ctx.WALKING;
        }

        var player = minecraft.player;

        if (player.getVehicle() != null)
        {
            // 船/矿车 = VEHICLES，其余（马/猪等可骑乘生物）= MOUNTS
            return player.getVehicle() instanceof net.minecraft.world.entity.LivingEntity
                    ? Ctx.MOUNTS : Ctx.VEHICLES;
        }

        if (player.isSwimming())
        {
            return Ctx.SWIMMING;
        }

        if (player.getAbilities() != null && player.getAbilities().flying)
        {
            return Ctx.FLYING;
        }

        if (player.isFallFlying())
        {
            return Ctx.FLYING;
        }

        if (player.isSprinting())
        {
            return Ctx.SPRINTING;
        }

        return Ctx.WALKING;
    }

    /** 前向相对速度（对应 {@code getForwardRelativeVelocity}）。 */
    private static Vector3d forwardRelativeVelocity(double velX, double velY, double velZ,
            double cameraYaw)
    {
        Vector2d rotated = rotate(new Vector2d(velX, velZ), 360.0D - cameraYaw);

        return new Vector3d(rotated.x, velY, rotated.y);
    }

    private static Vector2d rotate(Vector2d vec, double degrees)
    {
        double radians = Math.toRadians(degrees);
        double sin = Math.sin(radians);
        double cos = Math.cos(radians);

        return new Vector2d((cos * vec.x) - (sin * vec.y), (sin * vec.x) + (cos * vec.y));
    }

    // ── 各分量（与参考实现逐条对应）─────────────────────────────────

    private static void cameraSmoothingOffset(double yawNow, double pitchNow)
    {
        // 视角平滑：配置值覆盖上下文默认值（0 = 关闭，推荐）
        double configured = ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.SMOOTHING.getDoubleValue();
        double cameraSmoothingValue = Math.max(0.0D, configured > 0.0D ? configured : ctxCfg.cameraSmoothing);

        if (msInit == false)
        {
            prevYawNorm = yawNow;
            prevPitchNorm = pitchNow;
            contYaw = yawNow;
            contPitch = pitchNow;
            smYaw = yawNow;
            smPitch = pitchNow;
            msInit = true;

            return;
        }

        double stepYaw = unwrapStep(yawNow - prevYawNorm);
        double stepPitch = unwrapStep(pitchNow - prevPitchNorm);
        prevYawNorm = yawNow;
        prevPitchNorm = pitchNow;

        contYaw += stepYaw;
        contPitch += stepPitch;

        if (cameraSmoothingValue <= MOUSE_SMOOTHING_THRESHOLD)
        {
            smYaw = contYaw;
            smPitch = contPitch;

            return;
        }

        double k = BASE_MOUSE_SMOOTHING / cameraSmoothingValue;
        double step = 1.0D - Math.exp(-k * Math.max(0.0D, deltaTime));

        smYaw += (contYaw - smYaw) * step;
        smPitch += (contPitch - smPitch) * step;

        // 偏移 = 平滑值 - 当前值（这样 base + offset == smoothed）
        addRot(wrapDiff(smPitch - pitchNow), wrapDiff(smYaw - yawNow), 0.0D);
    }

    private static void noiseOffset()
    {
        double time = accumulatedTime;
        float noiseX = (float) (time * CAMERA_SWAY_FREQUENCY);

        if (time - lastActionTime < CAMERA_SWAY_FADE_IN_DELAY)
        {
            cameraSwayFactorTarget = 0.0D;
        }
        else if (cameraSwayFactor == cameraSwayFactorTarget)
        {
            cameraSwayFactorTarget = 1.0D;
        }

        double fadeLength = cameraSwayFactorTarget > 0.0D
                ? CAMERA_SWAY_FADE_IN_LENGTH : CAMERA_SWAY_FADE_OUT_LENGTH;
        double fadeStep = fadeLength > 0.0D ? deltaTime / fadeLength : 1.0D;
        cameraSwayFactor = stepTowards(cameraSwayFactor, cameraSwayFactorTarget, fadeStep);

        double scaled = CAMERA_SWAY_INTENSITY * swayFactor() * Math.pow(cameraSwayFactor, CAMERASWAY_FADING_SMOOTHNESS);

        addRot(SimplexNoise.noise(noiseX, 420.0F) * scaled,
                SimplexNoise.noise(noiseX, 1337.0F) * scaled,
                0.0D);
    }

    private static void verticalVelocityPitchOffset(double velX, double velY, double velZ,
            double cameraYaw)
    {
        double multiplier = ctxCfg.verticalVelocityPitchFactor;
        double smoothing = BASE_VERTICAL_PITCH_SMOOTHING * ctxCfg.verticalVelocitySmoothingFactor;

        double target = velY * multiplier * pitchFactor();

        // 阈值：避免史莱姆方块落地的抖动
        if (Math.abs(target) < VERTICAL_PITCH_THRESHOLD)
        {
            target = 0.0D;
        }

        double current = damp(prevVerticalVelocityPitchOffset, target, smoothing, deltaTime);
        addRot(current, 0.0D, 0.0D);
        prevVerticalVelocityPitchOffset = current;
    }

    private static void forwardVelocityPitchOffset(double velX, double velY, double velZ,
            double cameraYaw)
    {
        double multiplier = ctxCfg.forwardVelocityPitchFactor;
        double smoothing = BASE_FORWARD_PITCH_SMOOTHING * ctxCfg.horizontalVelocitySmoothingFactor;

        double target = forwardRelativeVelocity(velX, velY, velZ, cameraYaw).z * multiplier * pitchFactor();
        double current = damp(prevForwardVelocityPitchOffset, target, smoothing, deltaTime);
        addRot(current, 0.0D, 0.0D);
        prevForwardVelocityPitchOffset = current;
    }

    private static void strafingRollOffset(double velX, double velY, double velZ, double cameraYaw)
    {
        double multiplier = ctxCfg.strafingRollFactor;
        double smoothing = BASE_STRAFING_ROLL_SMOOTHING * ctxCfg.horizontalVelocitySmoothingFactor;

        double target = -forwardRelativeVelocity(velX, velY, velZ, cameraYaw).x * multiplier * rollFactor();
        double current = damp(prevStrafingRollOffset, target, smoothing, deltaTime);
        addRot(0.0D, 0.0D, current);
        prevStrafingRollOffset = current;
    }

    private static void turningRollOffset(double cameraYaw, int perspective)
    {
        double decaySmoothing = BASE_TURNING_ROLL_SMOOTHING * TURNING_ROLL_SMOOTHING;
        double intensity = BASE_TURNING_ROLL_INTENSITY * 1.25D * turnFactor();
        double accumulation = BASE_TURNING_ROLL_ACCUMULATION * TURNING_ROLL_ACCUMULATION;
        double yawDelta = prevCameraEulerRot.y - cameraYaw;

        if (perspective != prevPerspective)
        {
            yawDelta = 0.0D;
        }

        turningRollTargetOffset = damp(turningRollTargetOffset, 0.0D, decaySmoothing, deltaTime);
        turningRollTargetOffset = clamp(turningRollTargetOffset + yawDelta * accumulation, -1.0D, 1.0D);

        double roll = clamp01(turningEasing(Math.abs(turningRollTargetOffset)))
                * intensity * Math.signum(turningRollTargetOffset);

        addRot(0.0D, 0.0D, roll);
    }

    /** easeInOutCubic。 */
    private static double turningEasing(double x)
    {
        return x < 0.5D ? (4.0D * x * x * x) : (1.0D - Math.pow(-2.0D * x + 2.0D, 3.0D) / 2.0D);
    }
}
